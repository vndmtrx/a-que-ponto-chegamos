# Governança de Contratos (CDD) — `a-que-ponto-chegamos`

> **Fase no AI-DLC:** **Construction (Construção)** — abertura oficial após o fechamento do portão de *Inception* (`docs/ddd/`, `docs/sdd/`, `docs/bdd/`).

Este diretório abriga o contrato formal da API REST do projeto (`docs/cdd/openapi.yaml`, OpenAPI 3.1.0). Ele é a **fonte única de verdade** entre o backend (Java 25 / Spring Boot 4.2.1), o frontend (Vue 3 / TypeScript) e qualquer agente de IA envolvido na implementação.

## Decisões travadas no contrato v1

1. **Identificador opaco no QR Code:** cada veículo é endereçado por `veiculoId` (UUID v4) em `/v/{veiculoId}` -> `GET /api/v1/veiculos/{veiculoId}`. Evita enumeração sequencial e preserva o adesivo físico no painel mesmo se placa ou setor mudarem.
2. **Erros estruturados (RFC 9457):** toda resposta `4xx`/`5xx` usa `application/problem+json` com o campo estável `errorCode` (`CNH_EXPIRADA`, `IDEMPOTENCY_CONFLICT`, `CHEGADA_SEM_VIAGEM_ABERTA`, `VEICULO_INATIVO`, `RETIFICACAO_NAO_AUTORIZADA`, `REFRESH_TOKEN_REUSE_DETECTED`).
3. **HATEOAS na consulta do QR Code:** `GET /api/v1/veiculos/{veiculoId}` devolve o estado operacional resumido (sem expor dados pessoais de terceiros) e `_links` contendo apenas as ações válidas no momento (`registrar-saida` OU `registrar-chegada`, além de `registrar-abastecimento` e `registrar-pedagio`).
4. **Refresh Token Rotation:** `POST /api/v1/auth/refresh` invalida o token anterior no Redis, emite novo par e revoga toda a família da sessão caso detecte reuso suspeito.
5. **Auditoria paginada + exportação CSV:** `ROLE_GESTAO_FROTA` dispõe de consulta paginada em JSON (`GET /api/v1/gestao/auditoria/eventos`) e exportação direta em `text/csv` (`GET /api/v1/gestao/auditoria/eventos/export`) para conferência com a fatura do cartão corporativo.

## Política de evolução: Breaking vs. Non-Breaking Changes

| Tipo de mudança | Exemplos | Ação exigida |
| :--- | :--- | :--- |
| **Non-breaking (compatível)** | Adicionar campo opcional em resposta, novo endpoint, novo valor em filtro opcional, novo link HATEOAS opcional. | Pode entrar em `/api/v1/` após validação de diff no CI. |
| **Breaking (incompatível)** | Remover ou renomear campo, tornar campo opcional obrigatório em request, alterar tipo de dado, mudar `errorCode` existente ou alterar semântica de status HTTP. | Proibido em `/api/v1/`. Exige novo prefixo (`/api/v2/`) ou período explícito de deprecação. |

## Como o contrato destrava paralelismo

Com `docs/cdd/openapi.yaml` versionado antes da primeira linha de código:

- **Backend** pode implementar controllers, DTOs e testes de contrato contra o schema sem esperar telas prontas.
- **Frontend** pode gerar tipos TypeScript e subir um *mock server* determinístico direto do OpenAPI para construir o fluxo mobile-first em paralelo.
- **Agentes de IA** recebem um contorno rígido e verificável: qualquer campo inventado ou status HTTP fora do contrato falha automaticamente na validação.
