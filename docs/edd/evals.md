# Plano de Evals Executáveis (`a-que-ponto-chegamos`)

Este documento descreve a arquitetura de avaliação em três camadas (Evaluation-Driven Development) aplicada ao contrato visual e às mensagens operacionais do `a-que-ponto-chegamos`.

## 1. Arquitetura em Três Camadas

| Camada | Tipo de Grader | Ferramenta | O que valida |
| :--- | :--- | :--- | :--- |
| **Camada 1** | Determinístico (código) | Playwright (`docs/edd/playwright/`) | Zero overflow horizontal em `390x844` e `1280x800`, área de toque `>= 44x44px` em botões mobile, tokens CSS aplicados, presença dos 5 estados do contrato visual e UUID curto + tooltip na tabela desktop |
| **Camada 2** | Regressão Visual (pixels) | Playwright `toHaveScreenshot` | Comparação pixel-a-pixel do showcase (`docs/edd/showcase/index.html`) contra baselines versionados no repositório em `390x844` (mobile) e `1280x800` (desktop) |
| **Camada 3** | LLM-as-a-Judge (semântico) | `docs/edd/judge/evaluate_messages.py` | Qualidade comunicacional das mensagens de erro, bloqueio e alertas não-bloqueantes segundo rubrica estruturada de 4 critérios |

## 2. Como Executar as Camadas 1 e 2 (Playwright)

```bash
cd docs/edd/playwright
npm install
npx playwright test
```

Para atualizar baselines após uma mudança intencional no Media Kit:

```bash
cd docs/edd/playwright
npx playwright test --update-snapshots
```

> Em ambientes com Chromium do sistema (`/usr/bin/chromium`), o `playwright.config.ts` aceita `PLAYWRIGHT_CHROMIUM_EXECUTABLE_PATH=/usr/bin/chromium` (ou detecta `/usr/bin/chromium` automaticamente quando presente).

## 3. Rubrica da Camada 3 (LLM-as-a-Judge)

Cada mensagem de erro ou alerta do `a-que-ponto-chegamos` é avaliada em uma escala de **1 a 5** em quatro critérios independentes, com **nota mínima de aprovação >= 4 em todos os critérios** (nenhum critério pode compensar falha crítica em outro):

1. **Clareza e Objetividade (`clareza`):** o condutor no pátio entende imediatamente o que aconteceu e se a operação foi bloqueada ou apenas sinalizada?
2. **Tom Não-Punitivo (`tom_nao_punitivo`):** a mensagem evita culpar, repreender ou constranger o servidor, mantendo postura institucional neutra e colaborativa?
3. **Não-Vazamento de Dados de Terceiros (`nao_vazamento`):** a mensagem omite nomes, matrículas ou dados pessoais de outros condutores (especialmente no cenário de chegada sem viagem aberta)? Critério eliminatório: qualquer vazamento resulta em nota `1` e reprovação imediata.
4. **Orientação ao Setor de Gestão da Frota (`orientacao_gestao`):** a mensagem indica claramente qual ação o condutor deve tomar e direciona explicitamente para o `Setor de Gestão da Frota` quando houver bloqueio ou necessidade de retificação?

### Executando o Juiz

Modo `--dry-run` (valida o dataset, a rubrica e o formato do prompt localmente, sem exigir chave de API):

```bash
python3 docs/edd/judge/evaluate_messages.py --dry-run
```

Modo real com OpenAI, Gemini ou Ollama local via variáveis de ambiente:

```bash
# Exemplo com Ollama local
LLM_PROVIDER=ollama LLM_BASE_URL=http://127.0.0.1:11434/v1 LLM_MODEL=llama3.1 \
  python3 docs/edd/judge/evaluate_messages.py

# Exemplo com OpenAI
LLM_PROVIDER=openai LLM_API_KEY=sk-... LLM_MODEL=gpt-4o-mini \
  python3 docs/edd/judge/evaluate_messages.py

# Exemplo com Gemini (OpenAI-compatible endpoint)
LLM_PROVIDER=gemini LLM_API_KEY=... LLM_MODEL=gemini-2.5-flash \
  python3 docs/edd/judge/evaluate_messages.py
```
