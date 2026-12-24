# a-que-ponto-chegamos

Ledger de frota compartilhada via QR Code, construído passo a passo como projeto parceiro da série **Ciclo de Vida de Software na Era da IA** no blog [vndmtrx.github.io](https://vndmtrx.github.io).

## O problema que este projeto resolve

Em muitas frotas compartilhadas, o controle de movimentação de veículos ainda depende de uma prancheta de papel no porta-luvas. Quem pega o carro anota data, hora, destino e quilometragem de saída; na volta, anota a quilometragem de chegada e eventuais abastecimentos. Quando a folha molha, some ou acumula rasuras, alguém passa a limpo dias depois de memória.

O `a-que-ponto-chegamos` substitui essa prancheta por um aplicativo web *mobile-first* acessado via QR Code fixado no painel do veículo:

- **Autenticação:** o condutor se autentica com sua credencial corporativa (LDAP, encapsulado atrás de uma camada anticorrupção).
- **Lançamentos em ledger imutável:** saídas, chegadas, abastecimentos e retificações são registrados como eventos *append-only*. Nada é sobrescrito ou apagado.
- **Telemetria de auditoria:** o navegador captura a posição aproximada via GPS do celular (quando disponível) no momento do registro, junto com a margem de erro (`accuracy`), para evitar lançamentos retroativos forjados longe do veículo.
- **Confronto de abastecimento:** litros, hodômetro e valor pago são registrados estritamente para conferência posterior contra a fatura do cartão de abastecimento, sem pretensão de substituir um sistema contábil.

## O que está fora de escopo

- Rastreamento contínuo em tempo real ou integração com OBD-II.
- Roteirização curva a curva.
- Gestão contábil completa, emissão de nota fiscal, controle de multas ou manutenção preventiva.

## Estrutura e estágio atual do repositório

> **Estágio atual: Segurança, Threat Modeling e Auditoria (`cap-10-seguranca`, fase Operations / Transversal).** Além de todo o stack empacotado em `cap-09-devops` (Harness, Spring Boot 4.2.1, Vue 3, PostgreSQL 16, Redis 7, RabbitMQ, Mailpit, Actuator, `X-Correlation-Id` e Nginx *round-robin*), o repositório agora inclui a documentação de segurança em `docs/security/`: DFD + *Trust Boundaries*, Matriz STRIDE e Casos de Abuso, checklist OWASP ASVS (L1/L2/L3) + NIST SSDF (SP 800-218) e o relatório de auditoria direta (testes estáticos, dinâmicos e OWASP ZAP Baseline), sem alterar o código de produção.

O repositório evolui de forma incremental ao longo da série:

```text
docs/
  ddd/
    ubiquitous-language.md       # Glossário da Linguagem Ubíqua
    bounded-contexts.md          # Contextos Delimitados e Mapa de Contextos
    aggregates-and-invariants.md # Agregados, Objetos de Valor e Invariantes
  sdd/
    constitution.md              # Princípios inegociáveis do projeto
    spec.md                      # Especificação funcional e não-funcional (agnóstica)
    plan.md                      # Arquitetura, stack travada e ADRs
    tasks.md                     # Plano de tarefas executável da v1
  bdd/
    ciclo-viagem-e-auto-fechamento.feature    # Saída, chegada, auto-fechamento e CNH vencida
    divergencia-hodometro-e-retificacao.feature # Divergência não-bloqueante e retificação formal
    abastecimento-e-pedagio.feature           # Conferência aritmética da bomba e pedágios
    resiliencia-telemetria-e-acesso.feature   # Idempotência, GPS degradado e veículo inativo
  cdd/
    openapi.yaml                 # Contrato formal OpenAPI 3.1.0 da API REST v1
    README.md                    # Governança de contrato, breaking changes e paralelismo
  edd/
    media-kit.md                 # Contrato visual, tokens e viewports (390x844 e 1280x800)
    tokens.css                   # Design tokens CSS utilitários (alto contraste, monospace)
    showcase/index.html          # Showcase estático dos 5 estados canônicos do contrato visual
    evals.md                     # Arquitetura de Evals em 3 camadas e rubrica LLM-as-a-Judge
    playwright/                  # Camadas 1 e 2: asserts determinísticos + toHaveScreenshot
    judge/                       # Camada 3: dataset.json + evaluate_messages.py (--dry-run)
  security/
    dfd-trust-boundaries.md      # DFD e Fronteiras de Confiança (TB0-TB3)
    matriz-stride.md             # Matriz STRIDE, riscos (P x I) e Casos de Abuso
    asvs-ssdf-checklist.md       # Checklist OWASP ASVS (L1/L2/L3) e NIST SSDF (SP 800-218)
    relatorio-auditoria-direta.md # Evidências reais (estáticos, dinâmicos e OWASP ZAP)
backend/
  pom.xml                        # Java 25, Spring Boot 4.2.1 e Pitest (mutação >= 80%)
  src/main/java/io/github/vndmtrx/frota/domain/
    Hodometro.java               # Value Object imutável (km >= 0)
    ValorMonetarioAuditoria.java # Value Object em centavos + tolerância de R$ 0,05
    CondutorHabilitado.java      # Validade da CNH e desabilitação
    EventoLedger.java            # Eventos imutáveis (Saída, Chegada, Abastecimento, Pedágio, Retificação, Divergência)
    AlertaAuditoria.java         # Alertas não-bloqueantes para a gestão
    LivroDeBordo.java            # Agregado raiz com invariantes e idempotência
  src/test/java/io/github/vndmtrx/frota/domain/
    *Test.java                   # Suíte unitária pura (JUnit + AssertJ)
frontend/                        # SPA mobile-first + painel desktop (Vue 3 + TypeScript + Vite)
docker-compose.yml               # PostgreSQL 16, Redis 7, RabbitMQ 3.13 e Mailpit (+ profile full)
AGENTS.md                        # Mapa de arquitetura, fontes de verdade e comandos para agentes
.agent/rules/                    # Write-locks e portões de verificação
scripts/verify-harness.sh        # Portão único executável (Backend + Pitest + Frontend + Playwright + Judge)
.github/workflows/ci.yml         # Pipeline CI executando docker compose config + verify-harness.sh
```

### Executando o Harness Completo (todos os portões)

```bash
make verify
# ou diretamente:
./scripts/verify-harness.sh
```

### Subindo o ambiente de produção

O projeto inclui um perfil dedicado `prod` (`backend/src/main/resources/application-prod.yaml`), que exige que segredos obrigatórios (`DB_PASSWORD`, `RABBITMQ_PASSWORD`, `JWT_SECRET`, `CORS_ALLOWED_ORIGINS` e `MAIL_FROM`) sejam fornecidos explicitamente pelo ambiente e desativa a exposição de *stacktraces* ou mensagens internas nas respostas HTTP.

**Opção A — Stack completo empacotado em contêineres (recomendado):**

```bash
# 1. Copie o template de variáveis de produção e preencha os segredos reais
cp .env.prod.example .env

# 2. Compila e sobe PostgreSQL, Redis, RabbitMQ, Mailpit, Backend (backend-1 e backend-2 com Actuator + X-Correlation-Id) e Frontend (Nginx round-robin)
make prod-up
# ou: docker compose --profile full up -d --build

# 3. Para encerrar o stack completo
make prod-down
```

**Opção B — Empacotamento e execução direta do JAR (perfil `prod`):**

```bash
# Gera o JAR do backend e o bundle estático do frontend
make build

# Executa o backend com perfil prod via variável de ambiente
export SPRING_PROFILES_ACTIVE=prod
export DB_URL=jdbc:postgresql://localhost:5432/frota_ledger
export DB_USER=frota
export DB_PASSWORD="sua-senha-forte-de-banco"
export RABBITMQ_HOST=localhost
export RABBITMQ_USER=frota
export RABBITMQ_PASSWORD="sua-senha-forte-de-fila"
export JWT_SECRET="sua-chave-aleatoria-com-pelo-menos-32-bytes"
export CORS_ALLOWED_ORIGINS="https://frota.sua-organizacao.local"
export MAIL_HOST=smtp.sua-organizacao.local
export MAIL_PORT=587
export MAIL_FROM="frota-ledger@sua-organizacao.local"

java -jar backend/target/frota-ledger-0.0.1-SNAPSHOT.jar
# ou via propriedade de sistema:
java -Dspring.profiles.active=prod -jar backend/target/frota-ledger-0.0.1-SNAPSHOT.jar
```

Para listar todos os atalhos locais (`infra-up`, `run-dev`, `run-prod`, `prod-up`, `build`, `test`, `verify`, `clean`), execute `make help`.

### Executando os testes de domínio e mutação

```bash
cd backend
./mvnw test -Dtest="io.github.vndmtrx.frota.domain.*Test"
./mvnw pitest:mutationCoverage
```

### Executando os Evals visuais e o LLM-as-a-Judge (EDD)

```bash
# Camadas 1 e 2 (Playwright determinístico + regressão visual)
cd docs/edd/playwright
npm install
npx playwright test

# Camada 3 (LLM-as-a-Judge em modo dry-run local, sem chave paga)
python3 docs/edd/judge/evaluate_messages.py --dry-run
```

## Checkpoints da série (Tags Git)

Para acompanhar o repositório exatamente no estágio de qualquer capítulo da série, use `git checkout <tag>`:

| Tag | Capítulo / Estágio |
| :--- | :--- |
| `cap-02-ddd` | Capítulo 02: Modelagem de Domínio (`docs/ddd/`) |
| `cap-03-sdd` | Capítulo 03: Especificação Viva (`docs/sdd/`) |
| `cap-04-bdd` | Capítulo 04: Comportamento Verificável (`docs/bdd/`) |
| `cap-05-cdd` | Capítulo 05: Contrato OpenAPI 3.1.0 (`docs/cdd/`) |
| `cap-06-tdd-red` | Capítulo 06 (TDD — passo **Red**): suíte de testes falhando contra stubs mínimos |
| `cap-06-tdd` | Capítulo 06 (TDD — passo **Green**): núcleo de domínio puro passando + Pitest |
| `cap-07-edd` | Capítulo 07 (EDD): Media Kit visual, Playwright (`toHaveScreenshot`) e LLM-as-a-Judge |
| `cap-08-harness` | Capítulo 08 (Harness): `AGENTS.md`, portões unificados (`verify-harness.sh`), Backend Spring Boot + Cucumber e Frontend Vue 3 E2E |
| `cap-09-devops` | Extra E1 (Operations, DevOps & ODD): `backend-1`/`backend-2` atrás de Nginx round-robin, Actuator `/actuator/health`, `X-Correlation-Id` e `Makefile` |
| `cap-10-seguranca` | Extra E2 (Segurança): `docs/security/` com DFD + *Trust Boundaries*, Matriz STRIDE, Casos de Abuso, OWASP ASVS/NIST SSDF e auditoria direta (OWASP ZAP) |

## Licença

MIT.
