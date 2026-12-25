# Lista de Tarefas Atômicas (`tasks.md`) — `a-que-ponto-chegamos`

> **Regra de execução:** cada tarefa abaixo é pequena, verificável e rastreável aos requisitos de `docs/sdd/spec.md` e às decisões de `docs/sdd/plan.md`. Nenhuma tarefa deve ser marcada como concluída sem evidência de teste passando.

---

## Fase 0 — Infraestrutura Local e Fundação do Projeto
- [ ] **T-001** Criar `docker-compose.yml` com PostgreSQL 16, Redis 7, RabbitMQ e Mailpit (`axllent/mailpit:v1.34.0` nas portas `127.0.0.1:8025` e `127.0.0.1:1025`). *(Critério: `docker compose up -d` sobe os 4 serviços saudáveis).*
- [ ] **T-002** Inicializar projeto `backend/` (Java 25 + Spring Boot 4.2.1 + Spring Security + Spring HATEOAS + Flyway + PostgreSQL + Redis + AMQP) e `frontend/` (Vue 3 + TypeScript + Vite). *(Critério: build verde em ambos sem código de negócio).*
- [ ] **T-003** Criar migração Flyway `V1__init_ledger_schema.sql` com tabelas `veiculos`, `condutores_habilitados` e `ledger_eventos` (`append-only` com índice único de `idempotency_key`). *(Critério: migração aplica e valida em banco limpo).*

## Fase 1 — Segurança Stateless (LDAP + JWT + Redis)
- [ ] **T-004** Implementar porta de autenticação LDAP + adaptador *stub* para perfil `dev`/`test` no Spring Security. *(Rastreia: RF-01, ADR-01).*
- [ ] **T-005** Implementar emissão de JWT (15 min) + armazenamento/renovação/revogação de Refresh Token (12h) no Redis. *(Rastreia: RF-01, RNF-05, ADR-01).*
- [ ] **T-006** Configurar autorização por papel (`ROLE_SERVIDOR` vs. `ROLE_GESTAO_FROTA`) com testes de acesso negado (`403 Forbidden`). *(Rastreia: Seção 3 de `spec.md`).*

## Fase 2 — Núcleo de Domínio (`LivroDeBordo` e Invariantes)
- [ ] **T-007** Implementar agregado `LivroDeBordo` e objetos de valor (`Hodometro`, `TelemetriaGps`, `ReferenciaReserva`) sem dependências de framework. *(Rastreia: `docs/ddd/aggregates-and-invariants.md`).*
- [ ] **T-008** Implementar regra de `RegistrarSaida` com auto-fechamento educativo (`AUTOMATICA_POR_NOVA_SAIDA`) quando houver viagem anterior aberta. *(Rastreia: RF-03).*
- [ ] **T-009** Implementar `RegistrarChegada`, `RegistrarAbastecimento` e `RegistrarPedagio` com detecção não-bloqueante de `DivergenciaHodometroDetectada`. *(Rastreia: RF-04, RF-05, RF-06, RF-07).*
- [ ] **T-010** Implementar `RetificarEvento` restrito a `ROLE_GESTAO_FROTA` com justificativa obrigatória e preservação integral do evento original. *(Rastreia: RF-08, Artigo 1 e 4 da Constituição).*

## Fase 3 — API REST, Idempotência e Mensageria Assíncrona
- [ ] **T-011** Implementar filtro/serviço de `Idempotency-Key` com Redis + fallback de constraint única no PostgreSQL. *(Rastreia: RNF-01, ADR-03).*
- [ ] **T-012** Expor endpoints REST de lançamento e consulta operacional do veículo com links Spring HATEOAS. *(Rastreia: RF-01 a RF-08, ADR-05).*
- [ ] **T-013** Implementar produtor RabbitMQ e consumidor de e-mail para notificações educativas, validando entrega real na API/UI do Mailpit em teste de integração. *(Rastreia: RF-09, ADR-04).*
- [ ] **T-014** Expor endpoints administrativos do `Setor de Gestão da Frota` (CRUD de veículos + geração de QR Code, CRUD de condutores, consulta de auditoria e retificação). *(Rastreia: RF-10).*

## Fase 4 — Frontend Mobile-First e Painel de Gestão (Vue 3)
- [ ] **T-015** Implementar tela de login LDAP e tratamento automático de renovação de token (Refresh Token) com preservação de rota do QR Code (`/v/:codigo`). *(Rastreia: RF-01).*
- [ ] **T-016** Implementar fluxo móvel em 2 telas (Preenchimento -> Confirmação explícita) com captura passiva de GPS (`CAPTURADA`/`INDISPONIVEL`/`NEGADA`), `Idempotency-Key` e preservação de estado em erro de rede. *(Rastreia: RF-02, RNF-01, RNF-02, RNF-04).*
- [ ] **T-017** Implementar painel web do `Setor de Gestão da Frota` (cadastro/inativação de veículos com impressão de QR Code, condutores habilitados, linha do tempo do ledger e modal de retificação). *(Rastreia: RF-08, RF-10).*
