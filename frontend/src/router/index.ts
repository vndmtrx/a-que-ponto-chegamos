import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router';
import { hasRole, isAuthenticated } from '../stores/auth';
import LoginView from '../views/LoginView.vue';
import HomeQrView from '../views/HomeQrView.vue';
import VehicleFieldView from '../views/VehicleFieldView.vue';
import GestaoView from '../views/GestaoView.vue';

const routes: RouteRecordRaw[] = [
  {
    path: '/login',
    name: 'login',
    component: LoginView,
    meta: { public: true },
  },
  {
    path: '/',
    name: 'home',
    component: HomeQrView,
    meta: { requiresAuth: true },
  },
  {
    path: '/veiculos/:veiculoId',
    name: 'veiculo-field',
    component: VehicleFieldView,
    meta: { requiresAuth: true },
  },
  {
    path: '/v/:veiculoId',
    name: 'veiculo-qr-alias',
    component: VehicleFieldView,
    meta: { requiresAuth: true },
  },
  {
    path: '/gestao',
    name: 'gestao',
    component: GestaoView,
    meta: { requiresAuth: true, requiresRole: 'ROLE_GESTAO_FROTA' },
  },
  {
    path: '/:pathMatch(.*)*',
    redirect: '/',
  },
];

export const router = createRouter({
  history: createWebHistory(),
  routes,
});

router.beforeEach((to) => {
  if (to.meta.public) {
    if (to.name === 'login' && isAuthenticated.value) {
      const redirect = typeof to.query.redirect === 'string' ? to.query.redirect : '';
      if (redirect && redirect.startsWith('/')) {
        return redirect;
      }
      return { name: 'home' };
    }
    return true;
  }

  if (to.meta.requiresAuth && !isAuthenticated.value) {
    return {
      name: 'login',
      query: { redirect: to.fullPath },
    };
  }

  if (to.meta.requiresRole === 'ROLE_GESTAO_FROTA' && !hasRole('ROLE_GESTAO_FROTA')) {
    return {
      name: 'home',
      query: { forbidden: 'gestao' },
    };
  }

  return true;
});
