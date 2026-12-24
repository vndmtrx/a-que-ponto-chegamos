<script setup lang="ts">
import { computed } from 'vue';
import { ApiError } from '../api/client';
import type { ProblemDetail } from '../types/api';

const props = defineProps<{
  error: ApiError | ProblemDetail | string | null;
  testId?: string;
}>();

const normalized = computed<{
  title: string;
  detail: string;
  errorCode?: string;
  violations?: Array<{ field: string; message: string }>;
} | null>(() => {
  if (!props.error) return null;

  if (typeof props.error === 'string') {
    return {
      title: 'Não foi possível concluir a operação',
      detail: props.error,
    };
  }

  if (props.error instanceof ApiError) {
    const p = props.error.problem;
    if (p) {
      return {
        title: titleForErrorCode(p.errorCode, p.title),
        detail: p.detail,
        errorCode: p.errorCode,
        violations: p.violations,
      };
    }
    return {
      title: props.error.isNetworkError ? 'Falha de comunicação com o servidor' : 'Erro na operação',
      detail: props.error.message,
    };
  }

  return {
    title: titleForErrorCode(props.error.errorCode, props.error.title),
    detail: props.error.detail,
    errorCode: props.error.errorCode,
    violations: props.error.violations,
  };
});

function titleForErrorCode(code: string | undefined, fallback: string): string {
  switch (code) {
    case 'CNH_EXPIRADA':
      return 'Saída bloqueada: CNH com validade expirada';
    case 'CONDUTOR_INATIVO':
      return 'Saída bloqueada: condutor desabilitado';
    case 'VEICULO_INATIVO':
      return 'Operação bloqueada: veículo fora de operação';
    case 'CHEGADA_SEM_VIAGEM_ABERTA':
      return 'Chegada não registrada: sem viagem aberta';
    case 'IDEMPOTENCY_CONFLICT':
      return 'Conflito de idempotência detectado';
    case 'RETIFICACAO_NAO_AUTORIZADA':
      return 'Acesso restrito ao Setor de Gestão da Frota';
    case 'VALIDACAO_ENTRADA':
      return 'Verifique os campos informados';
    case 'CREDENCIAIS_INVALIDAS':
      return 'Credenciais inválidas';
    case 'LDAP_INDISPONIVEL':
      return 'Diretório corporativo temporariamente indisponível';
    default:
      return fallback || 'Não foi possível concluir a operação';
  }
}
</script>

<template>
  <section
    v-if="normalized"
    class="alert alert--danger"
    role="alert"
    :data-testid="testId ?? 'problem-alert'"
  >
    <p class="alert__title">
      {{ normalized.title }}
      <span v-if="normalized.errorCode" class="badge badge--danger mono problem-code">
        {{ normalized.errorCode }}
      </span>
    </p>
    <p class="alert__body">{{ normalized.detail }}</p>
    <ul v-if="normalized.violations && normalized.violations.length > 0" class="problem-violations">
      <li v-for="(v, idx) in normalized.violations" :key="`${v.field}-${idx}`">
        <span class="mono">{{ v.field }}</span>: {{ v.message }}
      </li>
    </ul>
  </section>
</template>
