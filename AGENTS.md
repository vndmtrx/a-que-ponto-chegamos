# AGENTS.md — Guia de Arquitetura e Operação (`a-que-ponto-chegamos`)

Este repositório implementa o projeto parceiro da série **Ciclo de Vida de Software na Era da IA**: um *ledger* de frota compartilhada via QR Code, construído com foco em imutabilidade, auditabilidade e operação *mobile-first*.

## 1. Visão Geral da Arquitetura

- **Backend (`backend/`):** Java 25 (Temurin), Spring Boot 4.2.1, Spring Security *stateless* (adaptador LDAP *stub* + JWT HS256 de 15 min + *Refresh Token* opaco de 12h no Redis com rotação e detecção de reuso), Spring HATEOAS (`_links` com `href` e `method`), Flyway + PostgreSQL 16 (*ledger* `append-only`), RabbitMQ + `JavaMailSender` (notificações educativas via Mailpit), JUnit 6 + Testcontainers + Pitest (`>= 80%`) + Cucumber BDD.
- **Frontend (`frontend/`):** Vue 3 + TypeScript + Vite, herdando diretamente os *tokens* de `docs/edd/tokens.css`, fluxo *mobile-first* (`390x844`) orientado por QR Code (`/v/:veiculoId` e `/veiculos/:veiculoId`) e painel administrativo *desktop* (`1280x800`) em `/gestao`.
- **Infraestrutura Local (`docker-compose.yml`):**
  - Serviços padrão: `postgres` (`postgres:16-alpine`), `redis` (`redis:7-alpine`), `rabbitmq` (`rabbitmq:3.13-management-alpine`) e `mailpit` (`axllent/mailpit:v1.34.0` em `127.0.0.1:1025` e `127.0.0.1:8025`).
  - Profile opcional `--profile full`: sobe também `backend` (`8080`) e `frontend` (`5173`, via Nginx com proxy `/api/` -> `backend:8080`).

## 2. Mapa de Especificações e Contratos (Fontes de Verdade)

| Diretório / Arquivo | Conteúdo |
| :--- | :--- |
| `docs/ddd/` | Linguagem Ubíqua (`ubiquitous-language.md`), Contextos Delimitados (`bounded-contexts.md`) e Agregados/Invariantes (`aggregates-and-invariants.md`). |
| `docs/sdd/` | Constituição (`constitution.md`), Especificação funcional/não-funcional (`spec.md`), Plano e ADRs (`plan.md`) e Tarefas (`tasks.md`). |
| `docs/bdd/*.feature` | 4 arquivos Gherkin em português (`# language: pt`, 16 blocos Gherkin / 18 casos executáveis) executados pelo Cucumber. |
| `docs/cdd/openapi.yaml` | Contrato OpenAPI 3.1.0 da API REST v1 + `docs/cdd/README.md` (governança *non-breaking*). |
| `docs/edd/` | Media Kit (`media-kit.md`), `tokens.css`, `showcase/index.html`, suíte Playwright (`docs/edd/playwright/`) e `LLM-as-a-Judge` (`docs/edd/judge/`). |

## 3. Invariantes Inegociáveis da Constituição (`docs/sdd/constitution.md`)

1. **Ledger estritamente `append-only` (Art. 1):** `ledger_eventos` nunca sofre `UPDATE` ou `DELETE` (protegido por *trigger* no PostgreSQL). Correções geram `EventoRetificado`.
2. **Separação Autor vs. Condutor (Art. 2):** Um passageiro autenticado (`autor_lancamento_id`) pode registrar eventos em nome do `condutor_habilitado_id`.
3. **Operação não-bloqueante e educativa (Art. 3):** Viagem aberta do condutor anterior é fechada automaticamente (`AUTOMATICA_POR_NOVA_SAIDA`) na nova saída; divergência de hodômetro ou discrepância aritmética no abastecimento emitem alertas sem travar o pátio e **nunca** expõem dados de terceiros na tela do condutor atual.
4. **Governança exclusiva de retificação e confirmação em 2 telas (Art. 4):** Apenas `ROLE_GESTAO_FROTA` pode emitir `EventoRetificado` (com justificativa obrigatória). Todo lançamento móvel passa por preenchimento + modal de confirmação explícita.
5. **Telemetria passiva e relógio no servidor (Art. 5):** GPS (`CAPTURADA` / `INDISPONIVEL` / `NEGADA`) nunca bloqueia lançamentos; *timestamps* oficiais usam `Clock` UTC do servidor.
6. **Arquitetura *stateless* e idempotente (Art. 6):** Sem sessão em memória da JVM; todo comando de escrita no *ledger* e retificação exige header `Idempotency-Key` (`1..128` chars) validado em Redis + `idempotency_registros` (`409 IDEMPOTENCY_CONFLICT` se o *payload* divergir).
7. **Isolamento de adaptadores (Art. 7):** LDAP, SMTP e mensageria ficam atrás de portas/adaptadores; `io.github.vndmtrx.frota.domain.*` não depende de frameworks.
8. **Especificação antes de código (Art. 8):** Mudanças não devem contradizer `docs/ddd/`, `docs/sdd/`, `docs/bdd/` ou `docs/cdd/`.

## 4. Comandos Principais

```bash
# Subir apenas infraestrutura de apoio (PostgreSQL, Redis, RabbitMQ, Mailpit)
docker compose up -d

# Subir stack completa em containers (infra + backend + frontend em :5173)
docker compose --profile full up --build -d

# Validar sintaxe do Docker Compose
docker compose config --quiet && docker compose --profile full config --quiet

# Executar todos os portões de verificação (Backend + Pitest + Frontend + Playwright + Judge)
./scripts/verify-harness.sh

# Comandos individuais
(cd backend && ./mvnw test)
(cd backend && ./mvnw pitest:mutationCoverage)
(cd frontend && npm run build)
(cd docs/edd/playwright && npx playwright test)
python3 docs/edd/judge/evaluate_messages.py --dry-run
```

## 5. Regras Operacionais para Agentes

Consulte e respeite obrigatoriamente:
- `.agent/rules/write-locks.md` — arquivos protegidos contra alteração sem revisão humana explícita.
- `.agent/rules/verification-gates.md` — portões obrigatórios antes de encerrar qualquer tarefa.
