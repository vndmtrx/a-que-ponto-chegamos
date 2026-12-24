# language: pt
Funcionalidade: Ciclo de viagem e auto-fechamento educativo no livro de bordo
  Como servidor autenticado utilizando um veículo compartilhado
  Quero registrar saídas e chegadas de forma rápida e sem travar o próximo condutor
  Para manter o histórico de movimentação confiável sem depender de pranchetas de papel

  Contexto:
    Dado que o veículo de placa "ABC-1D23" está ativo no cadastro da frota
    E que o último hodômetro válido no livro de bordo é 42100 km
    E que a condutora "Maria Silva" está ativa com habilitação válida até "2028-10-15"

  Cenário: Registrar saída regular com veículo livre
    Dado que o veículo "ABC-1D23" não possui viagem em andamento
    E que o servidor autenticado "Carlos Souza" atua como autor do lançamento
    Quando "Carlos Souza" registra uma saída para a condutora "Maria Silva" com origem "Garagem Central", destino "Unidade Leste", modo "USO_SETORIAL" e hodômetro 42100 km
    Então o livro de bordo grava um evento imutável de "SaidaRegistrada" com hodômetro 42100 km
    E o evento registra "Carlos Souza" como autor do lançamento e "Maria Silva" como condutora habilitada
    E o veículo passa a ter uma viagem em andamento

  Cenário: Registrar chegada encerrando viagem em andamento
    Dado que o veículo "ABC-1D23" possui uma viagem em andamento iniciada com hodômetro 42100 km
    Quando a condutora "Maria Silva" registra uma chegada com hodômetro 42185 km
    Então o livro de bordo grava um evento imutável de "ChegadaRegistrada" com hodômetro 42185 km
    E a viagem em andamento é encerrada

  Cenário: Bloquear chegada quando não existe viagem aberta
    Dado que o veículo "ABC-1D23" não possui viagem em andamento
    Quando a condutora "Maria Silva" tenta registrar uma chegada com hodômetro 42190 km
    Então o sistema rejeita o lançamento informando que não há viagem aberta para o veículo
    E a mensagem não exibe dados de condutores ou lançamentos anteriores
    E orienta acionar o Setor de Gestão da Frota para eventual registro retroativo

  Cenário: Auto-fechamento educativo ao registrar saída sobre viagem ainda aberta
    Dado que o veículo "ABC-1D23" possui uma viagem em andamento iniciada por "João Pereira" com hodômetro 42100 km
    Quando a condutora "Maria Silva" registra uma nova saída com origem "Garagem Central", destino "Sede Administrativa", modo "RESERVA_EXTERNA", referência "RES-2026-041" e hodômetro 42240 km
    Então o livro de bordo grava primeiro uma "ChegadaRegistrada" com origem "AUTOMATICA_POR_NOVA_SAIDA" e hodômetro 42240 km
    E grava em seguida a nova "SaidaRegistrada" para "Maria Silva" com hodômetro 42240 km na mesma operação atômica
    E uma notificação educativa assíncrona é enfileirada para "João Pereira"
    E "Maria Silva" não recebe alertas nem detalhes sobre o esquecimento de "João Pereira"

  Cenário: Bloquear saída e desabilitar condutor com CNH vencida no pátio
    Dado que o condutor "Roberto Lima" está ativo no cadastro com habilitação vencida em "2026-11-30"
    E que a data atual do servidor é "2026-12-23"
    E que o veículo "ABC-1D23" não possui viagem em andamento
    Quando "Roberto Lima" tenta registrar uma saída com origem "Garagem Central", destino "Almoxarifado", modo "USO_SETORIAL" e hodômetro 42250 km
    Então o sistema bloqueia a saída informando que a CNH consta como expirada no cadastro
    E o cadastro do condutor "Roberto Lima" é desabilitado automaticamente até a adequação do documento junto ao Setor de Gestão da Frota
    E nenhum evento de "SaidaRegistrada" é gravado no livro de bordo

  Cenário: Não travar chegada caso a CNH vença durante uma viagem já em andamento
    Dado que o condutor "Roberto Lima" iniciou uma viagem válida no veículo "ABC-1D23" em "2026-11-29" com hodômetro 42200 km
    E que sua habilitação venceu em "2026-11-30" e a data atual do servidor é "2026-12-01"
    Quando "Roberto Lima" registra a chegada com hodômetro 42310 km
    Então o livro de bordo grava normalmente a "ChegadaRegistrada" para encerrar a viagem em trânsito
    E o sistema emite alerta de auditoria para o Setor de Gestão da Frota e desabilita "Roberto Lima" para novas saídas até a regularização
