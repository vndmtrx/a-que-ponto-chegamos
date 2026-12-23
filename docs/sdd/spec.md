# Especificação Funcional e Não-Funcional (`spec.md`) — `a-que-ponto-chegamos`

> **Escopo:** v1 — Substituição da prancheta de papel no porta-luvas por um aplicativo web *mobile-first* acessado via QR Code fixado no veículo, acompanhado de painel web para o `Setor de Gestão da Frota`.
> **Agnosticismo:** este documento descreve **o quê** o sistema deve fazer e **por quê**, sem amarrar linguagem, framework ou banco de dados (decisões reservadas ao `plan.md`).

---

## 1. Problema e Objetivos

Frotas compartilhadas que dependem de pranchetas de papel sofrem com perda de folhas, rasuras, lançamentos retroativos feitos de memória e dificuldade de auditar abastecimentos contra o cartão corporativo.

Os objetivos da v1 são:

1. Permitir que qualquer servidor autenticado registre saídas, chegadas, abastecimentos e pedágios diretamente pelo celular ao escanear o QR Code do veículo.
2. Garantir trilha de auditoria imutável (`append-only`) com carimbo de tempo do servidor e telemetria passiva de GPS.
3. Evitar que erros de um condutor travem a operação do próximo condutor.
4. Entregar ao `Setor de Gestão da Frota` autonomia para cadastrar veículos (com geração de QR Code), cadastrar condutores habilitados, consultar o histórico e emitir retificações formais.

## 2. Fora de Escopo (v1)

- Rastreamento GPS contínuo em tempo real, *geofencing* ou integração com telemetria veicular (OBD-II).
- Sistema próprio de agendamento/reserva de veículos (apenas referência opcional a um código externo `ReferenciaReserva`).
- Modo *offline-first* com sincronização local em fila no navegador (IndexedDB).
- Gestão contábil completa, controle de multas, manutenção preventiva ou upload obrigatório de foto de nota fiscal.

## 3. Perfis de Acesso

| Perfil | Autenticação | Capacidades na v1 |
| :--- | :--- | :--- |
| **Servidor (`AutorLancamento`)** | Credencial LDAP corporativa | Acessar veículo via QR Code; registrar Saída, Chegada, Abastecimento e Pedágio; visualizar apenas o estado necessário para seu lançamento atual (sem ver erros de hodômetro de colegas). |
| **Setor de Gestão da Frota (`ROLE_GESTAO_FROTA`)** | Credencial LDAP corporativa + grupo/papel de gestão | Cadastrar e inativar veículos; gerar e imprimir QR Code do veículo; cadastrar e inativar condutores habilitados; consultar o livro de bordo completo e divergências; emitir `EventoRetificado` com justificativa. |

## 4. Requisitos Funcionais

### RF-01 — Acesso via QR Code e Autenticação
- Cada veículo ativo possui uma URL única embutida em um QR Code fixado no painel.
- Ao abrir a URL sem sessão ativa, o usuário é direcionado ao login corporativo (LDAP) e, após autenticar, retorna automaticamente à tela do veículo escaneado.
- A sessão permanece válida durante o turno de trabalho para evitar redigitação de senha a cada parada (abastecimento, pedágio, chegada).

### RF-02 — Fluxo de Duas Telas para Lançamentos Móveis
- Todo lançamento móvel (`Saida`, `Chegada`, `Abastecimento`, `Pedagio`) segue obrigatoriamente duas telas:
  1. **Tela de Preenchimento:** campos mínimos, teclado numérico nos campos de hodômetro/litros/valor e captura passiva de GPS em segundo plano.
  2. **Tela de Confirmação:** resumo legível dos dados informados + aviso explícito de que, após confirmado, o registro entra no livro de bordo e qualquer correção exige acionar o `Setor de Gestão da Frota`.

### RF-03 — Registro de Saída (`SaidaRegistrada`)
- Campos obrigatórios: `CondutorHabilitado` (seleção entre condutores ativos), `origem`, `destino`, `hodometro` (inteiro positivo), `modoUso` (`RESERVA_EXTERNA` com `ReferenciaReserva` opcional ou `USO_SETORIAL` vinculado ao `Setor` do veículo).
- Se existir uma viagem anterior ainda aberta no `LivroDeBordo`, o sistema **não bloqueia** a nova saída: emite automaticamente `ChegadaRegistrada` com origem `AUTOMATICA_POR_NOVA_SAIDA` usando o novo hodômetro e enfileira notificação educativa para o condutor anterior.

### RF-04 — Registro de Chegada (`ChegadaRegistrada`)
- Campos obrigatórios: `hodometro` (inteiro positivo) e observação opcional.
- Fecha a viagem atualmente aberta para o veículo.

