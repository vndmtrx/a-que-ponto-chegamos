# Contextos Delimitados (Bounded Contexts)

O sistema `a-que-ponto-chegamos` é pequeno em escopo funcional, mas separa responsabilidades em quatro Contextos Delimitados para evitar que detalhes de infraestrutura (como diretórios LDAP ou consultas analíticas de auditoria) contaminem as regras do Livro de Bordo.

## 1. Livro de Bordo (Core Domain)

- **Responsabilidade:** Garantir a integridade cronológica e imutável dos eventos de cada Veículo (Saída, Chegada, Abastecimento, Retificação).
- **Por que é Core:** É aqui que moram as invariantes que substituem a confiança frágil da prancheta de papel (hodômetro monotônico, exclusividade de viagem aberta, trilha *append-only*).

## 2. Identidade e Acesso (Generic Subdomain)

- **Responsabilidade:** Autenticar o Condutor contra o diretório corporativo (LDAP) e fornecer sua identidade mínima (`condutor_id`, `nome_exibicao`, `ativo`).
- **Fronteira (ACL):** O Livro de Bordo nunca fala LDAP diretamente. Uma **Camada Anticorrupção (Anti-Corruption Layer)** traduz o retorno do diretório externo para um Objeto de Valor `IdentidadeCondutor` do nosso domínio, permitindo testar o núcleo sem servidor LDAP ativo.

## 3. Cadastro de Frota (Supporting Subdomain)

- **Responsabilidade:** Manter o catálogo de veículos ativos, placas, modelos e o vínculo entre o identificador do QR Code fixado no painel e o `veiculo_id`.
- **Fronteira:** Fornece leitura de referência (Conformist / Customer-Supplier leve) para o Livro de Bordo validar se um QR Code pertence a um veículo ativo.

## 4. Auditoria e Conferência (Supporting Subdomain)

- **Responsabilidade:** Consolidar extratos imutáveis do Livro de Bordo, destacar leituras de GPS degradadas ou fora do esperado e permitir o confronto de eventos de Abastecimento com a fatura do cartão corporativo.
- **Fronteira:** Consome eventos do Livro de Bordo em modo somente leitura (Published Language / Read Model). Nunca muta o Livro de Bordo.
