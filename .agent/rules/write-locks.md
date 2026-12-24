# Regras de Write-Lock (Arquivos Protegidos)

Agentes de IA e automações **não devem modificar** os artefatos abaixo sem revisão e aprovação humana explícita. Eles atuam como contratos travados e oráculos de verificação do projeto.

## Contratos e Especificações Travadas

- `docs/cdd/openapi.yaml` — contrato REST OpenAPI 3.1.0 (fonte única de verdade da API v1).
- `docs/bdd/*.feature` — cenários Gherkin oficiais (`abastecimento-e-pedagio.feature`, `ciclo-viagem-e-auto-fechamento.feature`, `divergencia-hodometro-e-retificacao.feature`, `resiliencia-telemetria-e-acesso.feature`).
- `docs/sdd/constitution.md` — princípios constitucionais do projeto.

## Contratos Visuais e Evals (EDD)

- `docs/edd/tokens.css` — design tokens oficiais compartilhados entre o showcase e o frontend Vue 3.
- `docs/edd/showcase/index.html` — showcase estático dos 5 estados canônicos do Media Kit.
- `docs/edd/playwright/tests/visual.spec.ts` — testes determinísticos e de regressão visual do showcase.
- `docs/edd/playwright/tests/visual.spec.ts-snapshots/**` — baselines de screenshot versionados.
- `docs/edd/judge/dataset.json` e `docs/edd/judge/evaluate_messages.py` — dataset e juiz semântico (Camada 3).

## Núcleo de Domínio e Suíte TDD Protegida

- `backend/src/test/java/io/github/vndmtrx/frota/domain/HodometroTest.java`
- `backend/src/test/java/io/github/vndmtrx/frota/domain/ValorMonetarioAuditoriaTest.java`
- `backend/src/test/java/io/github/vndmtrx/frota/domain/CondutorHabilitadoTest.java`
- `backend/src/test/java/io/github/vndmtrx/frota/domain/LivroDeBordoTest.java`
- `backend/src/test/java/io/github/vndmtrx/frota/domain/LeituraGpsEReferenciaReservaTest.java`
- `backend/src/test/java/io/github/vndmtrx/frota/FrotaLedgerApplicationTests.java`

### Regra para `backend/src/main/java/io/github/vndmtrx/frota/domain/*`

- Preservar integralmente todas as classes, assinaturas públicas, invariantes e mensagens de erro existentes de `cap-06-tdd`.
- Qualquer extensão estritamente necessária (como `LivroDeBordo.reconstituir(...)` para reidratação do banco) deve manter 100% de compatibilidade retroativa e ser coberta por novos testes unitários dedicados mantendo Pitest `>= 80%`.
