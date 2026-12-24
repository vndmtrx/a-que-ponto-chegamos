<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue';
import { useRoute } from 'vue-router';
import { apiClient, ApiError } from '../api/client';
import ProblemAlert from '../components/ProblemAlert.vue';
import { authState } from '../stores/auth';
import type {
  AbastecimentoRegistradoResponse,
  ChegadaRegistradaResponse,
  CondutorPublicoItem,
  EventoLedgerResumo,
  SaidaRegistradaResponse,
  TelemetriaGps,
  VeiculoEstadoResponse,
} from '../types/api';
import {
  formatCurrency,
  formatDateTimePtBr,
  formatKm,
  parseDecimalInput,
} from '../utils/format';
import { capturePassiveGps } from '../utils/geolocation';
import { generateUuidV4, shortUuid } from '../utils/uuid';

type ActionLinkKey =
  | 'registrar-saida'
  | 'registrar-chegada'
  | 'registrar-abastecimento'
  | 'registrar-pedagio';

interface SummaryRow {
  key: string;
  value: string;
  mono?: boolean;
}

interface SuccessOutcome {
  title: string;
  eventoId: string;
  registradoEm: string;
  notices: string[];
}

const ACTION_META: Array<{ key: ActionLinkKey; label: string; title: string }> = [
  { key: 'registrar-saida', label: 'Saída', title: 'Registrar Saída' },
  { key: 'registrar-chegada', label: 'Chegada', title: 'Registrar Chegada' },
  { key: 'registrar-abastecimento', label: 'Abastecimento', title: 'Registrar Abastecimento' },
  { key: 'registrar-pedagio', label: 'Pedágio', title: 'Registrar Pedágio' },
];

const route = useRoute();

const veiculoId = computed(() => String(route.params.veiculoId ?? ''));

const loadingVehicle = ref(true);
const loadError = ref<ApiError | string | null>(null);
const veiculo = ref<VeiculoEstadoResponse | null>(null);

const condutores = ref<CondutorPublicoItem[]>([]);
const loadingCondutores = ref(false);

const gps = ref<TelemetriaGps>({ status: 'INDISPONIVEL' });
const gpsCapturing = ref(false);

const activeAction = ref<ActionLinkKey | null>(null);
const confirmOpen = ref(false);
const idempotencyKey = ref<string | null>(null);

const formError = ref<string | null>(null);
const submitError = ref<ApiError | string | null>(null);
const submitting = ref(false);
const successOutcome = ref<SuccessOutcome | null>(null);

const saidaForm = reactive({
  condutorHabilitadoId: '',
  referenciaReserva: '',
  origem: '',
  destinoPrevisto: '',
  hodometro: '',
});

const chegadaForm = reactive({
  hodometro: '',
  observacao: '',
});

const abastecimentoForm = reactive({
  hodometro: '',
  litros: '',
  precoPorLitro: '',
  valorTotal: '',
  posto: '',
});

const pedagioForm = reactive({
  valorPago: '',
  praca: '',
});

const availableActions = computed(() => {
  const links = veiculo.value?._links ?? {};
  return ACTION_META.filter((item) => Boolean(links[item.key]));
});

const condutoresSelectOptions = computed<CondutorPublicoItem[]>(() => {
  const list = [...condutores.value];
  const jwtCondutorId = authState.claims?.condutorId;
  if (jwtCondutorId && !list.some((c) => c.condutorId === jwtCondutorId)) {
    list.unshift({
      condutorId: jwtCondutorId,
      nome: authState.claims?.nome ?? authState.claims?.sub ?? 'Condutor autenticado',
      matriculaCorporativa: authState.claims?.sub ?? 'atual',
      habilitado: true,
    });
  }
  return list;
});

