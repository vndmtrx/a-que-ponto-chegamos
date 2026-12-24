#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"

if ! command -v node >/dev/null 2>&1 && [ -x /tmp/node22/node-v22.14.0-linux-x64/bin/node ]; then
  export PATH="/tmp/node22/node-v22.14.0-linux-x64/bin:$PATH"
fi

echo "==> [1/5] Backend: testes unitarios, integracao e BDD (./mvnw test)"
(cd "$ROOT_DIR/backend" && ./mvnw test)

echo "==> [2/5] Backend: teste de mutacao Pitest (./mvnw pitest:mutationCoverage)"
(cd "$ROOT_DIR/backend" && ./mvnw pitest:mutationCoverage)

echo "==> [3/5] Frontend: instalacao (se necessario) e build (npm run build)"
(cd "$ROOT_DIR/frontend" && ([ -d node_modules ] || npm ci) && npm run build)

echo "==> [4/5] EDD Camadas 1 & 2: Playwright (docs/edd/playwright)"
(cd "$ROOT_DIR/docs/edd/playwright" && ([ -d node_modules ] || npm ci) && npx playwright test)

echo "==> [5/5] EDD Camada 3: LLM-as-a-Judge --dry-run"
(cd "$ROOT_DIR" && python3 docs/edd/judge/evaluate_messages.py --dry-run)

echo "==> Todos os 5 portoes do harness passaram com sucesso."
