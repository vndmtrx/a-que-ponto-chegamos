export type Papel = 'ROLE_SERVIDOR' | 'ROLE_GESTAO_FROTA';

export type DomainErrorCode =
  | 'CREDENCIAIS_INVALIDAS'
  | 'TOKEN_EXPIRADO'
  | 'REFRESH_TOKEN_REUSE_DETECTED'
  | 'LDAP_INDISPONIVEL'
  | 'VEICULO_NAO_ENCONTRADO'
  | 'VEICULO_INATIVO'
  | 'CNH_EXPIRADA'
  | 'CONDUTOR_INATIVO'
  | 'CHEGADA_SEM_VIAGEM_ABERTA'
  | 'IDEMPOTENCY_CONFLICT'
  | 'RETIFICACAO_NAO_AUTORIZADA'
  | 'VALIDACAO_ENTRADA';

export interface ProblemViolation {
  field: string;
  message: string;
}

export interface ProblemDetail {
  type: string;
  title: string;
  status: number;
  detail: string;
  instance?: string;
  errorCode: DomainErrorCode | string;
  violations?: ProblemViolation[];
}

export interface LoginRequest {
  usuario: string;
  senha: string;
}

export interface RefreshTokenRequest {
  refreshToken: string;
}

export interface AuthTokenResponse {
  accessToken: string;
  tokenType: 'Bearer' | string;
  expiresInSeconds: number;
  refreshToken: string;
  papeis: Papel[];
}

export interface JwtClaims {
  sub: string;
  autorId?: string;
  condutorId?: string;
  nome?: string;
  email?: string;
  papeis?: Papel[];
  exp?: number;
}

export type GpsStatus = 'CAPTURADA' | 'INDISPONIVEL' | 'NEGADA';

export interface TelemetriaGps {
  status: GpsStatus;
  latitude?: number | null;
  longitude?: number | null;
  accuracyMeters?: number | null;
}

export interface HateoasLink {
  href: string;
  method: 'GET' | 'POST' | 'PATCH';
}

export type StatusVeiculo = 'ATIVO' | 'INATIVO';

export interface VeiculoEstadoResponse {
  veiculoId: string;
  placa: string;
  modelo: string;
  setor: string;
  status: StatusVeiculo;
  viagemAberta: boolean;
  ultimoHodometroEfetivo: number;
  _links: Record<string, HateoasLink>;
}

export interface CondutorPublicoItem {
  condutorId: string;
  nome: string;
  matriculaCorporativa: string;
  habilitado: boolean;
}

export interface RegistrarSaidaRequest {
  condutorHabilitadoId: string;
  referenciaReserva?: string | null;
  origem: string;
  destinoPrevisto: string;
  hodometro: number;
  telemetriaGps: TelemetriaGps;
}

export interface SaidaRegistradaResponse {
  eventoId: string;
  veiculoId: string;
  registradoEm: string;
  autoFechamentoAplicado: boolean;
  divergenciaHodometroDetectada: boolean;
}

export interface RegistrarChegadaRequest {
  hodometro: number;
  observacao?: string | null;
  telemetriaGps: TelemetriaGps;
}

export interface ChegadaRegistradaResponse {
  eventoId: string;
  veiculoId: string;
  registradoEm: string;
  divergenciaHodometroDetectada: boolean;
  alertaCnhVencidaEmTransito: boolean;
}

export interface RegistrarAbastecimentoRequest {
  hodometro: number;
  litros: number;
  precoPorLitro: number;
  valorTotal: number;
  posto?: string | null;
  telemetriaGps: TelemetriaGps;
}

export interface AbastecimentoRegistradoResponse {
  eventoId: string;
  veiculoId: string;
  registradoEm: string;
  divergenciaAritmeticaDetectada: boolean;
}

export interface RegistrarPedagioRequest {
  valorPago: number;
  praca: string;
  telemetriaGps: TelemetriaGps;
}

export type TipoEvento =
  | 'SAIDA'
  | 'CHEGADA'
  | 'ABASTECIMENTO'
  | 'PEDAGIO'
  | 'RETIFICACAO';

export interface EventoLedgerResumo {
  eventoId: string;
  veiculoId: string;
  tipoEvento: TipoEvento;
  registradoEm: string;
  hodometro?: number | null;
  divergenciaPendente?: boolean;
  placa?: string | null;
  detalheAuditoria?: string | null;
  eventoReferenciadoId?: string | null;
  motivoRetificacao?: string | null;
  origemChegada?: string | null;
  litros?: number | null;
  precoPorLitro?: number | null;
  valorTotal?: number | null;
}

export interface RegistrarRetificacaoRequest {
  motivo: string;
  novoHodometro: number;
}

export interface CriarVeiculoRequest {
  placa: string;
  modelo: string;
  setor: string;
}

export interface AtualizarVeiculoRequest {
  placa?: string;
  setor?: string;
  status?: StatusVeiculo;
}

export interface VeiculoGestaoResponse {
  veiculoId: string;
  placa: string;
  modelo: string;
  setor: string;
  status: StatusVeiculo;
  qrCodeUrl: string;
}

export interface CriarCondutorRequest {
  nome: string;
  matriculaCorporativa: string;
  validadeCnh: string;
}

export interface AtualizarCondutorRequest {
  validadeCnh?: string;
  habilitado?: boolean;
}

export interface CondutorResponse {
  condutorId: string;
  nome: string;
  matriculaCorporativa: string;
  validadeCnh: string;
  habilitado: boolean;
}

export interface PageMeta {
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface VeiculoGestaoPage {
  content: VeiculoGestaoResponse[];
  meta: PageMeta;
}

export interface CondutorPage {
  content: CondutorResponse[];
  meta: PageMeta;
}

export interface AuditoriaEventoPage {
  content: EventoLedgerResumo[];
  meta: PageMeta;
}