### RF-05 — Registro de Abastecimento (`AbastecimentoRegistrado`)
- Pode ser registrado a qualquer momento (com viagem aberta ou fechada).
- Campos obrigatórios: `hodometro`, `litros` (decimal positivo), `valorTotal` (decimal positivo), `precoPorLitro` (calculável ou informável com conferência). Não exige foto da nota fiscal.

### RF-06 — Registro de Pedágio (`PedagioRegistrado`)
- Pode ser registrado a qualquer momento.
- Campos obrigatórios: `valor` (decimal positivo) e `pracaOuLocal` (texto curto).

### RF-07 — Detecção Não-Bloqueante de Divergência de Hodômetro
- Sempre que um evento informar hodômetro **menor** que o último hodômetro válido registrado no `LivroDeBordo`:
  - O lançamento do condutor atual é aceito normalmente (sem exibir o valor anterior nem bloquear a tela).
  - O sistema emite `DivergenciaHodometroDetectada` vinculando o evento atual e o evento anterior suspeito.
  - Uma notificação educativa assíncrona é enviada ao condutor do lançamento anterior e registrada para ciência do `Setor de Gestão da Frota`.

### RF-08 — Retificação Formal (`EventoRetificado`)
- Restrito a `ROLE_GESTAO_FROTA`.
- Exige referência ao `eventoOriginalId`, novos valores corrigidos e `justificativa` textual não vazia.
- O evento original permanece intacto no histórico.

### RF-09 — Notificações Educativas Assíncronas
- O envio de notificações por e-mail ocorre de forma assíncrona, fora do caminho crítico da requisição HTTP do celular.
- Indisponibilidade do servidor de e-mail nunca pode causar erro no lançamento do condutor.

### RF-10 — Gestão de Cadastros Base (`Setor de Gestão da Frota`)
- Cadastrar, editar dados cadastrais e inativar `Veiculo` (placa, modelo, setor vinculado, código único do QR Code).
- Gerar página/imagem de QR Code pronta para impressão e fixação no veículo.
- Cadastrar e inativar `CondutorHabilitado` (nome, identificação funcional, validade da habilitação).
- Consultar linha do tempo do `LivroDeBordo` por veículo, período e tipo de evento, destacando divergências abertas e retificações.

## 5. Requisitos Não-Funcionais

- **RNF-01 — Conectividade Online-First Resiliente:** a v1 exige conexão para efetivar o lançamento. Em caso de falha de rede ou *timeout*, o aplicativo preserva todos os dados preenchidos na tela e permite nova tentativa segura usando `Idempotency-Key`, evitando lançamentos duplicados caso a primeira requisição tenha chegado ao servidor.
- **RNF-02 — Usabilidade Mobile-First:** interface otimizada para uso com uma mão em telas de 360px de largura, contraste adequado sob luz solar direta e tempo médio de registro inferior a 30 segundos após autenticado.
- **RNF-03 — Integridade Temporal:** todo evento recebe `registradoEm` em UTC gerado exclusivamente pelo servidor.
- **RNF-04 — Telemetria Passiva:** a tentativa de captura de GPS deve ter *timeout* curto (ex.: 5 segundos) e gravar explicitamente o status (`CAPTURADA`, `INDISPONIVEL` ou `NEGADA`) junto com `accuracy` quando disponível.
- **RNF-05 — Operação Stateless:** qualquer instância da API deve ser capaz de atender qualquer requisição autenticada sem afinidade de sessão (*sticky session*).
- **RNF-06 — Auditabilidade:** cada evento registra `autorLancamentoId`, `condutorHabilitadoId` (quando aplicável), `veiculoId`, `registradoEm`, `telemetriaGps` e `idempotencyKey`.
- **RNF-07 — Privacidade Operacional:** o condutor atual não visualiza valores de hodômetro digitados por colegas anteriores nem alertas de divergência de terceiros.

## 6. Casos de Borda Críticos

1. **Duplo clique ou queda de 4G no botão Confirmar:** a mesma `Idempotency-Key` retorna o resultado original sem duplicar o evento no ledger.
2. **Condutor recusa permissão de GPS no navegador:** o lançamento prossegue normalmente com `telemetriaGps.status = NEGADA`.
3. **Veículo inativado pela gestão:** escanear o QR Code exibe mensagem clara informando que o veículo está fora de operação e bloqueia novos lançamentos.
4. **Condutor tenta lançar em nome de condutor inativo:** o sistema rejeita o comando e orienta acionar o `Setor de Gestão da Frota`.
5. **Saída registrada sobre viagem aberta de outro condutor:** auto-fechamento educativo da viagem anterior + abertura imediata da nova viagem na mesma transação atômica.
