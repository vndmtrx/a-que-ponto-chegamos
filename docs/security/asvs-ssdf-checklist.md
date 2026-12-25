# Checklist OWASP ASVS 5.0 (L1/L2/L3) e Mapeamento NIST SSDF (SP 800-218)

## 1. Calibração de Alvo no OWASP ASVS 5.0

O ledger de frota lida com dados corporativos de condutores, trilha de auditoria imutável e controle de ativos públicos/empresariais. Seu nível alvo natural é **OWASP ASVS Nível 2 (L2)**, usando **L1** como piso mínimo imediato e reservando **L3** apenas para sistemas de infraestrutura crítica ou alta criticidade financeira.

| Capítulo ASVS 5.0 | Nível | Requisito Resumido | Situação Atual (`cap-09-devops`) | Gap / Ação Recomendada |
| :--- | :---: | :--- | :--- | :--- |
| **V1 Encoding and Sanitization / V2 Validation and Business Logic** | L1/L2 | Validação de entrada e neutralização/sanitização de saídas especiais (CSV, HTML) e regras de negócio. | **Parcial** (Bean Validation ativa, mas exportação CSV sem neutralização de fórmulas). | Escapar células iniciadas por `=`, `+`, `-`, `@` no exportador CSV. |
| **V3 Web Frontend Security** | L1/L2 | Cabeçalhos de segurança (`CSP`, `X-Frame-Options`, `nosniff`, `Permissions-Policy`, `COEP`), proteção contra armazenamento inseguro de tokens no cliente e ausência de credenciais de demo no bundle. | **Falha** (ZAP reportou 9 avisos; bundle de produção contém `senha123` e atalhos de demo; tokens em `localStorage`). | Hardening do `nginx.conf`, desativar `VITE_DEMO_SHORTCUTS` no build de `prod` e migrar sessão para cookie `HttpOnly; Secure; SameSite=Strict` via BFF. |
| **V6 Authentication** | L1/L2 | Sem credenciais padrão ou stubs ativos em produção; proteção contra força bruta. | **Falha** (`StubLdapAuthAdapter` ativo em `prod`; sem rate limit no login). | Restringir stub com `@Profile("!prod")`; integrar LDAP/OIDC real; adicionar rate limit (`429`). |
| **V7 Session Management** | L2 | Logout invalida efetivamente a sessão e protege armazenamento de sessão no servidor. | **Parcial** (refresh revogado no Redis, mas Redis `:6379` opera sem senha e exposto no host). | Ativar `requirepass`/ACL no Redis, fechar porta `:6379` no host e vincular logout ao ciclo completo da sessão. |
| **V8 Authorization** | L1/L2 | Autorização centralizada no servidor; prevenção de BOLA/IDOR e menor privilégio. | **Parcial** (RBAC bloqueia `/gestao/**` com `403`, mas `/condutores` lista todos para `ROLE_SERVIDOR`). | Aplicar verificação de posse/escopo de condutor e setor nas rotas operacionais. |
| **V9 Self-contained Tokens** | L2 | Validação estrita e revogação/ciclo de vida curto para tokens autocontidos (JWT). | **Parcial** (`accessToken` JWT continua aceito por até 15 min após `POST /logout`). | Implementar denylist por `jti` no Redis ou adotar padrão BFF evitando JWT de longo alcance no navegador. |
| **V12 Secure Communication** | L2 | TLS em trânsito na borda e entre serviços sensíveis. | **Pendente** (HTTP simples na borda local `:5173` e rede interna). | Terminar TLS no proxy reverso + HSTS em produção real. |
| **V13 Configuration** | L1/L2 | Gestão segura de segredos (*fail-fast* real), sem vazamento de versão/topologia e sem portas internas expostas. | **Falha** (`Server: nginx/1.27.5` e `X-Upstream` expostos; Redis/Postgres/RabbitMQ publicados em `0.0.0.0`; fallbacks `:-frota_secret` no Compose). | Remover fallbacks de segredos no `docker-compose.yml`, restringir/fechar portas internas, ocultar `X-Upstream` e suprimir versão do Nginx (`server_tokens off`). |
| **V16 Security Logging and Error Handling** | L2 | Sem stack traces em `prod`; correlação de eventos de auditoria e logs sanitizados. | **Atendido (E1)** (`application-prod.yaml` suprime detalhes + `X-Correlation-Id` sanitizado contra log injection). | Manter cobertura e adicionar alertas de falha de login repetida. |

---

## 2. Mapeamento no NIST SSDF (SP 800-218) e AI-DLC

O **NIST SSDF** organiza práticas de segurança ao longo de todo o ciclo de vida em quatro grupos, conectando-se diretamente às fases do AI-DLC:

| Grupo NIST SSDF | Práticas-Chave | Fase no AI-DLC | Estado no Laboratório (`cap-10-seguranca`) |
| :--- | :--- | :--- | :--- |
| **PO (Prepare the Organization)** | `PO.1` Definir requisitos de segurança; `PO.3` Implementar cadeia de ferramentas de verificação. | **Inception / Transversal** | Requisitos de segurança agora formalizados em `docs/security/` (DFD, STRIDE, ASVS). |
| **PS (Protect the Software)** | `PS.1` Proteger código e artefatos; `PS.3` Verificar integridade de pacotes. | **Construction / Operations** | Tags Git anotadas por capítulo; falta assinatura de imagens (Cosign) e remoção de portas/segredos fallback. |
| **PW (Produce Well-Secured Software)** | `PW.1` Projetar para atender requisitos de segurança (Threat Modeling); `PW.4` Reutilizar componentes seguros (`npm audit`); `PW.7` Revisar código; `PW.8` Testar código executável (DAST/Casos de Abuso). | **Inception -> Construction** | Threat Modeling e DAST (`zap-baseline.py`) executados; `npm audit --omit=dev` com `0 vulnerabilities`; Casos de Abuso (`CA01`–`CA05`) prontos para virar testes automatizados. |
| **RV (Respond to Vulnerabilities)** | `RV.1` Identificar e confirmar vulnerabilidades continuamente; `RV.2` Avaliar, priorizar e remediar. | **Operations** | Auditoria direta documentada com evidências reproduzíveis e priorização `P × I` em `docs/security/matriz-stride.md`. |
