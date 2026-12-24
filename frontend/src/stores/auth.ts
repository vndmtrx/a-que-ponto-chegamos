import { computed, reactive } from 'vue';
import type { AuthTokenResponse, JwtClaims, Papel } from '../types/api';

const STORAGE_KEY = 'frota_ledger_session_v1';

interface PersistedSession {
  accessToken: string;
  refreshToken: string;
  papeis: Papel[];
}

function decodeJwtPayload(token: string): JwtClaims | null {
  try {
    const parts = token.split('.');
    if (parts.length < 2) return null;
    const base64Url = parts[1];
    const base64 = base64Url.replace(/-/g, '+').replace(/_/g, '/');
    const padded = base64.padEnd(base64.length + ((4 - (base64.length % 4)) % 4), '=');
    const binary = atob(padded);
    const bytes = Uint8Array.from(binary, (c) => c.charCodeAt(0));
    const json = new TextDecoder().decode(bytes);
    return JSON.parse(json) as JwtClaims;
  } catch {
    return null;
  }
}

function loadInitialSession(): PersistedSession | null {
  if (typeof window === 'undefined') return null;
  try {
    const raw = window.localStorage.getItem(STORAGE_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw) as Partial<PersistedSession>;
    if (!parsed.accessToken || !parsed.refreshToken) return null;
    return {
      accessToken: parsed.accessToken,
      refreshToken: parsed.refreshToken,
      papeis: Array.isArray(parsed.papeis) ? parsed.papeis : [],
    };
  } catch {
    return null;
  }
}

const initial = loadInitialSession();

export const authState = reactive<{
  accessToken: string | null;
  refreshToken: string | null;
  papeis: Papel[];
  claims: JwtClaims | null;
  sessionNotice: string | null;
}>({
  accessToken: initial?.accessToken ?? null,
  refreshToken: initial?.refreshToken ?? null,
  papeis: initial?.papeis ?? [],
  claims: initial?.accessToken ? decodeJwtPayload(initial.accessToken) : null,
  sessionNotice: null,
});

export const isAuthenticated = computed(() => Boolean(authState.accessToken));

export function hasRole(role: Papel): boolean {
  if (authState.papeis.includes(role)) return true;
  if (authState.claims?.papeis?.includes(role)) return true;
  return false;
}

export const isGestaoFrota = computed(() => hasRole('ROLE_GESTAO_FROTA'));

export function setSession(res: AuthTokenResponse): void {
  const claims = decodeJwtPayload(res.accessToken);
  const papeis =
    res.papeis && res.papeis.length > 0
      ? res.papeis
      : claims?.papeis ?? [];

  authState.accessToken = res.accessToken;
  authState.refreshToken = res.refreshToken;
  authState.papeis = papeis;
  authState.claims = claims;
  authState.sessionNotice = null;

  if (typeof window !== 'undefined') {
    window.localStorage.setItem(
      STORAGE_KEY,
      JSON.stringify({
        accessToken: res.accessToken,
        refreshToken: res.refreshToken,
        papeis,
      } satisfies PersistedSession)
    );
  }
}

export function clearSession(notice?: string): void {
  authState.accessToken = null;
  authState.refreshToken = null;
  authState.papeis = [];
  authState.claims = null;
  authState.sessionNotice = notice ?? null;

  if (typeof window !== 'undefined') {
    window.localStorage.removeItem(STORAGE_KEY);
  }
}
