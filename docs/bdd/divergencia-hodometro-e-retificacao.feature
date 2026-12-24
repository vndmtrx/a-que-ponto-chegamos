# language: pt
Funcionalidade: Divergência de hodômetro não-bloqueante e retificação formal
  Como Setor de Gestão da Frota
  Quero detectar incoerências de hodômetro sem travar quem está no pátio e corrigi-las por retificação imutável
  Para preservar a integridade histórica do livro de bordo em auditorias

  Contexto:
    Dado que o veículo de placa "DEF-4G56" está ativo no cadastro da frota
    E que o último evento válido "EVT-100" registrado por "João Pereira" informou hodômetro 150000 km

  Cenário: Aceitar lançamento com hodômetro menor e emitir divergência sem expor o erro ao condutor atual
    Dado que a condutora "Maria Silva" está ativa e autenticada
    Quando "Maria Silva" registra uma saída no veículo "DEF-4G56" com hodômetro 15120 km
    Então o livro de bordo grava normalmente a "SaidaRegistrada" com hodômetro 15120 km
    E a tela de "Maria Silva" não exibe o hodômetro anterior nem qualquer alerta de divergência
    E o sistema emite o evento de domínio "DivergenciaHodometroDetectada" vinculando o novo evento ao "EVT-100"
    E uma notificação educativa assíncrona é enfileirada para "João Pereira" com ciência para o Setor de Gestão da Frota

  Cenário: Impedir que servidor comum emita retificação no livro de bordo
    Dado que o servidor autenticado "João Pereira" possui apenas o perfil "ROLE_SERVIDOR"
    Quando "João Pereira" tenta emitir uma retificação para o evento "EVT-100" alterando o hodômetro para 15000 km
    Então o sistema rejeita a operação por falta de permissão
    E o evento "EVT-100" permanece inalterado no livro de bordo

  Cenário: Retificar hodômetro errado resolvendo divergência e atualizando o valor efetivo
    Dado que existe uma divergência aberta vinculada ao evento "EVT-100"
    E que a usuária "Ana Gestora" está autenticada com o perfil "ROLE_GESTAO_FROTA"
    Quando "Ana Gestora" emite um "EventoRetificado" referenciando "EVT-100" com hodômetro 15000 km e justificativa "Erro de digitação de zero extra confirmado com o condutor"
    Então o evento original "EVT-100" permanece intacto no histórico
    E o "EventoRetificado" é gravado no livro de bordo vinculado a "EVT-100"
    E a divergência vinculada a "EVT-100" passa ao estado resolvida
    E o hodômetro efetivo vigente do veículo passa a considerar o valor retificado nos cálculos futuros

  Cenário: Permitir nova retificação sobre o mesmo evento original mantendo toda a trilha
    Dado que o evento "EVT-100" já possui um "EventoRetificado" anterior com hodômetro 15000 km
    E que a usuária "Ana Gestora" está autenticada com o perfil "ROLE_GESTAO_FROTA"
    Quando "Ana Gestora" emite um novo "EventoRetificado" referenciando "EVT-100" com hodômetro 15080 km e justificativa "Conferência física do hodômetro no pátio"
    Então o livro de bordo mantém o evento original "EVT-100" e ambas as retificações na linha do tempo
    E o hodômetro efetivo do evento "EVT-100" passa a ser 15080 km
