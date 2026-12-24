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

> **Estágio atual: Contratos Rígidos (CDD — abertura da fase Construction).** Passamos pelo portão de *Inception* (`docs/ddd/`, `docs/sdd/`, `docs/bdd/`) e agora travamos o contrato formal OpenAPI 3.1.0 (`docs/cdd/openapi.yaml`) com governança de evolução, HATEOAS no QR Code, RFC 9457, Refresh Token Rotation e exportação CSV de auditoria. Ainda não há código-fonte de aplicação neste repositório.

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
    tasks.md                     # Tarefas atômicas e verificáveis
  bdd/
    ciclo-viagem-e-auto-fechamento.feature    # Saída, chegada, auto-fechamento e CNH vencida
    divergencia-hodometro-e-retificacao.feature # Divergência não-bloqueante e retificação formal
    abastecimento-e-pedagio.feature           # Conferência aritmética da bomba e pedágios
    resiliencia-telemetria-e-acesso.feature   # Idempotência, GPS degradado e veículo inativo
  cdd/
    openapi.yaml                 # Contrato formal OpenAPI 3.1.0 da API REST v1
    README.md                    # Governança de contrato, breaking changes e paralelismo
```

## Licença

MIT.
