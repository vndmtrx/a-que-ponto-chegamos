# Plano Técnico e Arquitetura (`plan.md`) — `a-que-ponto-chegamos`

> **Estágio:** SDD (Especificação e Planejamento Técnico). Este documento traduz `docs/ddd/` e `docs/sdd/spec.md` em decisões técnicas concretas, sem ainda implementar o código de produção.

---

## 1. Visão Geral da Arquitetura

O sistema segue uma arquitetura **stateless** desacoplada em dois artefatos principais — uma API REST em **Java / Spring Boot** e uma SPA estática *mobile-first* em **Vue 3 + TypeScript** — apoiados por **PostgreSQL** (persistência do ledger e cadastros), **Redis** (estado distribuído de autenticação e idempotência) e **RabbitMQ** (despacho assíncrono de notificações educativas por e-mail).

```text
[Celular via QR Code / Navegador Gestão]
            |
            v
  [SPA Estática: Vue 3 + TS + Vite]
            |  HTTPS + JWT + Idempotency-Key
            v
  [API REST Stateless: Java + Spring Boot + Spring Security]
     |            |               |                 |
     v            v               v                 v
 [PostgreSQL]  [Redis]       [LDAP / Stub]     [RabbitMQ]
 (Ledger +     (Refresh +    (Auth Corp.)          |
  Cadastros)    Idempotency)                       v
                                            [Worker de E-mail]
                                                   |
                                                   v
                                          [SMTP / Mailpit local]
```

## 2. Stack Tecnológica Travada

| Camada | Tecnologia | Justificativa |
| :--- | :--- | :--- |
| **Backend** | Java 25 (LTS) + Spring Boot 4.2.1 (REST + Spring HATEOAS onde agregar navegabilidade) | Ecossistema maduro, tipagem forte e recursos modernos de linguagem (`record`, `sealed interface`, `Optional`, pattern matching exaustivo, zero `null` circulando no domínio e `CodigoErroDominio` tipado) para mitigar `NullPointerException` e tornar estados inválidos irrepresentáveis. |
| **Segurança** | Spring Security (LDAP bind + JWT 15 min + Refresh Token 12h no Redis) | Separa autenticação corporativa da sessão móvel de turno sem guardar estado na JVM. |
| **Banco Relacional** | PostgreSQL 16 + migrações versionadas (Flyway) | Transações ACID para garantir atomicidade entre auto-fechamento e nova saída, além de integridade referencial no ledger *append-only*. |
| **Cache / Estado Distribuído** | Redis 7 | Armazena Refresh Tokens (com revogação imediata), chaves de idempotência (`Idempotency-Key`) e cache leve de veículos/condutores ativos. |
| **Mensageria** | RabbitMQ | Desacopla o envio de notificações educativas do caminho crítico da requisição HTTP móvel. |
| **SMTP Local / Demo** | Mailpit (`axllent/mailpit:v1.34.0`) via Docker Compose | Captura e exibe e-mails de notificação em desenvolvimento e testes automatizados sem depender de SMTP externo. |
| **Frontend** | Vue 3 + TypeScript + Vite | Leve no celular, templates limpos próximos a HTML, fácil de manter e compatível com geração de cliente tipado a partir do contrato OpenAPI. |
| **Contratos** | OpenAPI 3.1 (especificado na etapa de CDD) | Fonte única de verdade entre a API Spring Boot e o cliente TypeScript do Vue 3. |

## 3. Decisões Arquiteturais (ADRs)

### ADR-01 — Autenticação LDAP Stateless com JWT + Refresh Token no Redis
- **Decisão:** O login valida credenciais contra o diretório LDAP (via adaptador de `Spring Security`, com perfil *stub* em dev/CI), emite um **Access Token JWT** de curta duração (15 minutos) e grava um **Refresh Token** opaco no **Redis** com TTL de 12 horas.
- **Motivo:** Permite escalar múltiplas instâncias magras da API sem *sticky sessions*, mantém o servidor logado durante o turno de viagem e permite revogação imediata pela gestão caso necessário.

