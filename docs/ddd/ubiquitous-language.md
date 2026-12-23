# Linguagem Ubíqua (Ubiquitous Language)

Este glossário define os termos oficiais do domínio do `a-que-ponto-chegamos`, consolidados após a entrevista de descoberta com o especialista de domínio. Cada termo aqui deve aparecer com o **mesmo nome** nas conversas de negócio, nas especificações, nos testes e no código-fonte.

## Termos do Domínio Central (Livro de Bordo)

| Termo | Definição no domínio | Não confundir com |
| :--- | :--- | :--- |
| **Veículo** | Automóvel pertencente à frota compartilhada, vinculado a um **Setor** (ou pool de viagens) e identificado pela placa e pelo QR Code físico no painel. | `Asset`, `Equipamento` |
| **Condutor Habilitado** | Pessoa cadastrada e habilitada a dirigir veículos da frota. É o responsável pelo deslocamento. | `User` genérico, `Motorista` |
| **Autor do Lançamento** | Pessoa autenticada via LDAP que efetivamente submeteu o evento no aplicativo. Pode ser o próprio **Condutor Habilitado** ou um passageiro/carona registrando para evitar distração ao volante. | `Condutor` (nem sempre coincidem) |
| **Setor de Gestão da Frota** | Equipe responsável por auditar divergências, orientar condutores e emitir eventos de **Retificação**. | `Admin` genérico de sistema |
| **Livro de Bordo** | Sequência cronológica e imutável (*append-only*) de eventos ocorridos com um único Veículo. Contraparte digital da prancheta de papel. | Tabela mutável de viagens |
| **Viagem** | Deslocamento de um Veículo sob responsabilidade de um **Condutor Habilitado**, iniciado por uma **Saída** e encerrado por uma **Chegada** (manual ou automática). Pode ser vinculada a uma **Referência de Reserva** externa ou a um **Uso Setorial** avulso. | Trajeto GPS contínuo |
| **Referência de Reserva** | Código opcional de uma viagem/solicitação gerenciada em sistema externo. Quando ausente, o deslocamento é classificado como **Uso Setorial** (vinculado ao setor do veículo). | Módulo interno de agendamento |
| **Saída** | Evento que abre uma Viagem: registra **Autor do Lançamento**, **Condutor Habilitado**, **Referência de Reserva** (opcional), origem, destino previsto, **Hodômetro** inicial e **Telemetria de Auditoria**. | Reserva antecipada |
| **Chegada** | Evento que encerra a Viagem aberta do Veículo. Pode ser `MANUAL` (registrada ao devolver o carro) ou `AUTOMATICA_POR_NOVA_SAIDA` (emitida quando o próximo condutor abre nova Saída, gerando orientação educativa ao anterior). | Exclusão da viagem ativa |
| **Abastecimento** | Evento registrável a qualquer momento, contendo **Hodômetro**, litros, valor pago e preço por litro (o cupom físico segue para prestação de contas). | Lançamento contábil / Nota Fiscal |
| **Pedágio** | Evento registrável a qualquer momento para compor a trilha de prestação de contas (valor pago, praça/local e **Telemetria de Auditoria**). | Despesa genérica |
| **Retificação** | Novo evento *append-only* emitido **exclusivamente pelo Setor de Gestão da Frota**, referenciando um evento anterior por `evento_referenciado_id`, corrigindo erro de digitação sem apagar o histórico original. | `UPDATE` ou `DELETE` no banco |
| **Hodômetro** | Objeto de Valor representando a quilometragem inteira acumulada no painel do Veículo (em km). | Distância percorrida da viagem |
| **Telemetria de Auditoria** | Metadados passivos anexados a cada evento: horário oficial **do servidor** (nunca do celular) e **Leitura GPS** (`CAPTURADA` com `lat`/`lng`/`accuracy`, `INDISPONIVEL` ou `NEGADA`). Sem uso funcional/geofence na v1. | Rastreamento em tempo real |

## Regras de Nomenclatura

1. **Correspondência canônica:** quando o código for escrito, cada termo acima terá exatamente um correspondente único (sem sinônimos soltos como `trip` num arquivo e `journey` no outro).
2. **Sem vazamento de infraestrutura:** termos como *JWT*, *LDAP*, *IndexedDB*, *SQLite* ou *HTTP 409* não pertencem à Linguagem Ubíqua do núcleo do domínio.