const abastecimentoAnalise = computed(() => {
  const litros = parseDecimalInput(abastecimentoForm.litros);
  const preco = parseDecimalInput(abastecimentoForm.precoPorLitro);
  const total = parseDecimalInput(abastecimentoForm.valorTotal);

  if (
    !Number.isFinite(litros) ||
    !Number.isFinite(preco) ||
    !Number.isFinite(total) ||
    litros <= 0 ||
    preco <= 0 ||
    total <= 0
  ) {
    return null;
  }

  const mililitros = Math.round(litros * 1000);
  const precoCentavos = Math.round(preco * 100);
  const esperadoCentavos = Math.round((mililitros * precoCentavos) / 1000);
  const totalCentavos = Math.round(total * 100);
  const diffCentavos = Math.abs(esperadoCentavos - totalCentavos);

  return {
    litros,
    preco,
    total,
    esperado: esperadoCentavos / 100,
    diff: diffCentavos / 100,
    hasDivergencia: diffCentavos > 5,
  };
});

const gpsLabel = computed(() => {
  if (gpsCapturing.value) return 'Capturando GPS (até 5s)...';
  switch (gps.value.status) {
    case 'CAPTURADA':
      return `GPS capturada (${gps.value.latitude?.toFixed(4)}, ${gps.value.longitude?.toFixed(4)})`;
    case 'NEGADA':
      return 'GPS negada pelo navegador (não bloqueante)';
    default:
      return 'GPS indisponível no momento (não bloqueante)';
  }
});

const confirmationRows = computed<SummaryRow[]>(() => {
  const rows: SummaryRow[] = [
    { key: 'Veículo', value: veiculo.value?.placa ?? veiculoId.value, mono: true },
  ];

  if (activeAction.value === 'registrar-saida') {
    const condutor = condutoresSelectOptions.value.find(
      (c) => c.condutorId === saidaForm.condutorHabilitadoId
    );
    rows.push(
      { key: 'Tipo de Evento', value: 'Saída' },
      { key: 'Condutor', value: condutor?.nome ?? saidaForm.condutorHabilitadoId },
      { key: 'Origem', value: saidaForm.origem.trim() },
      { key: 'Destino Previsto', value: saidaForm.destinoPrevisto.trim() },
      { key: 'Hodômetro', value: formatKm(Number(saidaForm.hodometro)), mono: true }
    );
    if (saidaForm.referenciaReserva.trim()) {
      rows.push({ key: 'Reserva', value: saidaForm.referenciaReserva.trim(), mono: true });
    }
  } else if (activeAction.value === 'registrar-chegada') {
    rows.push(
      { key: 'Tipo de Evento', value: 'Chegada' },
      { key: 'Hodômetro', value: formatKm(Number(chegadaForm.hodometro)), mono: true }
    );
    if (chegadaForm.observacao.trim()) {
      rows.push({ key: 'Observação', value: chegadaForm.observacao.trim() });
    }
  } else if (activeAction.value === 'registrar-abastecimento') {
    const litros = parseDecimalInput(abastecimentoForm.litros);
    const preco = parseDecimalInput(abastecimentoForm.precoPorLitro);
    const total = parseDecimalInput(abastecimentoForm.valorTotal);
    rows.push(
      { key: 'Tipo de Evento', value: 'Abastecimento' },
      { key: 'Hodômetro', value: formatKm(Number(abastecimentoForm.hodometro)), mono: true },
      { key: 'Litros', value: `${litros.toLocaleString('pt-BR')} L`, mono: true },
      { key: 'Preço/L', value: formatCurrency(preco), mono: true },
      { key: 'Valor Total', value: formatCurrency(total), mono: true }
    );
    if (abastecimentoForm.posto.trim()) {
      rows.push({ key: 'Posto', value: abastecimentoForm.posto.trim() });
    }
  } else if (activeAction.value === 'registrar-pedagio') {
    const valorPago = parseDecimalInput(pedagioForm.valorPago);
    rows.push(
      { key: 'Tipo de Evento', value: 'Pedágio' },
      { key: 'Praça', value: pedagioForm.praca.trim() },
      { key: 'Valor Pago', value: formatCurrency(valorPago), mono: true }
    );
  }

  rows.push({ key: 'Telemetria GPS', value: gps.value.status, mono: true });
  return rows;
});

function prefillOdometers(km: number): void {
  const value = String(km);
  saidaForm.hodometro = value;
  chegadaForm.hodometro = value;
  abastecimentoForm.hodometro = value;
}

