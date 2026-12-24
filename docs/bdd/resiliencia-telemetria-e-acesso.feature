# language: pt
Funcionalidade: Resiliência de rede, degradação graciosa de GPS e bloqueio de veículo inativo
  Como servidor operando em celular com conexão móvel instável
  Quero que reenvios após queda de sinal não dupliquem lançamentos e que falhas de GPS não travem meu trabalho
  Para usar o sistema em campo com a mesma confiabilidade de uma prancheta, mas com trilha auditável

  Contexto:
    Dado que o veículo de placa "JKL-2M34" está ativo no cadastro da frota
    E que a condutora "Maria Silva" está ativa e autenticada

  Cenário: Reenvio idempotente após queda de sinal não duplica evento no ledger
    Dado que "Maria Silva" já enviou uma saída com chave de idempotência "idem-9f8e7d" e hodômetro 28400 km gravada com sucesso
    Quando o aplicativo reenvia exatamente a mesma saída com a mesma chave "idem-9f8e7d" e hodômetro 28400 km
    Então o sistema retorna o resultado do evento original sem criar um segundo registro no livro de bordo

  Cenário: Rejeitar conflito quando a mesma chave de idempotência chega com conteúdo diferente
    Dado que "Maria Silva" já enviou uma saída com chave de idempotência "idem-9f8e7d" e hodômetro 28400 km gravada com sucesso
    Quando chega uma requisição com a mesma chave "idem-9f8e7d" mas com hodômetro 28999 km
    Então o sistema rejeita a requisição com conflito de idempotência
    E o evento original com hodômetro 28400 km permanece intacto no livro de bordo

  Cenário: Aceitar lançamento quando o condutor recusa permissão de GPS no navegador
    Dado que o navegador do celular negou acesso à geolocalização
    Quando "Maria Silva" registra uma chegada no veículo "JKL-2M34" com hodômetro 28450 km
    Então o livro de bordo grava normalmente a "ChegadaRegistrada" com telemetria GPS no status "NEGADA"
    E o carimbo de data e hora é gerado exclusivamente pelo relógio UTC do servidor

  Cenário: Bloquear qualquer lançamento em veículo inativado pela gestão
    Dado que o veículo de placa "ZZZ-9Z99" foi inativado pelo Setor de Gestão da Frota
    Quando "Maria Silva" escaneia o QR Code do veículo "ZZZ-9Z99" e tenta registrar uma saída
    Então o sistema bloqueia o lançamento informando que o veículo está fora de operação
