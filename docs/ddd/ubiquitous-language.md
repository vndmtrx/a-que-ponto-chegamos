# Linguagem Ubíqua (Ubiquitous Language)

Este glossário define os termos oficiais do domínio do `a-que-ponto-chegamos`. Cada termo aqui deve aparecer com o **mesmo nome** nas conversas de negócio, nas especificações, nos testes e no código-fonte.

## Termos do Domínio Central (Ledger de Frota)

| Termo | Definição no domínio | Não confundir com |
| :--- | :--- | :--- |
| **Veículo** | Automóvel pertencente à frota compartilhada, identificado pela placa e por um código QR físico fixado no painel. | `Asset`, `Car`, `Equipamento` |
| **Condutor** | Pessoa autorizada a retirar e devolver veículos da frota, identificada por sua matrícula/login corporativo no momento do lançamento. | `User` genérico, `Motorista` (profissão exclusiva) |
| **Livro de Bordo** | Sequência cronológica e imutável (*append-only*) de eventos ocorridos com um único Veículo. É a contraparte digital da prancheta de papel. | Tabela mutável de viagens |
| **Viagem** | Deslocamento de um Veículo sob responsabilidade de um Condutor, iniciado por um evento de **Saída** e encerrado por um evento de **Chegada**. | Trajeto GPS contínuo |
| **Saída** | Evento que abre uma Viagem: registra Condutor, data/hora, origem, destino previsto, **Hodômetro** inicial e **Leitura GPS**. | Reserva antecipada |
| **Chegada** | Evento que encerra a Viagem aberta do Veículo: registra data/hora, **Hodômetro** final e **Leitura GPS**. | Exclusão da viagem ativa |
| **Abastecimento** | Evento registrado durante ou ao final de um uso, contendo **Hodômetro**, quantidade de litros, valor pago (para auditoria do cartão) e **Leitura GPS**. | Lançamento contábil / Nota Fiscal |
| **Retificação** | Novo evento *append-only* que referencia um evento anterior por `evento_referenciado_id`, corrigindo um erro de digitação sem apagar o histórico original. | `UPDATE` ou `DELETE` no banco |
| **Hodômetro** | Objeto de Valor que representa a quilometragem inteira acumulada no painel do Veículo (em km). Nunca regride na linha do tempo válida do Livro de Bordo. | Distância percorrida da viagem |
| **Leitura GPS** | Objeto de Valor contendo latitude, longitude, precisão estimada em metros (`accuracy`) e estado da captura (`CAPTURADA`, `INDISPONIVEL`, `NEGADA`). | Rastreamento em tempo real |
| **Evidência de Auditoria** | Conjunto de metadados imutáveis anexados a cada evento (timestamp do servidor, timestamp do dispositivo, Leitura GPS, identificador do Condutor). | Log técnico de aplicação |

## Regras de Nomenclatura

1. **Verbos do domínio em português consistente ou inglês mapeado:** quando o código for escrito em inglês ou português, cada termo acima terá exatamente um correspondente canônico no código (sem sinônimos soltos como `trip` num arquivo e `journey` no outro).
2. **Sem vazamento de infraestrutura:** termos como *JWT*, *LDAP*, *IndexedDB*, *SQLite* ou *HTTP 409* não pertencem à Linguagem Ubíqua do núcleo do domínio.
