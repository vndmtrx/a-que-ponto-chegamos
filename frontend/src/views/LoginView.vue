<script setup lang="ts">
import { computed, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { apiClient, ApiError } from '../api/client';
import ProblemAlert from '../components/ProblemAlert.vue';
import { authState } from '../stores/auth';

const router = useRouter();
const route = useRoute();

const usuario = ref('');
const senha = ref('');
const loading = ref(false);
const error = ref<ApiError | string | null>(null);

const showDemoShortcuts = computed(() => {
  return import.meta.env.DEV || import.meta.env.VITE_DEMO_SHORTCUTS !== 'false';
});

const demoProfiles = [
  {
    usuario: 'condutor.ok',
    label: 'Condutor Habilitado (condutor.ok)',
    subtitle: 'Maria Silva • CNH válida até 2028 • ROLE_SERVIDOR',
    badge: 'OK',
    badgeClass: 'badge--ok',
  },
  {
    usuario: 'condutor.vencido',
    label: 'Condutor CNH Vencida (condutor.vencido)',
    subtitle: 'Roberto Lima • CNH vencida em 11/2026 • Teste de bloqueio',
    badge: 'CNH Vencida',
    badgeClass: 'badge--warn',
  },
  {
    usuario: 'gestao.frota',
    label: 'Gestão da Frota (gestao.frota)',
    subtitle: 'Ana Gestora • Auditoria, Retificações e Cadastros • ROLE_GESTAO_FROTA',
    badge: 'Gestão',
    badgeClass: 'badge--neutral',
  },
] as const;

function resolveRedirectTarget(): string {
  const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '';
  if (redirect && redirect.startsWith('/') && !redirect.startsWith('//')) {
    return redirect;
  }
  return '/';
}

async function performLogin(loginUser: string, loginPass: string): Promise<void> {
  if (!loginUser.trim() || !loginPass) {
    error.value = 'Informe usuário corporativo e senha para entrar.';
    return;
  }

  loading.value = true;
  error.value = null;

  try {
    await apiClient.login({ usuario: loginUser.trim(), senha: loginPass });
    const target = resolveRedirectTarget();
    await router.replace(target);
  } catch (err) {
    error.value = err instanceof ApiError ? err : 'Erro inesperado ao autenticar.';
  } finally {
    loading.value = false;
  }
}

function handleSubmit(): void {
  void performLogin(usuario.value, senha.value);
}

function handleDemoLogin(demoUser: string): void {
  usuario.value = demoUser;
  senha.value = 'senha123';
  void performLogin(demoUser, 'senha123');
}
</script>

<template>
  <div class="login-shell">
    <section v-if="authState.sessionNotice" class="alert alert--warn" role="status">
      <p class="alert__title">Sessão encerrada</p>
      <p class="alert__body">{{ authState.sessionNotice }}</p>
    </section>

    <ProblemAlert :error="error" test-id="login-error" />

    <section class="card" aria-labelledby="login-title">
      <div class="card__header">
        <h2 id="login-title" class="card__title">Acesso ao Livro de Bordo</h2>
        <span class="badge badge--neutral">LDAP Corporativo</span>
      </div>

      <p class="text-muted">
        Autentique-se com suas credenciais corporativas para registrar eventos no pátio ou auditar a frota.
      </p>

      <form class="form-grid" @submit.prevent="handleSubmit">
        <div class="field">
          <label class="field__label" for="login-usuario">Usuário</label>
          <input
            id="login-usuario"
            v-model="usuario"
            class="field__input"
            type="text"
            autocomplete="username"
            placeholder="ex.: condutor.ok"
            required
            data-testid="input-usuario"
          />
        </div>

        <div class="field">
          <label class="field__label" for="login-senha">Senha</label>
          <input
            id="login-senha"
            v-model="senha"
            class="field__input"
            type="password"
            autocomplete="current-password"
            placeholder="Sua senha"
            required
            data-testid="input-senha"
          />
        </div>

        <div class="btn-group">
          <button
            type="submit"
            class="btn btn--primary btn--full"
            :disabled="loading"
            data-testid="btn-entrar"
          >
            {{ loading ? 'Autenticando...' : 'Entrar' }}
          </button>
        </div>
      </form>
    </section>

    <section
      v-if="showDemoShortcuts"
      class="card card--subtle"
      aria-labelledby="demo-title"
      data-testid="demo-shortcuts"
    >
      <div class="card__header">
        <h3 id="demo-title" class="card__title">Atalhos de Demonstração (1 toque)</h3>
        <span class="badge badge--neutral mono">senha123</span>
      </div>

      <div class="demo-shortcuts">
        <button
          v-for="profile in demoProfiles"
          :key="profile.usuario"
          type="button"
          class="btn demo-btn"
          :disabled="loading"
          :data-testid="`demo-login-${profile.usuario}`"
          @click="handleDemoLogin(profile.usuario)"
        >
          <span class="demo-btn__meta">
            <span>{{ profile.label }}</span>
            <span class="demo-btn__sub">{{ profile.subtitle }}</span>
          </span>
          <span class="badge" :class="profile.badgeClass">{{ profile.badge }}</span>
        </button>
      </div>
    </section>
  </div>
</template>
