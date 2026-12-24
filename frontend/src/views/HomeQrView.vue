<script setup lang="ts">
import { onMounted, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { apiClient, ApiError } from '../api/client';
import ProblemAlert from '../components/ProblemAlert.vue';
import { isGestaoFrota } from '../stores/auth';
import type { VeiculoEstadoResponse } from '../types/api';
import { formatKm } from '../utils/format';
import { isValidUuid } from '../utils/uuid';

interface DemoVehicleSlot {
  veiculoId: string;
  fallbackPlaca: string;
  fallbackHint: string;
  loading: boolean;
  data: VeiculoEstadoResponse | null;
  error: ApiError | string | null;
}

const DEMO_VEHICLES: Array<{ id: string; placa: string; hint: string }> = [
  {
    id: '550e8400-e29b-41d4-a716-446655440000',
    placa: 'ABC-1D23',
    hint: 'Veículo operacional no pátio (Ativo)',
  },
  {
    id: '550e8400-e29b-41d4-a716-446655440001',
    placa: 'XYZ-9K88',
    hint: 'Veículo em manutenção (Inativo)',
  },
];

const router = useRouter();
const route = useRoute();

const slots = ref<DemoVehicleSlot[]>(
  DEMO_VEHICLES.map((v) => ({
    veiculoId: v.id,
    fallbackPlaca: v.placa,
    fallbackHint: v.hint,
    loading: true,
    data: null,
    error: null,
  }))
);

const manualUuid = ref('');
const manualUuidError = ref<string | null>(null);

async function loadDemoVehicles(): Promise<void> {
  await Promise.all(
    slots.value.map(async (slot) => {
      slot.loading = true;
      slot.error = null;
      try {
        slot.data = await apiClient.getVeiculoEstado(slot.veiculoId);
      } catch (err) {
        slot.error = err instanceof ApiError ? err : 'Não foi possível consultar este veículo.';
      } finally {
        slot.loading = false;
      }
    })
  );
}

function openVehicle(veiculoId: string): void {
  void router.push(`/veiculos/${veiculoId}`);
}

function handleManualJump(): void {
  const trimmed = manualUuid.value.trim();
  if (!isValidUuid(trimmed)) {
    manualUuidError.value =
      'Informe um UUID v4 válido (ex.: 550e8400-e29b-41d4-a716-446655440000).';
    return;
  }
  manualUuidError.value = null;
  openVehicle(trimmed);
}

onMounted(() => {
  void loadDemoVehicles();
});
</script>

<template>
  <section
    v-if="route.query.forbidden === 'gestao'"
    class="alert alert--warn"
    role="status"
    data-testid="alert-gestao-forbidden"
  >
    <p class="alert__title">Acesso exclusivo ao Setor de Gestão da Frota</p>
    <p class="alert__body">
      O perfil atual possui permissão operacional de pátio (<span class="mono">ROLE_SERVIDOR</span>).
      Para acessar auditoria, cadastros e retificações, entre com o perfil <span class="mono">gestao.frota</span>.
    </p>
  </section>

  <section v-if="isGestaoFrota" class="card card--subtle" data-testid="gestao-quick-card">
    <div class="card__header">
      <h2 class="card__title">Painel do Setor de Gestão da Frota</h2>
      <span class="badge badge--ok">ROLE_GESTAO_FROTA</span>
    </div>
    <p class="text-muted">
      Acesse a trilha de auditoria, exportação CSV, retificações formais e o cadastro de veículos e condutores.
    </p>
    <div class="btn-group">
      <RouterLink to="/gestao" class="btn btn--primary btn--full" data-testid="link-gestao-frota">
        Abrir Painel de Gestão
      </RouterLink>
    </div>
  </section>

  <section class="card" aria-labelledby="qr-title">
    <div class="card__header">
      <div>
        <h2 id="qr-title" class="card__title">Simular leitura de QR Code</h2>
        <p class="text-muted">
          Selecione em 1 toque o adesivo do painel ou informe o UUID do veículo.
        </p>
      </div>
      <button
        type="button"
        class="btn"
        data-testid="btn-recarregar-qr"
        @click="loadDemoVehicles"
      >
        Atualizar Pátio
      </button>
    </div>

    <div class="vehicle-grid">
      <article
        v-for="slot in slots"
        :key="slot.veiculoId"
        class="card card--subtle vehicle-card"
        :data-testid="`qr-card-${slot.data?.placa ?? slot.fallbackPlaca}`"
      >
        <div class="card__header">
          <span class="mono card__title">{{ slot.data?.placa ?? slot.fallbackPlaca }}</span>
          <span
            v-if="slot.data"
            class="badge"
            :class="slot.data.status === 'ATIVO' ? 'badge--ok' : 'badge--danger'"
          >
            {{ slot.data.status === 'ATIVO' ? 'Veículo Ativo' : 'Inativo / Manutenção' }}
          </span>
          <span v-else-if="slot.loading" class="badge badge--neutral">Consultando...</span>
          <span v-else class="badge badge--danger">Indisponível</span>
        </div>

        <template v-if="slot.data">
          <div class="vehicle-meta">
            <span>{{ slot.data.modelo }}</span>
            <span class="badge badge--neutral">{{ slot.data.setor }}</span>
          </div>
          <div class="vehicle-meta">
            <span class="badge badge--neutral mono">
              Hodômetro: {{ formatKm(slot.data.ultimoHodometroEfetivo) }}
            </span>
            <span
              class="badge"
              :class="slot.data.viagemAberta ? 'badge--warn' : 'badge--neutral'"
            >
              {{ slot.data.viagemAberta ? 'Viagem em andamento' : 'Sem viagem aberta' }}
            </span>
          </div>
        </template>

        <template v-else-if="slot.error">
          <ProblemAlert :error="slot.error" />
        </template>

        <p v-else class="text-muted">{{ slot.fallbackHint }}</p>

        <div class="btn-group">
          <button
            type="button"
            class="btn btn--primary btn--full"
            :data-testid="`btn-ler-qr-${slot.data?.placa ?? slot.fallbackPlaca}`"
            @click="openVehicle(slot.veiculoId)"
          >
            Ler QR Code ({{ slot.data?.placa ?? slot.fallbackPlaca }})
          </button>
        </div>
      </article>
    </div>
  </section>

  <section class="card card--subtle" aria-labelledby="manual-uuid-title">
    <div class="card__header">
      <h3 id="manual-uuid-title" class="card__title">Acesso direto por UUID do QR Code</h3>
    </div>

    <ProblemAlert v-if="manualUuidError" :error="manualUuidError" />

    <form class="form-grid" @submit.prevent="handleManualJump">
      <div class="field">
        <label class="field__label" for="manual-veiculo-uuid">UUID do veículo</label>
        <input
          id="manual-veiculo-uuid"
          v-model="manualUuid"
          class="field__input mono"
          type="text"
          placeholder="550e8400-e29b-41d4-a716-446655440000"
          data-testid="input-manual-uuid"
        />
        <span class="field__hint">Equivalente à leitura direta da URL /v/{veiculoId}.</span>
      </div>
      <div class="btn-group">
        <button type="submit" class="btn btn--full" data-testid="btn-abrir-uuid">
          Abrir Livro de Bordo
        </button>
      </div>
    </form>
  </section>
</template>
