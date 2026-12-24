<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue';
import { apiClient, ApiError } from '../api/client';
import ProblemAlert from '../components/ProblemAlert.vue';
import type {
  CondutorResponse,
  EventoLedgerResumo,
  PageMeta,
  TipoEvento,
  VeiculoGestaoResponse,
} from '../types/api';
import { formatDatePtBr, formatDateTimePtBr, formatKm } from '../utils/format';
import { generateUuidV4, shortUuid } from '../utils/uuid';

type GestaoTab = 'auditoria' | 'veiculos' | 'condutores';

const activeTab = ref<GestaoTab>('auditoria');

// Auditoria
const eventos = ref<EventoLedgerResumo[]>([]);
const auditMeta = ref<PageMeta>({ page: 0, size: 20, totalElements: 0, totalPages: 0 });
const loadingAudit = ref(false);
const auditError = ref<ApiError | string | null>(null);
const auditSuccess = ref<string | null>(null);
const exportingCsv = ref(false);

const filters = reactive<{
  veiculoId: string;
  tipoEvento: TipoEvento | '';
  apenasDivergenciasPendentes: boolean;
  inicioDate: string;
  fimDate: string;
}>({
  veiculoId: '',
  tipoEvento: '',
  apenasDivergenciasPendentes: false,
  inicioDate: '',
  fimDate: '',
});

// Modal de retificação
const retificacaoTarget = ref<EventoLedgerResumo | null>(null);
const retificacaoMotivo = ref('');
const retificacaoHodometro = ref('');
const retificacaoKey = ref<string | null>(null);
const retificacaoSubmitting = ref(false);
const retificacaoError = ref<ApiError | string | null>(null);

// Veículos
const veiculos = ref<VeiculoGestaoResponse[]>([]);
const loadingVeiculos = ref(false);
const veiculosError = ref<ApiError | string | null>(null);
const veiculoSuccess = ref<string | null>(null);
const creatingVeiculo = ref(false);
const novoVeiculo = reactive({
  placa: '',
  modelo: '',
  setor: '',
});

// Condutores
const condutores = ref<CondutorResponse[]>([]);
const loadingCondutores = ref(false);
const condutoresError = ref<ApiError | string | null>(null);
const condutorSuccess = ref<string | null>(null);
const creatingCondutor = ref(false);
const novoCondutor = reactive({
  nome: '',
  matriculaCorporativa: '',
  validadeCnh: '',
});
const cnhDrafts = reactive<Record<string, string>>({});

function buildAuditQueryParams(page = 0) {
  return {
    page,
    size: 20,
    sort: 'registradoEm,desc',
    veiculoId: filters.veiculoId || undefined,
    tipoEvento: filters.tipoEvento || undefined,
    apenasDivergenciasPendentes: filters.apenasDivergenciasPendentes,
    inicio: filters.inicioDate ? `${filters.inicioDate}T00:00:00-03:00` : undefined,
    fim: filters.fimDate ? `${filters.fimDate}T23:59:59-03:00` : undefined,
  };
}

async function loadAudit(page = 0): Promise<void> {
  loadingAudit.value = true;
  auditError.value = null;
  try {
    const res = await apiClient.listarAuditoriaEventos(buildAuditQueryParams(page));
    eventos.value = res.content;
    auditMeta.value = res.meta;
  } catch (err) {
    auditError.value = err instanceof ApiError ? err : 'Erro ao carregar eventos de auditoria.';
  } finally {
    loadingAudit.value = false;
  }
}

async function handleExportCsv(): Promise<void> {
  exportingCsv.value = true;
  auditError.value = null;
  try {
    const { blob, filename } = await apiClient.exportarAuditoriaCsv(buildAuditQueryParams(0));
    const url = window.URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = filename;
    document.body.appendChild(a);
    a.click();
    a.remove();
    window.URL.revokeObjectURL(url);
  } catch (err) {
    auditError.value = err instanceof ApiError ? err : 'Falha ao exportar CSV.';
  } finally {
    exportingCsv.value = false;
  }
}

