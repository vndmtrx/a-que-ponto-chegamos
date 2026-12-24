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

> **Estágio atual: EDD, Media Kit Visual e Evals Executáveis (Construction).** Com o núcleo de domínio puro protegido por testes unitários e mutação (`backend/`), travamos em `docs/edd/` o contrato visual (*Media Kit*, `tokens.css` e `showcase/index.html`) e três camadas de avaliação executável: asserções determinísticas de layout e toque (Camada 1), regressão visual com Playwright `toHaveScreenshot` (Camada 2) e rubrica + script `LLM-as-a-Judge` (Camada 3). A integração ponta a ponta (controllers HTTP, persistência real e frontend Vue 3 + Vite) fica para os próximos passos.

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
backend/
  compose.yaml                   # PostgreSQL, RabbitMQ, Redis e Mailpit
  pom.xml                        # Java 25, Spring Boot 4.2.1 e Pitest (mutação >= 80%)
  src/main/java/io/github/vndmtrx/frota/domain/
    Hodometro.java               # Value Object imutável (km >= 0)
    ValorMonetarioAuditoria.java # Value Object em centavos + tolerância de R$ 0,05
    CondutorHabilitado.java      # Validade da CNH e desabilitação
    EventoLedger.java            # Eventos imutáveis (Saída, Chegada, Abastecimento)
    AlertaAuditoria.java         # Alertas não-bloqueantes para a gestão
    LivroDeBordo.java            # Agregado raiz com invariantes e idempotência
  src/test/java/io/github/vndmtrx/frota/domain/
    *Test.java                   # Suíte unitária pura (JUnit 5 + AssertJ)
```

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

## Licença

MIT.