async function refreshGps(): Promise<void> {
  gpsCapturing.value = true;
  gps.value = await capturePassiveGps(5000);
  gpsCapturing.value = false;
}

async function loadCondutoresIfAvailable(): Promise<void> {
  if (!veiculo.value?._links['registrar-saida']) {
    return;
  }
  loadingCondutores.value = true;
  try {
    condutores.value = await apiClient.listCondutoresPublicos();
  } catch {
    // Fallback silencioso para permitir seleção do condutor do próprio JWT
  } finally {
    loadingCondutores.value = false;
    if (!saidaForm.condutorHabilitadoId) {
      saidaForm.condutorHabilitadoId =
        authState.claims?.condutorId ?? condutores.value[0]?.condutorId ?? '';
    }
  }
}

async function loadVehicle(): Promise<void> {
  loadingVehicle.value = true;
  loadError.value = null;
  try {
    const data = await apiClient.getVeiculoEstado(veiculoId.value);
    veiculo.value = data;
    prefillOdometers(data.ultimoHodometroEfetivo);

    const actions = ACTION_META.filter((item) => Boolean(data._links[item.key]));
    if (actions.length === 0) {
      activeAction.value = null;
    } else if (!activeAction.value || !data._links[activeAction.value]) {
      if (data.viagemAberta && data._links['registrar-chegada']) {
        activeAction.value = 'registrar-chegada';
      } else {
        activeAction.value = actions[0].key;
      }
    }

    await loadCondutoresIfAvailable();
  } catch (err) {
    veiculo.value = null;
    loadError.value = err instanceof ApiError ? err : 'Não foi possível consultar o veículo.';
  } finally {
    loadingVehicle.value = false;
  }
}

function selectAction(action: ActionLinkKey): void {
  activeAction.value = action;
  confirmOpen.value = false;
  idempotencyKey.value = null;
  formError.value = null;
  submitError.value = null;
}

function validateActiveForm(): string | null {
  if (!activeAction.value) return 'Nenhuma ação disponível para este veículo.';

  if (activeAction.value === 'registrar-saida') {
    if (!saidaForm.condutorHabilitadoId) {
      return 'Selecione o condutor habilitado responsável pela saída.';
    }
    if (saidaForm.origem.trim().length < 2) {
      return 'Informe a origem da viagem (mínimo de 2 caracteres).';
    }
    if (saidaForm.destinoPrevisto.trim().length < 2) {
      return 'Informe o destino previsto (mínimo de 2 caracteres).';
    }
    const km = Number(saidaForm.hodometro);
    if (!Number.isInteger(km) || km < 0) {
      return 'Informe um hodômetro inteiro válido (>= 0).';
    }
  } else if (activeAction.value === 'registrar-chegada') {
    const km = Number(chegadaForm.hodometro);
    if (!Number.isInteger(km) || km < 0) {
      return 'Informe um hodômetro inteiro válido (>= 0).';
    }
  } else if (activeAction.value === 'registrar-abastecimento') {
    const km = Number(abastecimentoForm.hodometro);
    const litros = parseDecimalInput(abastecimentoForm.litros);
    const preco = parseDecimalInput(abastecimentoForm.precoPorLitro);
    const total = parseDecimalInput(abastecimentoForm.valorTotal);
    if (!Number.isInteger(km) || km < 0) {
      return 'Informe um hodômetro inteiro válido (>= 0).';
    }
    if (!Number.isFinite(litros) || litros <= 0) {
      return 'Informe uma quantidade de litros maior que zero.';
    }
    if (!Number.isFinite(preco) || preco <= 0) {
      return 'Informe um preço por litro maior que zero.';
    }
    if (!Number.isFinite(total) || total <= 0) {
      return 'Informe um valor total pago maior que zero.';
    }
  } else if (activeAction.value === 'registrar-pedagio') {
    const valor = parseDecimalInput(pedagioForm.valorPago);
    if (!Number.isFinite(valor) || valor <= 0) {
      return 'Informe um valor de pedágio maior que zero.';
    }
    if (pedagioForm.praca.trim().length < 2) {
      return 'Informe a praça de pedágio (mínimo de 2 caracteres).';
    }
  }

  return null;
}