function openRetificacaoModal(ev: EventoLedgerResumo): void {
  retificacaoTarget.value = ev;
  retificacaoMotivo.value = '';
  retificacaoHodometro.value = ev.hodometro !== null && ev.hodometro !== undefined ? String(ev.hodometro) : '0';
  retificacaoKey.value = generateUuidV4();
  retificacaoError.value = null;
}

function closeRetificacaoModal(): void {
  retificacaoTarget.value = null;
  retificacaoKey.value = null;
  retificacaoError.value = null;
}

async function submitRetificacao(): Promise<void> {
  if (!retificacaoTarget.value) return;
  const motivoTrim = retificacaoMotivo.value.trim();
  const km = Number(retificacaoHodometro.value);

  if (motivoTrim.length < 5) {
    retificacaoError.value = 'Informe um motivo formal com pelo menos 5 caracteres.';
    return;
  }
  if (!Number.isInteger(km) || km < 0) {
    retificacaoError.value = 'Informe um novo hodômetro inteiro válido (>= 0).';
    return;
  }

  if (!retificacaoKey.value) {
    retificacaoKey.value = generateUuidV4();
  }

  retificacaoSubmitting.value = true;
  retificacaoError.value = null;

  try {
    const created = await apiClient.emitirRetificacao(
      retificacaoTarget.value.eventoId,
      { motivo: motivoTrim, novoHodometro: km },
      retificacaoKey.value
    );
    auditSuccess.value = `Retificação ${shortUuid(created.eventoId)} registrada para o evento ${shortUuid(retificacaoTarget.value.eventoId)}.`;
    closeRetificacaoModal();
    await loadAudit(auditMeta.value.page);
  } catch (err) {
    retificacaoError.value =
      err instanceof ApiError ? err : 'Erro ao emitir retificação formal.';
  } finally {
    retificacaoSubmitting.value = false;
  }
}

async function loadVeiculos(): Promise<void> {
  loadingVeiculos.value = true;
  veiculosError.value = null;
  try {
    const res = await apiClient.listarVeiculosGestao(0, 100);
    veiculos.value = res.content;
  } catch (err) {
    veiculosError.value = err instanceof ApiError ? err : 'Erro ao carregar veículos.';
  } finally {
    loadingVeiculos.value = false;
  }
}

async function handleCreateVeiculo(): Promise<void> {
  veiculosError.value = null;
  veiculoSuccess.value = null;
  if (novoVeiculo.placa.trim().length < 7 || novoVeiculo.modelo.trim().length < 2 || novoVeiculo.setor.trim().length < 2) {
    veiculosError.value = 'Preencha placa (7-8 caracteres), modelo e setor.';
    return;
  }

  creatingVeiculo.value = true;
  try {
    const created = await apiClient.criarVeiculo({
      placa: novoVeiculo.placa.trim().toUpperCase(),
      modelo: novoVeiculo.modelo.trim(),
      setor: novoVeiculo.setor.trim(),
    });
    veiculoSuccess.value = `Veículo ${created.placa} cadastrado com rota QR ${created.qrCodeUrl}.`;
    novoVeiculo.placa = '';
    novoVeiculo.modelo = '';
    novoVeiculo.setor = '';
    await loadVeiculos();
  } catch (err) {
    veiculosError.value = err instanceof ApiError ? err : 'Erro ao cadastrar veículo.';
  } finally {
    creatingVeiculo.value = false;
  }
}

async function toggleVeiculoStatus(v: VeiculoGestaoResponse): Promise<void> {
  veiculosError.value = null;
  veiculoSuccess.value = null;
  const nextStatus = v.status === 'ATIVO' ? 'INATIVO' : 'ATIVO';
  try {
    const updated = await apiClient.atualizarVeiculo(v.veiculoId, { status: nextStatus });
    veiculoSuccess.value = `Veículo ${updated.placa} atualizado para ${updated.status}.`;
    await loadVeiculos();
  } catch (err) {
    veiculosError.value = err instanceof ApiError ? err : 'Erro ao atualizar status do veículo.';
  }
}

