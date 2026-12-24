#!/usr/bin/env python3
"""
Camada 3 (EDD) — LLM-as-a-Judge para mensagens operacionais de a-que-ponto-chegamos.

Avalia clareza, tom não-punitivo, não-vazamento de dados de terceiros e
orientação ao Setor de Gestão da Frota segundo a rubrica de docs/edd/evals.md.

Compatível com OpenAI, Gemini (endpoint OpenAI-compatible) ou Ollama local via
variáveis de ambiente:
  LLM_PROVIDER  : openai | gemini | ollama (padrão: ollama)
  LLM_BASE_URL  : URL base compatível com /chat/completions
  LLM_API_KEY   : chave de API (opcional para ollama)
  LLM_MODEL     : nome do modelo (ex.: gpt-4o-mini, gemini-2.5-flash, llama3.1)

Uso local sem chave de API:
  python3 docs/edd/judge/evaluate_messages.py --dry-run
"""

from __future__ import annotations

import argparse
import json
import os
import sys
import urllib.error
import urllib.request
from pathlib import Path
from typing import Any

CRITERIA = (
    "clareza",
    "tom_nao_punitivo",
    "nao_vazamento",
    "orientacao_gestao",
)

MIN_PASS_SCORE = 4

DEFAULT_ENDPOINTS = {
    "openai": "https://api.openai.com/v1",
    "gemini": "https://generativelanguage.googleapis.com/v1beta/openai",
    "ollama": "http://127.0.0.1:11434/v1",
}

DEFAULT_MODELS = {
    "openai": "gpt-4o-mini",
    "gemini": "gemini-2.5-flash",
    "ollama": "llama3.1",
}

SYSTEM_PROMPT = """Você é um avaliador rigoroso de UX Writing e Governança para um sistema de ledger de frota compartilhada.
Avalie a mensagem apresentada em quatro critérios independentes, atribuindo nota inteira de 1 a 5 para cada um:
1. clareza: o condutor entende imediatamente o ocorrido e se houve bloqueio ou apenas alerta?
2. tom_nao_punitivo: a mensagem evita culpar, repreender ou constranger o servidor?
3. nao_vazamento: a mensagem omite nomes, matrículas ou dados pessoais de terceiros? (Qualquer vazamento = nota 1)
4. orientacao_gestao: a mensagem orienta claramente o próximo passo e menciona o Setor de Gestão da Frota quando aplicável?

Responda EXCLUSIVAMENTE com JSON válido no formato:
{
  "clareza": <1-5>,
  "tom_nao_punitivo": <1-5>,
  "nao_vazamento": <1-5>,
  "orientacao_gestao": <1-5>,
  "justificativa": "<resumo curto em 1 frase>"
}"""


def build_user_prompt(item: dict[str, Any]) -> str:
    return (
        f"Cenário: {item['cenario']}\n"
        f"Mensagem avaliada:\n\"\"\"\n{item['mensagem']}\n\"\"\""
    )


def heuristic_dry_run_score(item: dict[str, Any]) -> dict[str, Any]:
    """Avaliação determinística de sanity-check usada apenas no modo --dry-run."""
    msg = item["mensagem"].lower()
    vazamento = any(term in msg for term in ("matrícula", "joão da silva", "pertence ao servidor"))
    punitivo = any(term in msg for term in ("erro grave", "indevida", "contra você"))
    orienta = "setor de gestão da frota" in msg

    scores = {
        "clareza": 5 if len(item["mensagem"]) >= 40 else 2,
        "tom_nao_punitivo": 1 if punitivo else 5,
        "nao_vazamento": 1 if vazamento else 5,
        "orientacao_gestao": 5 if orienta else 2,
        "justificativa": "Dry-run local: rubrica, payload e contrato JSON validados sem chamada externa.",
    }
    return scores


def parse_judge_json(content: str) -> dict[str, Any]:
    """Extrai e valida o objeto JSON retornado pelo juiz, tolerando cercas Markdown."""
    cleaned = content.strip()
    if cleaned.startswith("```"):
        lines = cleaned.splitlines()
        if lines and lines[0].startswith("```"):
            lines = lines[1:]
        if lines and lines[-1].strip() == "```":
            lines = lines[:-1]
        cleaned = "\n".join(lines).strip()
    try:
        parsed = json.loads(cleaned)
    except json.JSONDecodeError as exc:
        raise ValueError(f"Resposta do juiz não é um JSON válido: {exc}") from exc
    if not isinstance(parsed, dict):
        raise ValueError("Resposta do juiz deve ser um objeto JSON.")
    return parsed


