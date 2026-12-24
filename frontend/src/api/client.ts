import { authState, clearSession, setSession } from '../stores/auth';
import type {
  AbastecimentoRegistradoResponse,
  AtualizarCondutorRequest,
  AtualizarVeiculoRequest,
  AuditoriaEventoPage,
  AuthTokenResponse,
  ChegadaRegistradaResponse,
  CondutorPage,
  CondutorPublicoItem,
  CondutorResponse,
  CriarCondutorRequest,
  CriarVeiculoRequest,
  EventoLedgerResumo,
  LoginRequest,
  ProblemDetail,
  RegistrarAbastecimentoRequest,
  RegistrarChegadaRequest,
  RegistrarPedagioRequest,
  RegistrarRetificacaoRequest,
  RegistrarSaidaRequest,
  SaidaRegistradaResponse,
  TipoEvento,
  VeiculoEstadoResponse,
  VeiculoGestaoPage,
  VeiculoGestaoResponse,
} from '../types/api';

export const API_BASE_URL: string =
  import.meta.env.VITE_API_BASE_URL ?? (import.meta.env.DEV ? 'http://localhost:8080' : '');

export class ApiError extends Error {
  public readonly status: number;
  public readonly problem: ProblemDetail | null;
  public readonly isNetworkError: boolean;

  constructor(
    message: string,
    status: number,
    problem: ProblemDetail | null = null,
    isNetworkError = false
  ) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.problem = problem;
    this.isNetworkError = isNetworkError;
  }

  get errorCode(): string | undefined {
    return this.problem?.errorCode;
  }
}

let refreshPromise: Promise<string | null> | null = null;
let unauthorizedHandler: ((reason?: string) => void) | null = null;

export function registerUnauthorizedHandler(handler: (reason?: string) => void): void {
  unauthorizedHandler = handler;
}

function buildUrl(path: string, query?: Record<string, string | number | boolean | undefined | null>): string {
  const normalizedBase = API_BASE_URL.replace(/\/+$/, '');
  const normalizedPath = path.startsWith('/') ? path : `/${path}`;
  const url = `${normalizedBase}${normalizedPath}`;
  if (!query) return url;

  const params = new URLSearchParams();
  for (const [key, val] of Object.entries(query)) {
    if (val !== undefined && val !== null && val !== '') {
      params.set(key, String(val));
    }
  }
  const qs = params.toString();
  return qs ? `${url}?${qs}` : url;
}

async function parseProblemDetail(response: Response): Promise<ProblemDetail | null> {
  const contentType = response.headers.get('content-type') ?? '';
  if (!contentType.includes('json')) {
    return null;
  }
  try {
    const data = (await response.json()) as Partial<ProblemDetail>;
    if (data && typeof data === 'object' && ('detail' in data || 'errorCode' in data || 'title' in data)) {
      return {
        type: data.type ?? 'about:blank',
        title: data.title ?? 'Erro na operação',
        status: data.status ?? response.status,
        detail: data.detail ?? data.title ?? 'Não foi possível concluir a solicitação.',
        instance: data.instance,
        errorCode: data.errorCode ?? 'VALIDACAO_ENTRADA',
        violations: Array.isArray(data.violations) ? data.violations : undefined,
      };
    }
    return null;
  } catch {
    return null;
  }
}

async function executeRefresh(): Promise<string | null> {
  const currentRefresh = authState.refreshToken;
  if (!currentRefresh) {
    clearSession();
    return null;
  }

  try {
    const response = await fetch(buildUrl('/api/v1/auth/refresh'), {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        Accept: 'application/json, application/problem+json',
      },
      body: JSON.stringify({ refreshToken: currentRefresh }),
    });

    if (!response.ok) {
      const problem = await parseProblemDetail(response);
      const reason =
        problem?.errorCode === 'REFRESH_TOKEN_REUSE_DETECTED'
          ? 'Sessão encerrada por segurança devido a reuso de token. Faça login novamente.'
          : problem?.detail ?? 'Sua sessão expirou. Faça login novamente.';
      clearSession(reason);
      unauthorizedHandler?.(reason);
      return null;
    }

    const tokens = (await response.json()) as AuthTokenResponse;
    setSession(tokens);
    return tokens.accessToken;
  } catch {
    return null;
  }
}

async function ensureRefreshedToken(failedAccessToken: string | null): Promise<string | null> {
  if (authState.accessToken && authState.accessToken !== failedAccessToken) {
    return authState.accessToken;
  }
  if (!refreshPromise) {
    refreshPromise = executeRefresh().finally(() => {
      refreshPromise = null;
    });
  }
  return refreshPromise;
}

interface RequestOptions {
  method?: 'GET' | 'POST' | 'PATCH' | 'DELETE';
  body?: unknown;
  headers?: Record<string, string>;
  query?: Record<string, string | number | boolean | undefined | null>;
  skipAuth?: boolean;
  skipRefresh?: boolean;
}