async function loadCondutores(): Promise<void> {
  loadingCondutores.value = true;
  condutoresError.value = null;
  try {
    const res = await apiClient.listarCondutoresGestao(0, 100);
    condutores.value = res.content;
    for (const c of res.content) {
      cnhDrafts[c.condutorId] = c.validadeCnh;
    }
  } catch (err) {
    condutoresError.value = err instanceof ApiError ? err : 'Erro ao carregar condutores.';
  } finally {
    loadingCondutores.value = false;
  }
}

async function handleCreateCondutor(): Promise<void> {
  condutoresError.value = null;
  condutorSuccess.value = null;
  if (!novoCondutor.nome.trim() || !novoCondutor.matriculaCorporativa.trim() || !novoCondutor.validadeCnh) {
    condutoresError.value = 'Informe nome, matrícula corporativa e validade da CNH.';
    return;
  }

  creatingCondutor.value = true;
  try {
    const created = await apiClient.criarCondutor({
      nome: novoCondutor.nome.trim(),
      matriculaCorporativa: novoCondutor.matriculaCorporativa.trim(),
      validadeCnh: novoCondutor.validadeCnh,
    });
    condutorSuccess.value = `Condutor ${created.nome} cadastrado com sucesso.`;
    novoCondutor.nome = '';
    novoCondutor.matriculaCorporativa = '';
    novoCondutor.validadeCnh = '';
    await loadCondutores();
  } catch (err) {
    condutoresError.value = err instanceof ApiError ? err : 'Erro ao cadastrar condutor.';
  } finally {
    creatingCondutor.value = false;
  }
}

async function saveCondutor(c: CondutorResponse, toggleHabilitado?: boolean): Promise<void> {
  condutoresError.value = null;
  condutorSuccess.value = null;
  try {
    const updated = await apiClient.atualizarCondutor(c.condutorId, {
      validadeCnh: cnhDrafts[c.condutorId] || c.validadeCnh,
      habilitado: toggleHabilitado !== undefined ? toggleHabilitado : c.habilitado,
    });
    condutorSuccess.value = `Condutor ${updated.nome} atualizado (CNH ${formatDatePtBr(updated.validadeCnh)}, ${updated.habilitado ? 'Habilitado' : 'Desabilitado'}).`;
    await loadCondutores();
  } catch (err) {
    condutoresError.value = err instanceof ApiError ? err : 'Erro ao atualizar condutor.';
  }
}

function placaForEvent(ev: EventoLedgerResumo): string {
  if (ev.placa) return ev.placa;
  const found = veiculos.value.find((v) => v.veiculoId === ev.veiculoId);
  return found?.placa ?? shortUuid(ev.veiculoId);
}

function tipoLabel(ev: EventoLedgerResumo): string {
  switch (ev.tipoEvento) {
    case 'SAIDA':
      return 'Saída';
    case 'CHEGADA':
      return ev.origemChegada === 'AUTOMATICA_POR_NOVA_SAIDA' ? 'Chegada (Auto)' : 'Chegada';
    case 'ABASTECIMENTO':
      return 'Abastecimento';
    case 'PEDAGIO':
      return 'Pedágio';
    case 'RETIFICACAO':
      return 'Retificação';
    default:
      return ev.tipoEvento;
  }
}

function formatDetalheAuditoria(detalhe: string): string {
  return detalhe.replace(/(\d+)\s+centavos\b/gi, (_, raw) => {
    const reais = Number(raw) / 100;
    return reais.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' });
  });
}

function formatShortQrUrl(url: string): string {
  const parts = url.split('/');
  const last = parts[parts.length - 1] || '';
  if (last.length > 12) {
    return `${parts.slice(0, -1).join('/')}/${last.slice(0, 8)}...`;
  }
  return url;
}