function openConfirmation(): void {
  formError.value = null;
  submitError.value = null;
  successOutcome.value = null;

  const validationError = validateActiveForm();
  if (validationError) {
    formError.value = validationError;
    return;
  }

  if (!idempotencyKey.value) {
    idempotencyKey.value = generateUuidV4();
  }
  confirmOpen.value = true;
}

function backToEdit(): void {
  confirmOpen.value = false;
  submitError.value = null;
  idempotencyKey.value = null;
}

function resetFormsAfterSuccess(): void {
  saidaForm.referenciaReserva = '';
  saidaForm.origem = '';
  saidaForm.destinoPrevisto = '';
  chegadaForm.observacao = '';
  abastecimentoForm.litros = '';
  abastecimentoForm.precoPorLitro = '';
  abastecimentoForm.valorTotal = '';
  abastecimentoForm.posto = '';
  pedagioForm.valorPago = '';
  pedagioForm.praca = '';
}

async function confirmAndSubmit(): Promise<void> {
  if (!activeAction.value || !veiculo.value) return;
  if (!idempotencyKey.value) {
    idempotencyKey.value = generateUuidV4();
  }

  const key = idempotencyKey.value;
  submitting.value = true;
  submitError.value = null;

  try {
    if (activeAction.value === 'registrar-saida') {
      const res: SaidaRegistradaResponse = await apiClient.registrarSaida(
        veiculo.value.veiculoId,
        {
          condutorHabilitadoId: saidaForm.condutorHabilitadoId,
          referenciaReserva: saidaForm.referenciaReserva.trim() || null,
          origem: saidaForm.origem.trim(),
          destinoPrevisto: saidaForm.destinoPrevisto.trim(),
          hodometro: Number(saidaForm.hodometro),
          telemetriaGps: gps.value,
        },
        key
      );
      const notices: string[] = [];
      if (res.autoFechamentoAplicado) {
        notices.push(
          'Havia uma viagem anterior em aberto; foi aplicado fechamento automático educativo e a Gestão da Frota foi notificada.'
        );
      }
      if (res.divergenciaHodometroDetectada) {
        notices.push(
          'O hodômetro informado ficou abaixo do último registro efetivo. Uma divergência foi sinalizada ao Setor de Gestão da Frota para análise.'
        );
      }
      successOutcome.value = {
        title: 'Saída registrada no Livro de Bordo',
        eventoId: res.eventoId,
        registradoEm: res.registradoEm,
        notices,
      };
    } else if (activeAction.value === 'registrar-chegada') {
      const res: ChegadaRegistradaResponse = await apiClient.registrarChegada(
        veiculo.value.veiculoId,
        {
          hodometro: Number(chegadaForm.hodometro),
          observacao: chegadaForm.observacao.trim() || null,
          telemetriaGps: gps.value,
        },
        key
      );
      const notices: string[] = [];
      if (res.divergenciaHodometroDetectada) {
        notices.push(
          'O hodômetro informado ficou abaixo do último registro efetivo. Uma divergência foi sinalizada ao Setor de Gestão da Frota.'
        );
      }
      if (res.alertaCnhVencidaEmTransito) {
        notices.push(
          'A devolução foi registrada normalmente, porém identificou-se CNH vencida em trânsito. Procure o Setor de Gestão da Frota antes de novas saídas.'
        );
      }
      successOutcome.value = {
        title: 'Chegada registrada no Livro de Bordo',
        eventoId: res.eventoId,
        registradoEm: res.registradoEm,
        notices,
      };
    } else if (activeAction.value === 'registrar-abastecimento') {
      const res: AbastecimentoRegistradoResponse = await apiClient.registrarAbastecimento(
        veiculo.value.veiculoId,
        {
          hodometro: Number(abastecimentoForm.hodometro),
          litros: parseDecimalInput(abastecimentoForm.litros),
          precoPorLitro: parseDecimalInput(abastecimentoForm.precoPorLitro),
          valorTotal: parseDecimalInput(abastecimentoForm.valorTotal),
          posto: abastecimentoForm.posto.trim() || null,
          telemetriaGps: gps.value,
        },
        key
      );
      const notices: string[] = [];
      if (res.divergenciaAritmeticaDetectada) {
        notices.push(
          'Diferença aritmética acima de R$ 0,05 registrada com alerta para conferência do Setor de Gestão da Frota.'
        );
      }
      successOutcome.value = {
        title: 'Abastecimento registrado no Livro de Bordo',
        eventoId: res.eventoId,
        registradoEm: res.registradoEm,
        notices,
      };
    } else if (activeAction.value === 'registrar-pedagio') {
      const res: EventoLedgerResumo = await apiClient.registrarPedagio(
        veiculo.value.veiculoId,
        {
          valorPago: parseDecimalInput(pedagioForm.valorPago),
          praca: pedagioForm.praca.trim(),
          telemetriaGps: gps.value,
        },
        key
      );
      successOutcome.value = {
        title: 'Pedágio registrado no Livro de Bordo',
        eventoId: res.eventoId,
        registradoEm: res.registradoEm,
        notices: [],
      };
    }

    confirmOpen.value = false;
    idempotencyKey.value = null;
    resetFormsAfterSuccess();
    await loadVehicle();
  } catch (err) {
    submitError.value =
      err instanceof ApiError ? err : 'Erro inesperado ao gravar evento no ledger.';
  } finally {
    submitting.value = false;
  }
}

