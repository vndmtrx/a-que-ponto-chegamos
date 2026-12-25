# Matriz STRIDE, Riscos e Casos de Abuso

Aplicação da metodologia **STRIDE** sobre o DFD de `docs/security/dfd-trust-boundaries.md`, seguida de priorização por risco (`Probabilidade 1-4 × Impacto 1-4`) e tradução em **Casos de Abuso** verificáveis.

## Matriz STRIDE Aplicada ao Ledger de Frota

| ID | Vetor STRIDE | Fronteira / Componente | Ameaça Concreta no Laboratório | P | I | Score (`P×I`) | Status Observado na Auditoria |
| :--- | :--- | :--- | :--- | :---: | :---: | :---: | :--- |
| **T01** | **S**poofing | TB0 -> TB2 (`StubLdapAuthAdapter`) | Autenticação com credenciais fixas de demonstração (`condutor.ok` / `senha123`) ativa mesmo com `SPRING_PROFILES_ACTIVE=prod`. | 4 | 4 | **16 (Crítico)** | **Confirmado** (`200 OK` em `prod`). |
| **T02** | **T**ampering / **E**levation | TB3 (Redis `:6379`) | Acesso direto ao Redis sem senha permite ler `refresh:token:*` e adulterar o JSON de sessão (ex.: injetar `ROLE_GESTAO_FROTA`). | 3 | 4 | **12 (Crítico)** | **Leitura confirmada** (`KEYS` e `GET` sem auth); adulteração do JSON inferida, não testada. |
| **T03** | **S**poofing / **R**epudiation | TB2 (`JwtTokenService` / `/logout`) | Após `POST /api/v1/auth/logout`, o `accessToken` JWT continua aceito por até 15 minutos por ausência de revogação (`jti`/denylist). | 3 | 3 | **9 (Alto)** | **Confirmado** (`200 OK` após `204` no logout). |
| **T04** | **E**levation of Privilege (BOLA) | TB2 (`/api/v1/condutores`, `/saidas`, `/chegadas`) | Usuário `ROLE_SERVIDOR` enumera todos os condutores via `GET /api/v1/condutores` e pode operar sobre recursos de terceiros sem validação estrita de posse/setor. | 3 | 3 | **9 (Alto)** | **Enumeração confirmada** (`200 OK` em `/condutores`; `/gestao/**` bloqueou `403`); operar em nome de terceiros não foi testado. |
| **T05** | **I**nformation Disclosure | TB1 (`frontend/dist/assets/*.js`) | `VITE_DEMO_SHORTCUTS` compilado no bundle de produção expõe usuários e senha de demonstração (`senha123`) no código cliente. | 4 | 2 | **8 (Médio-Alto)** | **Confirmado** no bundle `index-B7LH0OaU.js`. |
| **T06** | **I**nformation Disclosure | TB1 (Nginx `:5173`) | Cabeçalhos `Server: nginx/1.27.5` e `X-Upstream: 172.20.0.6:8080` vazam versão do servidor (com alertas de vulnerabilidades conhecidas no ZAP) e IP interno de containers. | 4 | 2 | **8 (Médio-Alto)** | **Confirmado** (`curl` + ZAP `[10036]`, `[20020]`). |
| **T07** | **T**ampering / XSS / Clickjacking | TB1 (Nginx `:5173`) | Ausência de `Content-Security-Policy`, `X-Frame-Options`, `X-Content-Type-Options`, `Permissions-Policy` e `COEP` no SPA estático. | 3 | 3 | **9 (Alto)** | **Confirmado** (ZAP `[10020]`, `[10021]`, `[10038]`, `[10063]`, `[90004]`). |
| **T08** | **I**nformation Disclosure / Config | TB2/TB3 (`docker-compose.yml`) | Fallbacks de segredos (`:-frota_secret`, `:-a-que-ponto-chegamos-dev-secret...`) no Compose anulam o *fail-fast* do `application-prod.yaml` se variáveis não forem definidas. | 3 | 4 | **12 (Crítico)** | **Confirmado** via `docker compose --profile full config`. |
| **T09** | **D**enial of Service | TB1/TB2 (`/api/v1/auth/login`) | Ausência de *rate limiting* no login permite força bruta e esgotamento de recursos sem resposta `429 Too Many Requests`. | 3 | 2 | **6 (Médio)** | **Mapeado** (sem `limit_req` / `Bucket4j`). |
| **T10** | **T**ampering (CSV Injection) | TB2 (`/api/v1/gestao/auditoria/eventos/export`) | Exportação CSV sem neutralização de prefixos de fórmula (`=`, `+`, `-`, `@`) pode executar fórmulas ao abrir em planilhas. | 2 | 3 | **6 (Médio)** | **Mapeado** em inspeção arquitetural. |

## Casos de Abuso ("BDD Negativo")

Cada ameaça prioritária se converte em um cenário negativo objetivo para futura automação em suíte de testes de segurança:

- **CA01 (T01):** Dado o backend em perfil `prod`, quando um cliente envia `POST /api/v1/auth/login` com credenciais do stub (`condutor.ok` / `senha123`), então o serviço deve rejeitar com `401 Unauthorized` (adaptador stub desabilitado via `@Profile("!prod")`).
- **CA02 (T02):** Dado o serviço Redis em produção, quando um cliente tenta executar `KEYS *` ou `GET` sem autenticação (`AUTH`), então o Redis deve recusar com `NOAUTH Authentication required` e não expor a porta `6379` fora da rede interna Docker.
- **CA03 (T03):** Dado um usuário autenticado que invoca `POST /api/v1/auth/logout`, quando o mesmo `accessToken` é reutilizado em `GET /api/v1/condutores`, então a API deve responder `401 Unauthorized`.
- **CA04 (T04):** Dado um usuário com `ROLE_SERVIDOR`, quando tenta listar todos os condutores ou registrar saída em nome de outro `condutorHabilitadoId`, então a API deve negar com `403 Forbidden`.
- **CA05 (T05/T06/T07):** Dado o build de produção do frontend servido pelo Nginx, quando o cliente requisita `GET /` ou `/assets/*.js`, então o bundle não deve conter `senha123`/`Atalhos de Demonstração`, `Server` não deve expor versão, `X-Upstream` não deve existir e `CSP`, `X-Frame-Options` e `X-Content-Type-Options: nosniff` devem estar presentes.
