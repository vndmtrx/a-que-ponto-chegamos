# Agregados, Objetos de Valor e Invariantes

## Agregado Raiz: `LivroDeBordo`

Cada Veículo possui exatamente um `LivroDeBordo` identificado por `veiculo_id`. Toda mutação de estado (registrar Saída, registrar Chegada, registrar Abastecimento, registrar Pedágio, registrar Retificação) passa pela raiz do agregado, que aplica as invariantes e emite os eventos imutáveis correspondentes.

## Objetos de Valor (Value Objects)

- **`Hodometro`**: inteiro não negativo (`km >= 0`), imutável, comparável (`>=`).
- **`TelemetriaAuditoria`**:
  - `registrado_em_servidor`: timestamp oficial gerado exclusivamente pelo servidor (nunca confia no relógio do celular).
  - `leitura_gps`: estado `CAPTURADA` (`latitude`, `longitude`, `accuracy_metros > 0`), `INDISPONIVEL` ou `NEGADA`. Dado puramente passivo de telemetria na v1 (sem geofence funcional).
- **`IdentidadeAutor`**: `autor_id` e `nome_exibicao` produzidos pela ACL do LDAP.
- **`CondutorHabilitadoRef`**: `condutor_id` validado contra o cadastro de condutores habilitados (pode diferir do `IdentidadeAutor` quando um passageiro registra o evento).
- **`ReferenciaReserva`**: código opcional de viagem/reserva externa; quando ausente, o deslocamento é classificado como `USO_SETORIAL` vinculado ao `setor_id` do veículo.
- **`ValorMonetarioAuditoria`**: centavos inteiros (`>= 0`) + moeda (`BRL`), usado em abastecimentos (junto com litros e preço por litro) e pedágios para conferência de prestação de contas.

## Invariantes e Regras de Domínio

1. **Imutabilidade (*Append-Only*) e Governança de Retificação:** Eventos gravados no `LivroDeBordo` são imutáveis: nunca são alterados nem excluídos. Apenas o **Setor de Gestão da Frota** tem permissão para emitir `EventoRetificado` referenciando `evento_referenciado_id` (para reduzir erro humano na origem, o fluxo de campo exige tela de preenchimento + tela de confirmação explícita).
2. **Viagem Única com Fechamento Automático Educativo:** Um Veículo tem no máximo uma Viagem `EM_ANDAMENTO` por vez. Se uma nova `Saida` chegar com uma viagem ainda aberta, o agregado **não bloqueia** o novo condutor: ele emite primeiro `ChegadaRegistrada` com origem `AUTOMATICA_POR_NOVA_SAIDA` (usando o hodômetro da nova Saída) e sinaliza orientação educativa ao condutor anterior, abrindo em seguida a nova `SaidaRegistrada`.
3. **Separação entre Autor e Condutor Habilitado:** Todo evento de `Saida` exige um `CondutorHabilitadoRef` válido, mas permite que o `IdentidadeAutor` seja um passageiro/carona autenticado no LDAP.
4. **Divergência de Hodômetro sem Travar o Pátio:** Se o `Hodometro` de um novo lançamento for menor que o último `Hodometro` registrado (ex.: erro de digitação do condutor anterior), o sistema **não bloqueia** nem expõe o erro ao condutor atual; grava o lançamento normalmente e emite o evento de domínio `DivergenciaHodometroDetectada` notificando o condutor anterior para justificar junto ao **Setor de Gestão da Frota**, que emitirá a `Retificacao`.
5. **Degradação Graciosa de Telemetria:** Ausência ou recusa de GPS no celular nunca bloqueia um lançamento; o evento é aceito com `leitura_gps` marcada como `INDISPONIVEL` ou `NEGADA`, mantendo sempre o horário oficial do servidor.
6. **Idempotência de Sincronização:** Em cenários de 4G intermitente, o reenvio do mesmo comando com o mesmo `id_evento_cliente` é reconhecido pelo agregado e não duplica o lançamento no `LivroDeBordo`.