async function apiFetchRaw(path: string, options: RequestOptions = {}): Promise<Response> {
  const method = options.method ?? 'GET';
  const url = buildUrl(path, options.query);
  const usedToken = options.skipAuth ? null : authState.accessToken;

  const makeHeaders = (token: string | null): Record<string, string> => {
    const headers: Record<string, string> = {
      Accept: 'application/json, application/hal+json, application/problem+json',
      ...options.headers,
    };
    if (options.body !== undefined && !headers['Content-Type']) {
      headers['Content-Type'] = 'application/json';
    }
    if (!options.skipAuth && token) {
      headers.Authorization = `Bearer ${token}`;
    }
    return headers;
  };

  let response: Response;
  try {
    response = await fetch(url, {
      method,
      headers: makeHeaders(usedToken),
      body: options.body !== undefined ? JSON.stringify(options.body) : undefined,
    });
  } catch {
    throw new ApiError(
      'Falha de conexão com o servidor. Se você já confirmou o lançamento, mantenha os mesmos dados e tente novamente — a chave de idempotência evitará duplicidade.',
      0,
      null,
      true
    );
  }

  if (response.status === 401 && !options.skipAuth && !options.skipRefresh && authState.refreshToken) {
    const newToken = await ensureRefreshedToken(usedToken);
    if (newToken) {
      try {
        response = await fetch(url, {
          method,
          headers: makeHeaders(newToken),
          body: options.body !== undefined ? JSON.stringify(options.body) : undefined,
        });
      } catch {
        throw new ApiError(
          'Falha de conexão com o servidor após renovar a sessão. Tente novamente.',
          0,
          null,
          true
        );
      }
    }
  }

  if (!response.ok) {
    const problem = await parseProblemDetail(response);
    if (
      response.status === 401 &&
      !options.skipAuth &&
      !options.skipRefresh &&
      authState.accessToken !== null
    ) {
      const reason = problem?.detail ?? 'Sessão expirada. Faça login novamente.';
      clearSession(reason);
      unauthorizedHandler?.(reason);
    }
    throw new ApiError(
      problem?.detail ?? `Erro HTTP ${response.status}`,
      response.status,
      problem,
      false
    );
  }

  return response;
}

async function apiRequest<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const response = await apiFetchRaw(path, options);
  if (response.status === 204) {
    return undefined as T;
  }
  return (await response.json()) as T;
}

