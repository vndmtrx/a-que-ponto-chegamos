# language: pt
Funcionalidade: Registro de abastecimentos com conferência aritmética e pedágios
  Como servidor autenticado em deslocamento
  Quero registrar abastecimentos com os valores da bomba e pedágios pagos na estrada
  Para viabilizar a conferência futura contra o cartão corporativo sem burocracia excessiva

  Contexto:
    Dado que o veículo de placa "GHI-7J89" está ativo no cadastro da frota
    E que o último hodômetro válido no livro de bordo é 60300 km
    E que o servidor autenticado "Carlos Souza" possui o perfil "ROLE_SERVIDOR"

  Esquema do Cenário: Conferência aritmética dos valores da bomba no abastecimento
    Quando "Carlos Souza" confirma um abastecimento com hodômetro 60450 km, <litros> litros, preço por litro <preco_litro> e valor total <valor_total>
    Então o sistema deve produzir o resultado "<resultado>"

    Exemplos:
      | litros | preco_litro | valor_total | resultado                                                               |
      | 40.00  | 5.89        | 235.60      | AbastecimentoRegistrado aceito sem alerta                               |
      | 33.33  | 6.00        | 200.00      | AbastecimentoRegistrado aceito dentro da tolerância                     |
      | 40.00  | 5.89        | 350.00      | AbastecimentoRegistrado aceito com notificação de auditoria para gestão |

  Cenário: Registrar pedágio a qualquer momento sem exigir viagem aberta
    Dado que o veículo "GHI-7J89" não possui viagem em andamento
    Quando "Carlos Souza" registra um pedágio no valor de 14.80 na praça "BR-050 Km 42"
    Então o livro de bordo grava um evento imutável de "PedagioRegistrado" com valor 14.80 e praça "BR-050 Km 42"
