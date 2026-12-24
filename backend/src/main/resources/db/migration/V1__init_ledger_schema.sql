CREATE TABLE veiculos (
    id UUID PRIMARY KEY,
    placa VARCHAR(8) NOT NULL UNIQUE,
    modelo VARCHAR(80) NOT NULL,
    setor VARCHAR(80) NOT NULL,
    setor_id UUID NOT NULL,
    status VARCHAR(16) NOT NULL CHECK (status IN ('ATIVO', 'INATIVO')),
    hodometro_inicial INT NOT NULL DEFAULT 0 CHECK (hodometro_inicial >= 0),
    criado_em TIMESTAMPTZ NOT NULL DEFAULT now(),
    atualizado_em TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE condutores (
    id UUID PRIMARY KEY,
    nome VARCHAR(120) NOT NULL,
    matricula_corporativa VARCHAR(64) NOT NULL UNIQUE,
    email VARCHAR(160) NOT NULL,
    validade_cnh DATE NOT NULL,
    habilitado BOOLEAN NOT NULL DEFAULT TRUE,
    criado_em TIMESTAMPTZ NOT NULL DEFAULT now(),
    atualizado_em TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE ledger_eventos (
    seq BIGINT GENERATED ALWAYS AS IDENTITY NOT NULL,
    id UUID PRIMARY KEY,
    veiculo_id UUID NOT NULL REFERENCES veiculos(id),
    tipo_evento VARCHAR(32) NOT NULL CHECK (tipo_evento IN ('SAIDA', 'CHEGADA', 'ABASTECIMENTO', 'PEDAGIO', 'DIVERGENCIA_HODOMETRO', 'RETIFICACAO')),
    autor_lancamento_id UUID NOT NULL,
    condutor_habilitado_id UUID REFERENCES condutores(id),
    hodometro INT CHECK (hodometro >= 0),
    origem_chegada VARCHAR(32),
    referencia_reserva VARCHAR(64),
    origem_trajeto VARCHAR(120),
    destino_previsto VARCHAR(120),
    observacao VARCHAR(255),
    mililitros BIGINT CHECK (mililitros > 0),
    preco_por_litro_centavos BIGINT CHECK (preco_por_litro_centavos > 0),
    valor_centavos BIGINT CHECK (valor_centavos >= 0),
    posto_ou_praca VARCHAR(120),
    evento_referenciado_id UUID REFERENCES ledger_eventos(id),
    evento_secundario_id UUID REFERENCES ledger_eventos(id),
    motivo_retificacao VARCHAR(300),
    gps_status VARCHAR(16) CHECK (gps_status IN ('CAPTURADA', 'INDISPONIVEL', 'NEGADA')),
    gps_latitude DOUBLE PRECISION,
    gps_longitude DOUBLE PRECISION,
    gps_accuracy_metros DOUBLE PRECISION,
    payload JSONB NOT NULL,
    idempotency_key VARCHAR(128) UNIQUE,
    registrado_em TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_ledger_veiculo_seq ON ledger_eventos (veiculo_id, seq);
CREATE INDEX idx_ledger_registrado_em ON ledger_eventos (registrado_em DESC);
CREATE INDEX idx_ledger_evento_ref ON ledger_eventos (evento_referenciado_id);

CREATE OR REPLACE FUNCTION impedir_mutacao_ledger_eventos()
RETURNS TRIGGER AS $$
BEGIN
    RAISE EXCEPTION 'ledger_eventos é estritamente append-only; operações % não são permitidas', TG_OP;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_impedir_mutacao_ledger_eventos
    BEFORE UPDATE OR DELETE ON ledger_eventos
    FOR EACH ROW
    EXECUTE FUNCTION impedir_mutacao_ledger_eventos();

CREATE TABLE idempotency_registros (
    idempotency_key VARCHAR(128) PRIMARY KEY,
    operacao VARCHAR(32) NOT NULL,
    veiculo_id UUID NOT NULL,
    assinatura_payload TEXT NOT NULL,
    http_status INT NOT NULL,
    response_body JSONB NOT NULL,
    criado_em TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE alertas_auditoria (
    id UUID PRIMARY KEY,
    veiculo_id UUID NOT NULL REFERENCES veiculos(id),
    evento_origem_id UUID NOT NULL REFERENCES ledger_eventos(id),
    evento_alvo_id UUID REFERENCES ledger_eventos(id),
    destinatario_email VARCHAR(160) NOT NULL,
    tipo_alerta VARCHAR(64) NOT NULL CHECK (tipo_alerta IN ('FECHAMENTO_AUTOMATICO_VIAGEM', 'DIVERGENCIA_HODOMETRO', 'DISCREPANCIA_ARITMETICA_ABASTECIMENTO', 'CNH_VENCIDA_EM_TRANSITO')),
    detalhe TEXT NOT NULL,
    resolvido BOOLEAN NOT NULL DEFAULT FALSE,
    resolvido_por_evento_id UUID REFERENCES ledger_eventos(id),
    resolvido_em TIMESTAMPTZ,
    notificado_em TIMESTAMPTZ,
    criado_em TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_alertas_nao_resolvidos ON alertas_auditoria (evento_origem_id, evento_alvo_id) WHERE resolvido = FALSE;