export const apiClient = {
  async login(payload: LoginRequest): Promise<AuthTokenResponse> {
    const res = await apiRequest<AuthTokenResponse>('/api/v1/auth/login', {
      method: 'POST',
      body: payload,
      skipAuth: true,
      skipRefresh: true,
    });
    setSession(res);
    return res;
  },

  async logout(): Promise<void> {
    const refreshToken = authState.refreshToken;
    try {
      if (refreshToken && authState.accessToken) {
        await apiRequest<void>('/api/v1/auth/logout', {
          method: 'POST',
          body: { refreshToken },
          skipRefresh: true,
        });
      }
    } catch {
      // Logout local deve sempre concluir mesmo se o token já tiver expirado
    } finally {
      clearSession();
    }
  },

  getVeiculoEstado(veiculoId: string): Promise<VeiculoEstadoResponse> {
    return apiRequest<VeiculoEstadoResponse>(`/api/v1/veiculos/${encodeURIComponent(veiculoId)}`);
  },

  listCondutoresPublicos(): Promise<CondutorPublicoItem[]> {
    return apiRequest<CondutorPublicoItem[]>('/api/v1/condutores');
  },

  registrarSaida(
    veiculoId: string,
    payload: RegistrarSaidaRequest,
    idempotencyKey: string
  ): Promise<SaidaRegistradaResponse> {
    return apiRequest<SaidaRegistradaResponse>(
      `/api/v1/veiculos/${encodeURIComponent(veiculoId)}/saidas`,
      {
        method: 'POST',
        body: payload,
        headers: { 'Idempotency-Key': idempotencyKey },
      }
    );
  },

  registrarChegada(
    veiculoId: string,
    payload: RegistrarChegadaRequest,
    idempotencyKey: string
  ): Promise<ChegadaRegistradaResponse> {
    return apiRequest<ChegadaRegistradaResponse>(
      `/api/v1/veiculos/${encodeURIComponent(veiculoId)}/chegadas`,
      {
        method: 'POST',
        body: payload,
        headers: { 'Idempotency-Key': idempotencyKey },
      }
    );
  },

  registrarAbastecimento(
    veiculoId: string,
    payload: RegistrarAbastecimentoRequest,
    idempotencyKey: string
  ): Promise<AbastecimentoRegistradoResponse> {
    return apiRequest<AbastecimentoRegistradoResponse>(
      `/api/v1/veiculos/${encodeURIComponent(veiculoId)}/abastecimentos`,
      {
        method: 'POST',
        body: payload,
        headers: { 'Idempotency-Key': idempotencyKey },
      }
    );
  },

  registrarPedagio(
    veiculoId: string,
    payload: RegistrarPedagioRequest,
    idempotencyKey: string
  ): Promise<EventoLedgerResumo> {
    return apiRequest<EventoLedgerResumo>(
      `/api/v1/veiculos/${encodeURIComponent(veiculoId)}/pedagios`,
      {
        method: 'POST',
        body: payload,
        headers: { 'Idempotency-Key': idempotencyKey },
      }
    );
  },

  listarAuditoriaEventos(params: {
    page?: number;
    size?: number;
    sort?: string;
    veiculoId?: string;
    inicio?: string;
    fim?: string;
    tipoEvento?: TipoEvento | '';
    apenasDivergenciasPendentes?: boolean;
  }): Promise<AuditoriaEventoPage> {
    return apiRequest<AuditoriaEventoPage>('/api/v1/gestao/auditoria/eventos', {
      query: {
        page: params.page ?? 0,
        size: params.size ?? 20,
        sort: params.sort ?? 'registradoEm,desc',
        veiculoId: params.veiculoId || undefined,
        inicio: params.inicio || undefined,
        fim: params.fim || undefined,
        tipoEvento: params.tipoEvento || undefined,
        apenasDivergenciasPendentes: params.apenasDivergenciasPendentes ? 'true' : undefined,
      },
    });
  },

  async exportarAuditoriaCsv(params: {
    veiculoId?: string;
    inicio?: string;
    fim?: string;
    tipoEvento?: TipoEvento | '';
    apenasDivergenciasPendentes?: boolean;
  }): Promise<{ blob: Blob; filename: string }> {
    const response = await apiFetchRaw('/api/v1/gestao/auditoria/eventos/export', {
      headers: { Accept: 'text/csv, application/problem+json' },
      query: {
        veiculoId: params.veiculoId || undefined,
        inicio: params.inicio || undefined,
        fim: params.fim || undefined,
        tipoEvento: params.tipoEvento || undefined,
        apenasDivergenciasPendentes: params.apenasDivergenciasPendentes ? 'true' : undefined,
      },
    });

    const disposition = response.headers.get('content-disposition') ?? '';
    const match = /filename="?([^";\n]+)"?/i.exec(disposition);
    const now = new Date();
    const fallbackName = `auditoria-frota-${now.getUTCFullYear()}-${String(now.getUTCMonth() + 1).padStart(2, '0')}.csv`;
    const filename = match?.[1] ?? fallbackName;
    const blob = await response.blob();
    return { blob, filename };
  },

  emitirRetificacao(
    eventoId: string,
    payload: RegistrarRetificacaoRequest,
    idempotencyKey: string
  ): Promise<EventoLedgerResumo> {
    return apiRequest<EventoLedgerResumo>(
      `/api/v1/gestao/eventos/${encodeURIComponent(eventoId)}/retificacoes`,
      {
        method: 'POST',
        body: payload,
        headers: { 'Idempotency-Key': idempotencyKey },
      }
    );
  },

  listarVeiculosGestao(page = 0, size = 50): Promise<VeiculoGestaoPage> {
    return apiRequest<VeiculoGestaoPage>('/api/v1/gestao/veiculos', {
      query: { page, size, sort: 'placa,asc' },
    });
  },

  criarVeiculo(payload: CriarVeiculoRequest): Promise<VeiculoGestaoResponse> {
    return apiRequest<VeiculoGestaoResponse>('/api/v1/gestao/veiculos', {
      method: 'POST',
      body: payload,
    });
  },

  atualizarVeiculo(
    veiculoId: string,
    payload: AtualizarVeiculoRequest
  ): Promise<VeiculoGestaoResponse> {
    return apiRequest<VeiculoGestaoResponse>(
      `/api/v1/gestao/veiculos/${encodeURIComponent(veiculoId)}`,
      {
        method: 'PATCH',
        body: payload,
      }
    );
  },

  listarCondutoresGestao(page = 0, size = 50): Promise<CondutorPage> {
    return apiRequest<CondutorPage>('/api/v1/gestao/condutores', {
      query: { page, size },
    });
  },

  criarCondutor(payload: CriarCondutorRequest): Promise<CondutorResponse> {
    return apiRequest<CondutorResponse>('/api/v1/gestao/condutores', {
      method: 'POST',
      body: payload,
    });
  },

  atualizarCondutor(
    condutorId: string,
    payload: AtualizarCondutorRequest
  ): Promise<CondutorResponse> {
    return apiRequest<CondutorResponse>(
      `/api/v1/gestao/condutores/${encodeURIComponent(condutorId)}`,
      {
        method: 'PATCH',
        body: payload,
      }
    );
  },
};
