# Relatório de Auditoria Direta (`cap-10-seguranca`)

Este relatório registra os testes de segurança executados diretamente sobre o snapshot `cap-09-devops` do repositório `vndmtrx/a-que-ponto-chegamos`, **sem nenhuma alteração no código de produção**.

---

## 1. Testes Estáticos (Offline)

### 1.1 Auditoria do Docker Compose Efetivo
**Comando:**
```bash
docker compose --profile full config
```
**Achados reais:**
- Mesmo com `SPRING_PROFILES_ACTIVE: prod`, o arquivo `docker-compose.yml` injeta valores fallback quando `.env` não define as variáveis:
  - `DB_PASSWORD: frota_secret`
  - `RABBITMQ_PASSWORD: frota_secret`
  - `JWT_SECRET: a-que-ponto-chegamos-dev-secret-key-min-32-bytes-long-2026`
- Na prática, esses fallbacks contornam a proteção *fail-fast* configurada em `application-prod.yaml`.
- Os serviços internos `postgres` (`5432`), `redis` (`6379`) e `rabbitmq` (`5672`, `15672`) são publicados sem restrição a `127.0.0.1` (diferente do `mailpit`, que vincula apenas `127.0.0.1`).

### 1.2 Inspeção do Bundle de Produção do Frontend
**Alvo:** `frontend/dist/assets/index-B7LH0OaU.js`
**Achados reais:**
- O bundle compilado contém os atalhos e credenciais de demonstração em texto claro:
  - `"Atalhos de Demonstração (1 toque)"`
  - `function v(g){n.value=g,s.value="senha123",p(g,"senha123")}`
  - `usuario:"condutor.ok"`, `usuario:"gestao.frota"`

### 1.3 SCA de Dependências de Produção (Frontend)
**Comando:**
```bash
npm audit --omit=dev
```
**Resultado real:** `found 0 vulnerabilities` (controle positivo).

---

## 2. Testes Dinâmicos contra `make prod-up`

Ambiente subido com `.env` temporário (`SPRING_PROFILES_ACTIVE=prod`) e encerrado ao fim da coleta (`make prod-down && rm -f .env`).

### 2.1 Cabeçalhos HTTP e Vazamento de Topologia
- **`GET http://localhost:5173/` (`200 OK`):**
  - `Server: nginx/1.27.5` (expõe versão exata)
  - `Content-Security-Policy`: `<AUSENTE>`
  - `X-Frame-Options`: `<AUSENTE>`
  - `X-Content-Type-Options`: `<AUSENTE>`
  - `Referrer-Policy`: `<AUSENTE>`
  - `Permissions-Policy`: `<AUSENTE>`
  - `Strict-Transport-Security`: `<AUSENTE>`
- **`POST http://localhost:5173/api/v1/auth/login` (`200 OK`):**
  - `X-Upstream: 172.20.0.6:8080` (expõe IP interno do container backend)
  - `X-Correlation-Id: 42b6cf94-e1d9-46f4-98cb-ed54ccd31b0a` (controle positivo de observabilidade)

### 2.2 Prova do `StubLdapAuthAdapter` Ativo em `prod`
- `POST http://localhost:5173/api/v1/auth/login` com `{"usuario":"condutor.ok","senha":"senha123"}` retornou **`200 OK`** com `accessToken`, `refreshToken` e `papeis: ["ROLE_SERVIDOR"]`, comprovando que o adaptador stub permanece ativo no perfil `prod`.

### 2.3 Ciclo de Vida do JWT após Logout
1. `GET /api/v1/condutores` com `Authorization: Bearer <accessToken>` -> **`200 OK`**
2. `POST /api/v1/auth/logout` com `{"refreshToken":"..."}` -> **`204 No Content`**
3. `GET /api/v1/condutores` imediatamente após o logout, com o **mesmo `accessToken`** -> **`200 OK`** (o JWT permanece aceito até expirar em 15 minutos).

### 2.4 RBAC Positivo vs. Superfície BOLA
- `GET /api/v1/gestao/auditoria/eventos` como `condutor.ok` (`ROLE_SERVIDOR`) -> **`403 Forbidden`** (RBAC funcionando na rota administrativa).
- `GET /api/v1/condutores` como `condutor.ok` (`ROLE_SERVIDOR`) -> **`200 OK`** (retorna a lista de condutores cadastrados, ampliando a superfície para enumeração e testes de BOLA).

### 2.5 Probe no Redis Sem Senha (`127.0.0.1:6379`)
- Conexão TCP direta em `127.0.0.1:6379` sem `AUTH`:
  - `KEYS refresh:token:*` retornou chaves ativas (`refresh:token:Rg_qv5005tj4PCLG7t9ji9UcnzssDVUjqRtbR_ukdZo`).
  - `GET refresh:token:...` retornou o JSON completo da sessão em texto claro:
    ```json
    {"familyId":"6777d56f-7940-4989-8f90-cf5a2dc60f42","autorId":"11111111-1111-4111-8111-111111111101","condutorId":"22222222-2222-4222-8222-222222222201","usuario":"condutor.ok","nome":"Maria Silva","email":"condutor.ok@frota.local","papeis":["ROLE_SERVIDOR"],"used":false}
    ```

---

## 3. DAST Automatizado (OWASP ZAP Baseline)

**Comando:**
```bash
docker run --rm --network host -t ghcr.io/zaproxy/zaproxy:stable \
  zap-baseline.py -t http://localhost:5173
```
**Resumo real:** `FAIL-NEW: 0 | WARN-NEW: 9 | PASS: 59`

| Regra ZAP | Alerta | Ocorrências |
| :--- | :--- | :---: |
| `[10020]` | Missing Anti-clickjacking Header (`X-Frame-Options`) | 1 |
| `[10021]` | `X-Content-Type-Options` Header Missing | 5 |
| `[10036]` | Server Leaks Version Information via `Server` Header (`nginx/1.27.5`) | 5 |
| `[10038]` | Content Security Policy (`CSP`) Header Not Set | 3 |
| `[10049]` | Storable and Cacheable Content | 5 |
| `[10063]` | `Permissions-Policy` Header Not Set | 4 |
| `[10109]` | Modern Web Application (fallback SPA retornando `200 OK` até em `/robots.txt` e `/sitemap.xml`) | 3 |
| `[20020]` | `nginx` Version with Known Vulnerabilities | 1 |
| `[90004]` | `Cross-Origin-Embedder-Policy` Header Missing or Invalid | 10 |

### Leitura Crítica do Resultado
O ZAP Baseline entregou **9 avisos úteis de borda HTTP em segundos**, incluindo uma versão de Nginx com vulnerabilidades conhecidas (`[20020]`), mas **não enxergou os achados críticos de arquitetura e lógica** (`StubLdapAuthAdapter` em `prod`, Redis sem senha, JWT válido pós-logout e fallbacks de segredos no Compose). Scanner automatizado complementa, nunca substitui, a modelagem de ameaças.