### ADR-02 — Ledger `append-only` em PostgreSQL com Restrição de Imutabilidade
- **Decisão:** A tabela `ledger_eventos` armazena todos os eventos do `LivroDeBordo` com `id`, `veiculo_id`, `tipo_evento`, `payload` (JSONB validado pela aplicação), `hodometro`, `autor_lancamento_id`, `condutor_habilitado_id`, `telemetria_gps`, `idempotency_key` (índice único por veículo/autor) e `registrado_em` (`TIMESTAMPTZ` gerado no servidor).
- **Motivo:** Simplicidade operacional (um único banco ACID) combinada com auditoria completa. Nenhuma operação da aplicação executa `UPDATE` ou `DELETE` em `ledger_eventos`.

### ADR-03 — Idempotência em Duas Camadas (Redis + Unique Constraint no PostgreSQL)
- **Decisão:** O header `Idempotency-Key` (UUID gerado pelo frontend ao abrir a tela de confirmação) é verificado rapidamente no Redis (TTL 24h) para resposta imediata em retentativas de rede, e garantido em última instância por restrição `UNIQUE` no PostgreSQL.
- **Motivo:** Protege contra cliques duplos e quedas de 4G sem depender exclusivamente da volatilidade do cache.

### ADR-04 — Notificações Educativas via RabbitMQ + Mailpit Local
- **Decisão:** Eventos que exigem aviso educativo (`ChegadaRegistrada` com origem `AUTOMATICA_POR_NOVA_SAIDA` e `DivergenciaHodometroDetectada`) publicam mensagens em uma *exchange* dedicada no RabbitMQ. Um consumidor dedicado formata e envia o e-mail via SMTP.
- **Ambiente local:** `docker-compose.yml` sobe PostgreSQL, Redis, RabbitMQ e **Mailpit** (`axllent/mailpit:v1.34.0`, UI/API em `127.0.0.1:8025` e SMTP em `127.0.0.1:1025`).

### ADR-05 — Spring HATEOAS com Moderação
- **Decisão:** As respostas de consulta do veículo (`/api/v1/veiculos/{codigo}/estado-operacional`) retornam links HATEOAS indicando as ações válidas naquele momento (ex.: `registrar-saida`, `registrar-chegada`, `registrar-abastecimento`, `registrar-pedagio`), reduzindo lógica duplicada de máquina de estados no frontend Vue 3.

## 4. Estrutura Alvo de Pacotes (Preparação para Implementação)

```text
backend/
  src/main/java/io/github/vndmtrx/frota/
    domain/          # LivroDeBordo, EventoLedger, TelemetriaGps, invariantes puras
    application/     # Casos de uso (RegistrarSaida, RegistrarChegada, RetificarEvento...)
    infrastructure/
      persistence/   # PostgreSQL / JPA / Flyway
      security/      # Spring Security, LDAP adapter, JWT + Redis Refresh Token
      messaging/     # RabbitMQ publisher & email consumer
      idempotency/   # Redis + fallback relacional
    web/             # Controllers REST + HATEOAS assemblers + Problem Details (RFC 9457)
frontend/
  src/
    api/             # Cliente HTTP tipado (gerado/validado contra OpenAPI)
    views/
      mobile/        # Fluxo QR Code -> Preenchimento -> Confirmação
      gestao/        # Painel Setor de Gestão da Frota (Veículos, QR Code, Condutores, Auditoria)
```

## 5. Riscos Técnicos e Mitigações

| Risco | Mitigação planejada |
| :--- | :--- |
| Latência ou queda do LDAP corporativo | *Timeout* curto na conexão LDAP; Refresh Token no Redis sustenta sessões já abertas durante o turno. |
| Falha no RabbitMQ após commit no Postgres | Publicação protegida por registro de pendência/reprocessamento (ou *Transactional Outbox* simplificado) para não perder alertas educativos. |
| Navegador móvel bloqueando Geolocation API em HTTP | Em produção, HTTPS obrigatório; em dev local, `localhost` é contexto seguro nos navegadores modernos. |