function statusBadgeForEvent(ev: EventoLedgerResumo): { text: string; cls: string } {
  if (ev.tipoEvento === 'RETIFICACAO') {
    return { text: 'Retificação Formal', cls: 'badge--ok' };
  }
  if (ev.divergenciaPendente) {
    return {
      text: ev.detalheAuditoria ? formatDetalheAuditoria(ev.detalheAuditoria) : 'Divergência Pendente',
      cls: 'badge--warn',
    };
  }
  if (ev.detalheAuditoria) {
    return { text: formatDetalheAuditoria(ev.detalheAuditoria), cls: 'badge--neutral' };
  }
  return { text: 'Conforme', cls: 'badge--ok' };
}

onMounted(() => {
  void Promise.all([loadVeiculos(), loadAudit(0), loadCondutores()]);
});
</script>

<template>
  <section class="card" aria-labelledby="gestao-heading">
    <div class="card__header">
      <div>
        <h2 id="gestao-heading" class="card__title">Painel de Auditoria — Setor de Gestão da Frota</h2>
        <p class="text-muted">
          Ledger imutável append-only, retificações formais, exportação CSV e gestão de veículos e condutores.
        </p>
      </div>
      <div class="gestao-tabs" role="tablist">
        <button
          type="button"
          class="btn"
          :class="{ 'btn--primary': activeTab === 'auditoria' }"
          data-testid="gestao-tab-auditoria"
          @click="activeTab = 'auditoria'"
        >
          Auditoria do Ledger
        </button>
        <button
          type="button"
          class="btn"
          :class="{ 'btn--primary': activeTab === 'veiculos' }"
          data-testid="gestao-tab-veiculos"
          @click="activeTab = 'veiculos'"
        >
          Veículos
        </button>
        <button
          type="button"
          class="btn"
          :class="{ 'btn--primary': activeTab === 'condutores' }"
          data-testid="gestao-tab-condutores"
          @click="activeTab = 'condutores'"
        >
          Condutores
        </button>
      </div>
    </div>
  </section>

  <!-- ABA 1: AUDITORIA -->
  <template v-if="activeTab === 'auditoria'">
    <section class="card" data-testid="desktop-audit-section">
      <div class="card__header">
        <h3 class="card__title">Filtros e Exportação</h3>
        <span class="badge badge--neutral">
          {{ auditMeta.totalElements }} eventos
        </span>
      </div>

      <form class="filter-grid" @submit.prevent="loadAudit(0)">
        <div class="field">
          <label class="field__label" for="filtro-veiculo">Veículo</label>
          <select
            id="filtro-veiculo"
            v-model="filters.veiculoId"
            class="field__input"
            data-testid="filtro-veiculo"
          >
            <option value="">Todos os veículos</option>
            <option v-for="v in veiculos" :key="v.veiculoId" :value="v.veiculoId">
              {{ v.placa }} — {{ v.modelo }}
            </option>
          </select>
        </div>

        <div class="field">
          <label class="field__label" for="filtro-tipo">Tipo de evento</label>
          <select
            id="filtro-tipo"
            v-model="filters.tipoEvento"
            class="field__input"
            data-testid="filtro-tipo"
          >
            <option value="">Todos os tipos</option>
            <option value="SAIDA">Saída</option>
            <option value="CHEGADA">Chegada</option>
            <option value="ABASTECIMENTO">Abastecimento</option>
            <option value="PEDAGIO">Pedágio</option>
            <option value="RETIFICACAO">Retificação</option>
          </select>
        </div>

        <div class="field">
          <label class="field__label" for="filtro-inicio">Início</label>
          <input
            id="filtro-inicio"
            v-model="filters.inicioDate"
            class="field__input"
            type="date"
            data-testid="filtro-inicio"
          />
        </div>

        <div class="field">
          <label class="field__label" for="filtro-fim">Fim</label>
          <input
            id="filtro-fim"
            v-model="filters.fimDate"
            class="field__input"
            type="date"
            data-testid="filtro-fim"
          />
        </div>

        <div style="grid-column: 1 / -1;" class="inline-actions">
          <label class="checkbox-field">
            <input
              v-model="filters.apenasDivergenciasPendentes"
              type="checkbox"
              data-testid="filtro-divergencias"
            />
            <span>Apenas divergências pendentes</span>
          </label>

          <button type="submit" class="btn btn--primary" data-testid="btn-aplicar-filtros">
            Aplicar Filtros
          </button>

          <button
            type="button"
            class="btn"
            :disabled="exportingCsv"
            data-testid="btn-exportar-csv"
            @click="handleExportCsv"
          >
            {{ exportingCsv ? 'Exportando CSV...' : 'Exportar CSV' }}
          </button>
        </div>
      </form>
    </section>

    <section v-if="auditSuccess" class="alert alert--ok" role="status" data-testid="audit-success">
      <p class="alert__title">Retificação registrada</p>
      <p class="alert__body">{{ auditSuccess }}</p>
    </section>

    <ProblemAlert :error="auditError" test-id="audit-error" />

    <section class="card">
      <div class="table-wrap">
        <table class="audit-table" data-testid="audit-table">
          <thead>
            <tr>
              <th style="width: 13%;">Evento (UUID)</th>
              <th style="width: 10%;">Placa</th>
              <th style="width: 14%;">Tipo</th>
              <th style="width: 12%;">Hodômetro</th>
              <th style="width: 23%;">Status / Auditoria</th>
              <th style="width: 16%;">Data/Hora (UTC-3)</th>
              <th style="width: 12%;">Ação</th>
            </tr>
          </thead>
          <tbody>
            <tr v-if="loadingAudit">
              <td colspan="7">Carregando eventos do ledger...</td>
            </tr>
            <tr v-else-if="eventos.length === 0">
              <td colspan="7">Nenhum evento encontrado para os filtros selecionados.</td>
            </tr>
            <tr v-for="ev in eventos" v-else :key="ev.eventoId" :data-testid="`audit-row-${ev.eventoId}`">
              <td>
                <span
                  class="uuid-chip"
                  :title="ev.eventoId"
                  :data-full-uuid="ev.eventoId"
                  data-testid="uuid-chip"
                >
                  {{ shortUuid(ev.eventoId) }}
                </span>
              </td>
              <td class="mono">{{ placaForEvent(ev) }}</td>
              <td>{{ tipoLabel(ev) }}</td>
              <td class="mono">
                {{ ev.hodometro !== null && ev.hodometro !== undefined ? formatKm(ev.hodometro) : '—' }}
              </td>
              <td>
                <span class="badge" :class="statusBadgeForEvent(ev).cls">
                  {{ statusBadgeForEvent(ev).text }}
                </span>
                <div v-if="ev.motivoRetificacao" class="text-muted">
                  {{ ev.motivoRetificacao }}
                </div>
              </td>
              <td class="mono">{{ formatDateTimePtBr(ev.registradoEm) }}</td>
              <td>
                <button
                  v-if="ev.tipoEvento !== 'RETIFICACAO'"
                  type="button"
                  class="btn btn--sm-pad"
                  :data-testid="`btn-retificar-${ev.eventoId}`"
                  @click="openRetificacaoModal(ev)"
                >
                  Retificar
                </button>
                <span v-else class="text-muted">Encadeado</span>
              </td>
            </tr>
          </tbody>
        </table>
      </div>

      <div class="pagination-bar" data-testid="audit-pagination">
        <span class="text-muted">
          Página {{ auditMeta.page + 1 }} de {{ Math.max(auditMeta.totalPages, 1) }}
        </span>
        <div class="inline-actions">
          <button
            type="button"
            class="btn"
            :disabled="auditMeta.page <= 0 || loadingAudit"
            @click="loadAudit(auditMeta.page - 1)"
          >
            Anterior
          </button>
          <button
            type="button"
            class="btn"
            :disabled="auditMeta.page + 1 >= auditMeta.totalPages || loadingAudit"
            @click="loadAudit(auditMeta.page + 1)"
          >
            Próxima
          </button>
        </div>
      </div>
    </section>
  </template>

  <!-- ABA 2: VEÍCULOS -->
  <template v-else-if="activeTab === 'veiculos'">
    <section class="card" data-testid="gestao-veiculos-section">
      <div class="card__header">
        <h3 class="card__title">Cadastrar Novo Veículo</h3>
      </div>

      <ProblemAlert :error="veiculosError" test-id="veiculos-error" />

      <section v-if="veiculoSuccess" class="alert alert--ok" role="status" style="margin-bottom: 12px;">
        <p class="alert__title">Cadastro atualizado</p>
        <p class="alert__body">{{ veiculoSuccess }}</p>
      </section>

      <form class="form-grid form-grid--two" @submit.prevent="handleCreateVeiculo">
        <div class="field">
          <label class="field__label" for="novo-veiculo-placa">Placa</label>
          <input
            id="novo-veiculo-placa"
            v-model="novoVeiculo.placa"
            class="field__input mono"
            type="text"
            maxlength="8"
            placeholder="ex.: DEF-4G56"
            required
            data-testid="input-novo-veiculo-placa"
          />
        </div>
        <div class="field">
          <label class="field__label" for="novo-veiculo-modelo">Modelo</label>
          <input
            id="novo-veiculo-modelo"
            v-model="novoVeiculo.modelo"
            class="field__input"
            type="text"
            maxlength="80"
            placeholder="ex.: Fiat Argo 1.0"
            required
            data-testid="input-novo-veiculo-modelo"
          />
        </div>
        <div class="field">
          <label class="field__label" for="novo-veiculo-setor">Setor</label>
          <input
            id="novo-veiculo-setor"
            v-model="novoVeiculo.setor"
            class="field__input"
            type="text"
            maxlength="80"
            placeholder="ex.: Unidade Norte"
            required
            data-testid="input-novo-veiculo-setor"
          />
        </div>
        <div class="btn-group" style="align-self: end;">
          <button
            type="submit"
            class="btn btn--primary"
            :disabled="creatingVeiculo"
            data-testid="btn-criar-veiculo"
          >
            {{ creatingVeiculo ? 'Cadastrando...' : 'Cadastrar Veículo' }}
          </button>
        </div>
      </form>
    </section>

    <section class="card">
      <div class="card__header">
        <h3 class="card__title">Frota Cadastrada e Rotas de QR Code</h3>
        <span class="badge badge--neutral">{{ veiculos.length }} veículos</span>
      </div>

      <div class="table-wrap">
        <table class="audit-table" data-testid="veiculos-table">
          <thead>
            <tr>
              <th style="width: 14%;">Placa</th>
              <th style="width: 22%;">Modelo</th>
              <th style="width: 18%;">Setor</th>
              <th style="width: 12%;">Status</th>
              <th style="width: 20%;">Rota QR</th>
              <th style="width: 14%;">Ação</th>
            </tr>
          </thead>
          <tbody>
            <tr v-if="loadingVeiculos">
              <td colspan="6">Carregando veículos...</td>
            </tr>
            <tr v-for="v in veiculos" v-else :key="v.veiculoId">
              <td class="mono">{{ v.placa }}</td>
              <td>{{ v.modelo }}</td>
              <td>{{ v.setor }}</td>
              <td>
                <span class="badge" :class="v.status === 'ATIVO' ? 'badge--ok' : 'badge--danger'">
                  {{ v.status === 'ATIVO' ? 'Ativo' : 'Inativo' }}
                </span>
              </td>
              <td>
                <RouterLink :to="v.qrCodeUrl" class="mono uuid-chip" :title="v.qrCodeUrl">
                  {{ formatShortQrUrl(v.qrCodeUrl) }}
                </RouterLink>
              </td>
              <td>
                <button
                  type="button"
                  class="btn btn--sm-pad"
                  :data-testid="`btn-toggle-veiculo-${v.placa}`"
                  @click="toggleVeiculoStatus(v)"
                >
                  {{ v.status === 'ATIVO' ? 'Inativar' : 'Ativar' }}
                </button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>
  </template>

  <!-- ABA 3: CONDUTORES -->
  <template v-else>
    <section class="card" data-testid="gestao-condutores-section">
      <div class="card__header">
        <h3 class="card__title">Cadastrar Novo Condutor</h3>
      </div>

      <ProblemAlert :error="condutoresError" test-id="condutores-error" />

      <section v-if="condutorSuccess" class="alert alert--ok" role="status" style="margin-bottom: 12px;">
        <p class="alert__title">Condutor atualizado</p>
        <p class="alert__body">{{ condutorSuccess }}</p>
      </section>

      <form class="form-grid form-grid--two" @submit.prevent="handleCreateCondutor">
        <div class="field">
          <label class="field__label" for="novo-condutor-nome">Nome completo</label>
          <input
            id="novo-condutor-nome"
            v-model="novoCondutor.nome"
            class="field__input"
            type="text"
            placeholder="ex.: Carlos Pereira"
            required
            data-testid="input-novo-condutor-nome"
          />
        </div>
        <div class="field">
          <label class="field__label" for="novo-condutor-matricula">Matrícula corporativa</label>
          <input
            id="novo-condutor-matricula"
            v-model="novoCondutor.matriculaCorporativa"
            class="field__input mono"
            type="text"
            placeholder="ex.: carlos.pereira"
            required
            data-testid="input-novo-condutor-matricula"
          />
        </div>
        <div class="field">
          <label class="field__label" for="novo-condutor-cnh">Validade da CNH</label>
          <input
            id="novo-condutor-cnh"
            v-model="novoCondutor.validadeCnh"
            class="field__input"
            type="date"
            required
            data-testid="input-novo-condutor-cnh"
          />
        </div>
        <div class="btn-group" style="align-self: end;">
          <button
            type="submit"
            class="btn btn--primary"
            :disabled="creatingCondutor"
            data-testid="btn-criar-condutor"
          >
            {{ creatingCondutor ? 'Cadastrando...' : 'Cadastrar Condutor' }}
          </button>
        </div>
      </form>
    </section>

    <section class="card">
      <div class="card__header">
        <h3 class="card__title">Condutores e Validade de CNH</h3>
        <span class="badge badge--neutral">{{ condutores.length }} condutores</span>
      </div>

      <div class="table-wrap">
        <table class="audit-table" data-testid="condutores-table">
          <thead>
            <tr>
              <th style="width: 22%;">Nome</th>
              <th style="width: 18%;">Matrícula</th>
              <th style="width: 22%;">Validade CNH</th>
              <th style="width: 14%;">Status</th>
              <th style="width: 24%;">Ações</th>
            </tr>
          </thead>
          <tbody>
            <tr v-if="loadingCondutores">
              <td colspan="5">Carregando condutores...</td>
            </tr>
            <tr v-for="c in condutores" v-else :key="c.condutorId">
              <td>{{ c.nome }}</td>
              <td class="mono">{{ c.matriculaCorporativa }}</td>
              <td>
                <input
                  v-model="cnhDrafts[c.condutorId]"
                  class="field__input mono"
                  type="date"
                  :aria-label="`Validade CNH de ${c.nome}`"
                  :data-testid="`input-cnh-${c.matriculaCorporativa}`"
                />
              </td>
              <td>
                <span class="badge" :class="c.habilitado ? 'badge--ok' : 'badge--danger'">
                  {{ c.habilitado ? 'Habilitado' : 'Desabilitado' }}
                </span>
              </td>
              <td>
                <div class="inline-actions">
                  <button
                    type="button"
                    class="btn btn--sm-pad"
                    :data-testid="`btn-salvar-cnh-${c.matriculaCorporativa}`"
                    @click="saveCondutor(c)"
                  >
                    Salvar CNH
                  </button>
                  <button
                    type="button"
                    class="btn btn--sm-pad"
                    :data-testid="`btn-toggle-condutor-${c.matriculaCorporativa}`"
                    @click="saveCondutor(c, !c.habilitado)"
                  >
                    {{ c.habilitado ? 'Desabilitar' : 'Reabilitar' }}
                  </button>
                </div>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </section>
  </template>

  <!-- MODAL DE RETIFICAÇÃO FORMAL -->
  <div
    v-if="retificacaoTarget"
    class="modal-overlay"
    role="dialog"
    aria-modal="true"
    aria-labelledby="retificacao-modal-title"
  >
    <section class="confirm-modal modal-dialog" data-testid="modal-retificacao">
      <div class="card__header">
        <h3 id="retificacao-modal-title" class="card__title">Emitir Retificação Formal</h3>
        <span class="badge badge--warn">Ledger Append-Only</span>
      </div>

      <p class="alert__body">
        O evento original permanecerá preservado no histórico. Esta ação grava um novo evento encadeado
        e resolve divergências pendentes vinculadas ao evento original.
      </p>

      <div class="confirm-modal__summary">
        <div class="kv-row">
          <span class="kv-row__key">Evento original</span>
          <span
            class="kv-row__val uuid-chip"
            :title="retificacaoTarget.eventoId"
            :data-full-uuid="retificacaoTarget.eventoId"
          >
            {{ shortUuid(retificacaoTarget.eventoId) }}
          </span>
        </div>
        <div class="kv-row">
          <span class="kv-row__key">Placa</span>
          <span class="kv-row__val mono">{{ placaForEvent(retificacaoTarget) }}</span>
        </div>
        <div class="kv-row">
          <span class="kv-row__key">Hodômetro atual</span>
          <span class="kv-row__val mono">
            {{ retificacaoTarget.hodometro !== null && retificacaoTarget.hodometro !== undefined ? formatKm(retificacaoTarget.hodometro) : '—' }}
          </span>
        </div>
      </div>

      <ProblemAlert :error="retificacaoError" test-id="retificacao-error" />

      <form class="form-grid" @submit.prevent="submitRetificacao">
        <div class="field">
          <label class="field__label" for="retificacao-novo-km">Novo hodômetro efetivo (km)</label>
          <input
            id="retificacao-novo-km"
            v-model="retificacaoHodometro"
            class="field__input mono"
            type="number"
            min="0"
            required
            data-testid="input-retificacao-hodometro"
          />
        </div>

        <div class="field">
          <label class="field__label" for="retificacao-motivo">Motivo formal da retificação</label>
          <textarea
            id="retificacao-motivo"
            v-model="retificacaoMotivo"
            class="field__input"
            rows="3"
            minlength="5"
            maxlength="300"
            placeholder="Descreva a justificativa (mínimo 5 caracteres)"
            required
            data-testid="input-retificacao-motivo"
          />
        </div>

        <div class="btn-group">
          <button
            type="submit"
            class="btn btn--primary"
            :disabled="retificacaoSubmitting"
            data-testid="btn-confirmar-retificacao"
          >
            {{ retificacaoSubmitting ? 'Emitindo...' : 'Confirmar Retificação' }}
          </button>
          <button
            type="button"
            class="btn"
            :disabled="retificacaoSubmitting"
            data-testid="btn-cancelar-retificacao"
            @click="closeRetificacaoModal"
          >
            Cancelar
          </button>
        </div>
      </form>
    </section>
  </div>
</template>
