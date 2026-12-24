<script setup lang="ts">
import { onMounted } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { apiClient, registerUnauthorizedHandler } from './api/client';
import { authState, isAuthenticated, isGestaoFrota } from './stores/auth';

const router = useRouter();
const route = useRoute();

onMounted(() => {
  registerUnauthorizedHandler(() => {
    if (route.name !== 'login') {
      void router.replace({
        name: 'login',
        query: { redirect: route.fullPath },
      });
    }
  });
});

async function handleLogout(): Promise<void> {
  await apiClient.logout();
  await router.replace({ name: 'login' });
}
</script>

<template>
  <header class="app-header">
    <div class="app-header__inner">
      <div class="app-brand">
        <h1 class="app-brand__title">Livro de Bordo da Frota</h1>
        <p class="app-brand__subtitle">QR Code do Painel • Ledger Append-Only</p>
      </div>

      <div v-if="isAuthenticated" class="header-actions">
        <nav class="header-nav" aria-label="Navegação principal">
          <RouterLink
            to="/"
            class="btn"
            :class="{ 'btn--active': route.name === 'home' }"
            data-testid="nav-home"
          >
            QR Pátio
          </RouterLink>
          <RouterLink
            v-if="isGestaoFrota"
            to="/gestao"
            class="btn"
            :class="{ 'btn--active': route.name === 'gestao' }"
            data-testid="nav-gestao"
          >
            Gestão
          </RouterLink>
        </nav>

        <span class="badge badge--neutral mono" data-testid="user-badge">
          {{ authState.claims?.sub ?? 'Autenticado' }}
        </span>

        <button
          type="button"
          class="btn"
          data-testid="btn-logout"
          @click="handleLogout"
        >
          Sair
        </button>
      </div>
    </div>
  </header>

  <main class="container">
    <RouterView />
  </main>
</template>
