# Media Kit & Contrato Visual (`a-que-ponto-chegamos`)

Este documento define o contrato visual de referência do ledger de frota `a-que-ponto-chegamos` antes da implementação do frontend Vue 3 + Vite. Assim como `docs/cdd/openapi.yaml` trava o contrato de API, este Media Kit trava tokens, hierarquia tipográfica, alvos de toque e comportamento responsivo para que a interface gerada com apoio de IA seja verificável por regressão visual e assertions determinísticas.

## 1. Direção Estética

Estética utilitária limpa voltada a operação real no pátio (celular sob luz solar) e auditoria administrativa no desktop (tabelas densas sem ruído decorativo):

- **Superfícies:** página `#fcfcfc` (`--color-bg-page`), cartões `#ffffff` (`--color-bg-surface`), fundo secundário `#f4f5f7` (`--color-bg-subtle`).
- **Bordas:** `1px solid #cccccc` para contêineres principais e campos de entrada; `1px solid #dddddd` para divisórias internas e células de tabela.
- **Cor de ação primária:** azul `#0066cc` (`--color-primary`) com contraste AA/AAA sobre branco.
- **Semântica de status:**
  - `ok` (verde `#166534` sobre `#ecfdf5`): operação regular / viagem em conformidade.
  - `warn` (âmbar `#92400e` sobre `#fffbeb`): alerta não-bloqueante (ex.: divergência aritmética de abastecimento `> R$ 0,05`, GPS degradado).
  - `danger` (vermelho `#991b1b` sobre `#fef2f2`): bloqueio operacional (ex.: CNH vencida na saída, veículo inativo, conflito de idempotência).
  - `neutral` (cinza `#374151` sobre `#f3f4f6`): metadados, estados arquivados ou eventos retificados.
- **Tipografia:** pilha *sans-serif* nativa do sistema para rótulos e mensagens; *monospace* (`--font-mono`) com `tabular-nums` obrigatório para placas, hodômetro, valores monetários, litros, timestamps e UUIDs.

## 2. Viewports de Referência e Invariantes Visuais

| Perfil | Viewport | Uso Principal | Invariantes Obrigatórias |
| :--- | :--- | :--- | :--- |
| **Condutor no pátio (Mobile-first)** | `390x844` | Leitura de QR Code, registro de `Saida` e `Abastecimento`, modal de confirmação imutável, bloqueio por CNH vencida e alerta não-bloqueante | Zero overflow horizontal (`scrollWidth <= innerWidth`); todos os botões e controles interativos com área de toque `>= 44x44px` |
| **Setor de Gestão da Frota (Desktop)** | `1280x800` | Painel de auditoria, alertas não-bloqueantes e histórico de `EventoRetificado` | Zero overflow horizontal; UUIDs exibidos em forma curta (`8` caracteres + reticências) com UUID completo em `title` (tooltip) e `data-full-uuid` |

## 3. Telas e Estados Canônicos no Showcase (`docs/edd/showcase/index.html`)

O showcase HTML estático consome diretamente `docs/edd/tokens.css` e materializa os 5 estados obrigatórios do contrato visual:

1. **Cabeçalho do Veículo via QR Code + Formulário de Saída/Abastecimento:** placa em monospace, último hodômetro conhecido e campos com `min-height: 44px`.
2. **Modal de Confirmação Explícita de Lançamento Imutável:** resume os dados antes do envio e declara explicitamente que o lançamento no ledger *append-only* não pode ser apagado após confirmação, apenas retificado pelo `Setor de Gestão da Frota`.
3. **Bloqueio por CNH Vencida na Saída:** alerta vermelho (`alert--danger`), tom não-punitivo, sem vazar dados de terceiros, orientando a regularização junto ao `Setor de Gestão da Frota`.
4. **Alerta Não-Bloqueante de Divergência Aritmética no Abastecimento:** alerta âmbar (`alert--warn`) exibido quando `|litros * precoPorLitro - valorTotal| > R$ 0,05`; permite revisar ou confirmar o envio mesmo assim, informando que uma notificação de auditoria será encaminhada ao `Setor de Gestão da Frota`.
5. **Tabela de Auditoria da Gestão (Desktop):** exibe eventos do ledger, badges semânticos, valores em monospace e `uuid-chip` curto com tooltip do UUIDv7 completo, sem gerar barra de rolagem horizontal na página.
