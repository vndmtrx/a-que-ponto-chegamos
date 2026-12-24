# Portões de Verificação Obrigatórios

Nenhuma entrega de código ou infraestrutura deve ser dada como concluída sem executar e obter código de saída `0` nos portões abaixo.

## 1. Gate Completo do Harness

Executar a partir da raiz do repositório:

```bash
./scripts/verify-harness.sh
```

Esse script executa sequencialmente:

1. **Testes Backend (`./mvnw test`):** testes unitários de domínio (JUnit 6), testes de integração com Testcontainers (PostgreSQL, Redis, RabbitMQ, Mailpit) e suíte Cucumber BDD sobre `docs/bdd/*.feature`.
2. **Mutação Pitest (`./mvnw pitest:mutationCoverage`):** cobertura de mutação `>= 80%` sobre `io.github.vndmtrx.frota.domain.*`.
3. **Build Frontend (`npm run build`):** checagem de tipos e *bundle* Vite/Vue 3 em `frontend/`.
4. **Playwright E2E & Regressão Visual (`npx playwright test`):** Camadas 1 e 2 de EDD (`visual.spec.ts` + testes da SPA em `docs/edd/playwright/`).
5. **LLM-as-a-Judge Dry-Run (`python3 docs/edd/judge/evaluate_messages.py --dry-run`):** validação de schema, rubrica e dataset da Camada 3 de EDD.

## 2. Validação de Containers

Sempre que `docker-compose.yml`, `Dockerfile` ou `nginx.conf` forem alterados:

```bash
docker compose config --quiet
docker compose --profile full config --quiet
```

## 3. Requisitos Contratuais de API e UX

- **Idempotência obrigatória:** comandos de escrita em `/api/v1/veiculos/{veiculoId}/{saidas,chegadas,abastecimentos,pedagios}` e `/api/v1/gestao/eventos/{eventoId}/retificacoes` exigem o header `Idempotency-Key` (`1..128` chars), realizando *replay* do snapshot JSON `201` quando a assinatura do DTO coincide e retornando `409 IDEMPOTENCY_CONFLICT` quando diverge.
- **Erros RFC 9457:** todas as falhas `4xx`/`5xx` devem retornar `Content-Type: application/problem+json` com `errorCode` aderente ao enum `DomainErrorCode` de `docs/cdd/openapi.yaml` e mensagens que cumpram a rubrica de `docs/edd/evals.md` (clareza, tom não-punitivo, zero vazamento de dados de terceiros e orientação ao Setor de Gestão da Frota).