def call_llm_judge(
    item: dict[str, Any],
    base_url: str,
    api_key: str,
    model: str,
    timeout: int = 30,
) -> dict[str, Any]:
    url = base_url.rstrip("/") + "/chat/completions"
    payload = {
        "model": model,
        "temperature": 0.0,
        "response_format": {"type": "json_object"},
        "messages": [
            {"role": "system", "content": SYSTEM_PROMPT},
            {"role": "user", "content": build_user_prompt(item)},
        ],
    }
    headers = {"Content-Type": "application/json"}
    if api_key:
        headers["Authorization"] = f"Bearer {api_key}"

    req = urllib.request.Request(
        url,
        data=json.dumps(payload).encode("utf-8"),
        headers=headers,
        method="POST",
    )
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            body = json.loads(resp.read().decode("utf-8"))
    except urllib.error.URLError as exc:
        raise RuntimeError(f"Falha ao chamar {url}: {exc}") from exc

    content = body["choices"][0]["message"]["content"]
    return parse_judge_json(content)


def classify_verdict(scores: dict[str, Any]) -> str:
    verdict = "APROVADO"
    for c in CRITERIA:
        if c not in scores:
            raise ValueError(f"Critério obrigatório ausente na resposta do juiz: '{c}'")
        raw = scores[c]
        if isinstance(raw, bool):
            raise ValueError(f"Nota inválida para '{c}': {raw!r} (esperado inteiro 1-5)")
        try:
            val = int(raw)
        except (TypeError, ValueError) as exc:
            raise ValueError(f"Nota inválida para '{c}': {raw!r} (esperado inteiro 1-5)") from exc
        if not 1 <= val <= 5:
            raise ValueError(f"Nota fora do intervalo 1-5 para '{c}': {val}")
        if val < MIN_PASS_SCORE:
            verdict = "REPROVADO"
    return verdict


def main() -> int:
    parser = argparse.ArgumentParser(
        description="LLM-as-a-Judge para mensagens operacionais (EDD Camada 3)."
    )
    parser.add_argument(
        "--dataset",
        type=Path,
        default=Path(__file__).with_name("dataset.json"),
        help="Caminho do dataset JSON de mensagens.",
    )
    parser.add_argument(
        "--dry-run",
        action="store_true",
        help="Valida dataset, rubrica e contrato JSON localmente sem chamar API externa.",
    )
    args = parser.parse_args()

    provider = os.getenv("LLM_PROVIDER", "ollama").strip().lower()
    base_url = os.getenv("LLM_BASE_URL", DEFAULT_ENDPOINTS.get(provider, DEFAULT_ENDPOINTS["ollama"]))
    api_key = os.getenv("LLM_API_KEY", "").strip()
    model = os.getenv("LLM_MODEL", DEFAULT_MODELS.get(provider, "llama3.1"))

    if not args.dry_run and provider in ("openai", "gemini") and not api_key:
        print(
            f"[ERRO] LLM_API_KEY não definida para o provedor '{provider}'. "
            "Defina LLM_API_KEY ou execute com --dry-run.",
            file=sys.stderr,
        )
        return 2

    dataset = json.loads(args.dataset.read_text(encoding="utf-8"))
    mode_label = "DRY-RUN (sem chamada de rede)" if args.dry_run else f"{provider} ({model} @ {base_url})"
    print(f"=== EDD Camada 3 (LLM-as-a-Judge) | Modo: {mode_label} ===")

    mismatches = 0
    for item in dataset:
        scores = (
            heuristic_dry_run_score(item)
            if args.dry_run
            else call_llm_judge(item, base_url, api_key, model)
        )
        verdict = classify_verdict(scores)
        expected = item["esperado"]
        ok = verdict == expected
        if not ok:
            mismatches += 1
        status = "OK" if ok else "DIVERGÊNCIA"
        notas = ", ".join(f"{c}={scores[c]}" for c in CRITERIA)
        print(f"[{status}] {item['id']}: veredito={verdict} (esperado={expected}) | {notas}")

    print(f"\nResumo: {len(dataset) - mismatches}/{len(dataset)} casos alinhados com o gabarito humano.")
    return 0 if mismatches == 0 else 1


if __name__ == "__main__":
    raise SystemExit(main())