watch(
  veiculoId,
  () => {
    confirmOpen.value = false;
    idempotencyKey.value = null;
    successOutcome.value = null;
    submitError.value = null;
    formError.value = null;
    void loadVehicle();
    void refreshGps();
  },
  { immediate: true }
);
</script>

<template>
  <div class="inline-actions">
    <RouterLink to="/" class="btn" data-testid="btn-voltar-qr">
      ← Trocar Veículo / QR
    </RouterLink>
  </div>

  <section v-if="loadingVehicle" class="card">
    <p class="text-muted">Consultando estado operacional do veículo...</p>
  </section>

  <ProblemAlert v-else-if="loadError" :error="loadError" test-id="vehicle-load-error" />

  <template v-else-if="veiculo">
    <!-- Cabeçalho do Veículo -->
    <section class="card" data-testid="vehicle-header-card">
      <div class="card__header">
        <div>
          <h2 class="card__title mono" data-testid="vehicle-plate">{{ veiculo.placa }}</h2>
          <p class="text-muted">{{ veiculo.modelo }} • {{ veiculo.setor }}</p>
        </div>
        <span
          class="badge"
          :class="veiculo.status === 'ATIVO' ? 'badge--ok' : 'badge--danger'"
          data-testid="vehicle-status"
        >
          {{ veiculo.status === 'ATIVO' ? `Veículo Ativo • ${veiculo.placa}` : `Veículo Inativo • ${veiculo.placa}` }}
        </span>
      </div>

      <div class="vehicle-meta">
        <span class="badge badge--neutral mono" data-testid="vehicle-odometer">
          Último km: {{ formatKm(veiculo.ultimoHodometroEfetivo) }}
        </span>
        <span
          class="badge"
          :class="veiculo.viagemAberta ? 'badge--warn' : 'badge--neutral'"
          data-testid="vehicle-trip-status"
        >
          {{ veiculo.viagemAberta ? 'Viagem em andamento' : 'Sem viagem aberta' }}
        </span>
      </div>
    </section>

    <!-- Bloqueio se Veículo INATIVO -->
    <section
      v-if="veiculo.status === 'INATIVO'"
      class="alert alert--danger"
      role="alert"
      data-testid="alert-veiculo-inativo"
    >
      <p class="alert__title">
        Veículo fora de operação
        <span class="badge badge--danger mono problem-code">VEICULO_INATIVO</span>
      </p>
      <p class="alert__body">
        O veículo <span class="mono">{{ veiculo.placa }}</span> encontra-se inativo ou em manutenção
        e não aceita novos lançamentos de saída, abastecimento ou pedágio.
        Em caso de dúvida, acione o Setor de Gestão da Frota.
      </p>
    </section>

    <!-- Retorno positivo do lançamento -->
    <section
      v-if="successOutcome"
      class="alert alert--ok"
      role="status"
      data-testid="lancamento-sucesso"
    >
      <p class="alert__title">{{ successOutcome.title }}</p>
      <p class="alert__body">
        Evento gravado no ledger com ID
        <span
          class="uuid-chip"
          :title="successOutcome.eventoId"
          :data-full-uuid="successOutcome.eventoId"
        >
          {{ shortUuid(successOutcome.eventoId) }}
        </span>
        em <span class="mono">{{ formatDateTimePtBr(successOutcome.registradoEm) }}</span>.
      </p>
      <p v-for="(notice, idx) in successOutcome.notices" :key="idx" class="alert__body">
        {{ notice }}
      </p>
    </section>

    <!-- Operações orientadas exclusivamente por _links HATEOAS -->
    <section
      v-if="availableActions.length > 0"
      class="card"
      aria-labelledby="sec-operacao"
      data-testid="patio-form-section"
    >
      <div class="card__header">
        <h3 id="sec-operacao" class="card__title">Lançamento no Pátio</h3>
        <span class="badge badge--neutral">Ledger Append-Only</span>
      </div>

      <!-- Abas de Ação HATEOAS -->
      <div class="action-tabs" role="tablist" aria-label="Ações disponíveis para o veículo">
        <button
          v-for="action in availableActions"
          :key="action.key"
          type="button"
          class="btn action-tab"
          :class="{ 'btn--primary': activeAction === action.key }"
          :data-testid="`tab-${action.key}`"
          @click="selectAction(action.key)"
        >
          {{ action.label }}
        </button>
      </div>

      <!-- Telemetria GPS Passiva -->
      <div class="gps-bar" style="margin-top: 12px;" data-testid="gps-status-bar">
        <span>{{ gpsLabel }}</span>
        <button type="button" class="btn btn--sm-pad" @click="refreshGps">
          Atualizar GPS
        </button>
      </div>

      <!-- Etapa 1: Formulário -->
      <template v-if="!confirmOpen">
        <section
          v-if="activeAction === 'registrar-saida' && veiculo.viagemAberta"
          class="alert alert--warn"
          style="margin-top: 12px;"
          role="status"
          data-testid="alert-auto-fechamento-info"
        >
          <p class="alert__title">Viagem anterior ainda aberta</p>
          <p class="alert__body">
            Ao iniciar uma nova saída, o sistema realizará o fechamento automático da viagem anterior
            e notificará o Setor de Gestão da Frota para conferência educativa.
          </p>
        </section>

        <ProblemAlert v-if="formError" :error="formError" test-id="form-validation-error" />

        <form class="form-grid form-grid--two" style="margin-top: 12px;" @submit.prevent="openConfirmation">
          <!-- SAÍDA -->
          <template v-if="activeAction === 'registrar-saida'">
            <div class="field">
              <label class="field__label" for="saida-condutor">Condutor habilitado</label>
              <select
                id="saida-condutor"
                v-model="saidaForm.condutorHabilitadoId"
                class="field__input"
                :disabled="loadingCondutores"
                data-testid="select-condutor"
              >
                <option
                  v-for="c in condutoresSelectOptions"
                  :key="c.condutorId"
                  :value="c.condutorId"
                >
                  {{ c.nome }} ({{ c.matriculaCorporativa }})
                </option>
              </select>
              <span class="field__hint">
                Preenchido com seu perfil; altere caso esteja lançando em nome de outro condutor.
              </span>
            </div>

            <div class="field">
              <label class="field__label" for="saida-hodometro">Hodômetro atual (km)</label>
              <input
                id="saida-hodometro"
                v-model="saidaForm.hodometro"
                class="field__input mono"
                type="number"
                min="0"
                inputmode="numeric"
                required
                data-testid="input-saida-hodometro"
              />
            </div>

            <div class="field">
              <label class="field__label" for="saida-origem">Origem</label>
              <input
                id="saida-origem"
                v-model="saidaForm.origem"
                class="field__input"
                type="text"
                maxlength="120"
                placeholder="ex.: Garagem Central"
                required
                data-testid="input-saida-origem"
              />
            </div>

            <div class="field">
              <label class="field__label" for="saida-destino">Destino previsto</label>
              <input
                id="saida-destino"
                v-model="saidaForm.destinoPrevisto"
                class="field__input"
                type="text"
                maxlength="120"
                placeholder="ex.: Unidade Leste"
                required
                data-testid="input-saida-destino"
              />
            </div>

            <div class="field">
              <label class="field__label" for="saida-reserva">Referência de reserva (opcional)</label>
              <input
                id="saida-reserva"
                v-model="saidaForm.referenciaReserva"
                class="field__input mono"
                type="text"
                maxlength="64"
                placeholder="Em branco = uso setorial"
                data-testid="input-saida-reserva"
              />
            </div>
          </template>

          <!-- CHEGADA -->
          <template v-else-if="activeAction === 'registrar-chegada'">
            <div class="field">
              <label class="field__label" for="chegada-hodometro">Hodômetro de chegada (km)</label>
              <input
                id="chegada-hodometro"
                v-model="chegadaForm.hodometro"
                class="field__input mono"
                type="number"
                min="0"
                inputmode="numeric"
                required
                data-testid="input-chegada-hodometro"
              />
            </div>

            <div class="field">
              <label class="field__label" for="chegada-obs">Observação (opcional)</label>
              <input
                id="chegada-obs"
                v-model="chegadaForm.observacao"
                class="field__input"
                type="text"
                maxlength="255"
                placeholder="ex.: Devolução sem ocorrências"
                data-testid="input-chegada-obs"
              />
            </div>
          </template>

          <!-- ABASTECIMENTO -->
          <template v-else-if="activeAction === 'registrar-abastecimento'">
            <div class="field">
              <label class="field__label" for="abast-hodometro">Hodômetro (km)</label>
              <input
                id="abast-hodometro"
                v-model="abastecimentoForm.hodometro"
                class="field__input mono"
                type="number"
                min="0"
                inputmode="numeric"
                required
                data-testid="input-abast-hodometro"
              />
            </div>

            <div class="field">
              <label class="field__label" for="abast-litros">Litros</label>
              <input
                id="abast-litros"
                v-model="abastecimentoForm.litros"
                class="field__input mono"
                type="text"
                inputmode="decimal"
                placeholder="ex.: 40,00"
                required
                data-testid="input-abast-litros"
              />
            </div>

            <div class="field">
              <label class="field__label" for="abast-preco">Preço por litro (R$)</label>
              <input
                id="abast-preco"
                v-model="abastecimentoForm.precoPorLitro"
                class="field__input mono"
                type="text"
                inputmode="decimal"
                placeholder="ex.: 6,00"
                required
                data-testid="input-abast-preco"
              />
            </div>

            <div class="field">
              <label class="field__label" for="abast-total">Valor total pago (R$)</label>
              <input
                id="abast-total"
                v-model="abastecimentoForm.valorTotal"
                class="field__input mono"
                type="text"
                inputmode="decimal"
                placeholder="ex.: 240,00"
                required
                data-testid="input-abast-total"
              />
            </div>

            <div class="field">
              <label class="field__label" for="abast-posto">Posto (opcional)</label>
              <input
                id="abast-posto"
                v-model="abastecimentoForm.posto"
                class="field__input"
                type="text"
                maxlength="120"
                placeholder="ex.: Posto Central"
                data-testid="input-abast-posto"
              />
            </div>
          </template>

          <!-- PEDÁGIO -->
          <template v-else-if="activeAction === 'registrar-pedagio'">
            <div class="field">
              <label class="field__label" for="pedagio-valor">Valor pago (R$)</label>
              <input
                id="pedagio-valor"
                v-model="pedagioForm.valorPago"
                class="field__input mono"
                type="text"
                inputmode="decimal"
                placeholder="ex.: 14,50"
                required
                data-testid="input-pedagio-valor"
              />
            </div>

            <div class="field">
              <label class="field__label" for="pedagio-praca">Praça de pedágio</label>
              <input
                id="pedagio-praca"
                v-model="pedagioForm.praca"
                class="field__input"
                type="text"
                maxlength="120"
                placeholder="ex.: Praça Anhanguera Km 26"
                required
                data-testid="input-pedagio-praca"
              />
            </div>
          </template>

          <!-- Banner não-bloqueante de divergência aritmética no Abastecimento -->
          <div
            v-if="activeAction === 'registrar-abastecimento' && abastecimentoAnalise?.hasDivergencia"
            class="alert alert--warn"
            style="grid-column: 1 / -1;"
            role="status"
            data-testid="alert-abastecimento-divergencia"
          >
            <p class="alert__title">
              Atenção: diferença de {{ formatCurrency(abastecimentoAnalise.diff) }} no cálculo do abastecimento
            </p>
            <p class="alert__body">
              Com <span class="mono">{{ abastecimentoAnalise.litros.toLocaleString('pt-BR') }} L</span> a
              <span class="mono">{{ formatCurrency(abastecimentoAnalise.preco) }}/L</span>, o valor esperado seria
              <span class="mono">{{ formatCurrency(abastecimentoAnalise.esperado) }}</span>, acima da tolerância de
              <span class="mono">R$ 0,05</span>. Revise o cupom fiscal antes de confirmar.
              Este aviso não bloqueia o registro: se os valores estiverem corretos, você pode confirmar
              normalmente e o Setor de Gestão da Frota receberá uma notificação automática para conferência.
            </p>
          </div>

          <div class="btn-group" style="grid-column: 1 / -1;">
            <button
              type="submit"
              class="btn btn--primary btn--full"
              data-testid="btn-revisar-lancamento"
            >
              Revisar e Confirmar Lançamento
            </button>
          </div>
        </form>
      </template>

      <!-- Etapa 2: Modal de Confirmação Explícita de Lançamento Imutável -->
      <section
        v-else
        class="confirm-modal"
        style="margin-top: 12px;"
        aria-labelledby="modal-title"
        data-testid="modal-confirmacao-imutavel"
      >
        <div class="card__header">
          <h4 id="modal-title" class="card__title">Confirmação de Lançamento Imutável</h4>
          <span class="badge badge--warn">Ação Irreversível</span>
        </div>

        <p class="alert__body">
          Este evento será gravado permanentemente no livro de bordo (ledger append-only) e não poderá ser apagado.
          Caso perceba um erro após confirmar, apenas o Setor de Gestão da Frota pode emitir uma retificação formal.
        </p>

        <div class="confirm-modal__summary">
          <div v-for="row in confirmationRows" :key="row.key" class="kv-row">
            <span class="kv-row__key">{{ row.key }}</span>
            <span class="kv-row__val" :class="{ mono: row.mono }">{{ row.value }}</span>
          </div>
          <div v-if="idempotencyKey" class="kv-row">
            <span class="kv-row__key">Idempotency-Key</span>
            <span
              class="kv-row__val uuid-chip"
              :title="idempotencyKey"
              :data-full-uuid="idempotencyKey"
              data-testid="confirm-idempotency-key"
            >
              {{ shortUuid(idempotencyKey) }}
            </span>
          </div>
        </div>

        <ProblemAlert :error="submitError" test-id="submit-problem-alert" />

        <div class="btn-group">
          <button
            type="button"
            class="btn btn--primary btn--full"
            :disabled="submitting"
            data-testid="btn-confirmar-imutavel"
            @click="confirmAndSubmit"
          >
            {{ submitting ? 'Gravando no Ledger...' : 'Confirmar e Gravar no Ledger' }}
          </button>
          <button
            type="button"
            class="btn btn--full"
            :disabled="submitting"
            data-testid="btn-voltar-edicao"
            @click="backToEdit"
          >
            Voltar para Revisão
          </button>
        </div>
      </section>
    </section>
  </template>
</template>
