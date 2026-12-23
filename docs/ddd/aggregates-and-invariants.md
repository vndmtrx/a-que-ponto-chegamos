# Agregados, Objetos de Valor e Invariantes

## Agregado Raiz: `LivroDeBordo`

Cada Veículo possui exatamente um `LivroDeBordo` identificado por `veiculo_id`. Toda mutação de estado (registrar Saída, registrar Chegada, registrar Abastecimento, registrar Retificação) passa pela raiz do agregado, que valida as invariantes antes de anexar o novo evento.

## Objetos de Valor (Value Objects)

- **`Hodometro`**: inteiro não negativo (`km >= 0`), imutável, comparável (`>=`).
- **`LeituraGps`**:
  - Estado `CAPTURADA`: `latitude` (-90..90), `longitude` (-180..180), `accuracy_metros` (> 0).
  - Estado `INDISPONIVEL` ou `NEGADA`: motivo registrado explicitamente; **nunca** impede o lançamento em campo (ex.: garagem subterrânea), mas fica visível na Auditoria.
- **`IdentidadeCondutor`**: `condutor_id` (opaco, vindo da ACL do LDAP) + `nome_exibicao`.
- **`ValorMonetarioAuditoria`**: centavos inteiros (`>= 0`) + moeda (`BRL`). Armazenado apenas para conferência de fatura, sem lógica contábil.

## Invariantes de Domínio (Regras Invioláveis)

1. **Imutabilidade (*Append-Only*):** Eventos gravados no `LivroDeBordo` nunca sofrem `UPDATE` nem `DELETE`. Erros de digitação geram um evento de `Retificacao` apontando para `evento_referenciado_id`.
2. **Exclusividade de Viagem Aberta:** Um Veículo pode ter **no máximo uma** Viagem em estado `EM_ANDAMENTO` por vez. Registrar uma nova `Saida` com viagem aberta falha com erro de domínio (`ViagemJaEmAndamentoError`).
3. **Fechamento Exige Abertura:** Só é possível registrar `Chegada` se houver uma Viagem `EM_ANDAMENTO` para aquele Veículo (`NenhumaViagemAbertaError`).
4. **Monotonicidade do Hodômetro:** O `Hodometro` de qualquer novo evento (`Saida`, `Chegada`, `Abastecimento`) deve ser maior ou igual ao último `Hodometro` válido registrado no `LivroDeBordo` do Veículo (`HodometroRegressivoError`).
5. **Degradação Graciosa de GPS:** A ausência de sinal GPS ou a recusa de permissão no navegador não bloqueia o registro operacional; o evento é aceito com `LeituraGps` marcada como `INDISPONIVEL` ou `NEGADA` para triagem na Auditoria.
6. **Idempotência de Sincronização:** Em cenários de 4G intermitente, o reenvio do mesmo comando com o mesmo `id_evento_cliente` não pode duplicar o lançamento no `LivroDeBordo`.
