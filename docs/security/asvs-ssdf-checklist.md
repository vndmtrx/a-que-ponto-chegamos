# Checklist OWASP ASVS (L1/L2/L3) e Mapeamento NIST SSDF (SP 800-218)

## 1. Calibração de Alvo no OWASP ASVS

O ledger de frota lida com dados corporativos de condutores, trilha de auditoria imutável e controle de ativos públicos/empresariais. Seu nível alvo natural é **OWASP ASVS Nível 2 (L2)**, usando **L1** como piso mínimo imediato e reservando **L3** apenas para sistemas de infraestrutura crítica ou alta criticidade financeira.

| Domínio ASVS | Nível | Requisito Resumido | Situação Atual (`cap-09-devops`) | Gap / Ação Recomendada |
| :--- | :---: | :--- | :--- | :--- |
| **V2 Autenticação** | L1/L2 | Sem credenciais padrão ou stubs ativos em produção; proteção contra força bruta. | **Falha** (`StubLdapAuthAdapter` ativo em `prod`; sem rate limit). | Restringir stub com `@Profile("!prod")`; integrar LDAP/OIDC real; adicionar rate limit (`429`). |
| **V3 Gestão de Sessão** | L2 | Logout invalida efetivamente a sessão; tokens não expostos em armazenamento inseguro. | **Parcial** (refresh revogado no Redis, mas `accessToken` JWT segue válido por até 15 min; tokens em `localStorage`). | Adicionar revogação por `jti` ou padrão BFF com cookie `HttpOnly; Secure; SameSite=Strict`. |
| **V4 Controle de Acesso** | L1/L2 | Autorização centralizada no servidor; prevenção de BOLA/IDOR. | **Parcial** (RBAC bloqueia `/gestao/**` com `403`, mas `/condutores` lista todos para `ROLE_SERVIDOR`). | Aplicar verificação de posse/escopo de condutor e setor nas rotas operacionais. |
| **V5 Validação e Saída** | L1/L2 | Validação de entrada e neutralização de saídas especiais (CSV, HTML). | **Parcial** (Bean Validation ativa, mas exportação CSV sem neutralização de fórmulas). | Escapar células iniciadas por `=`, `+`, `-`, `@` no exportador CSV. |
| **V7 Logs e Erros** | L2 | Sem stack traces em `prod`; correlação de eventos de auditoria. | **Atendido (E1)** (`application-prod.yaml` suprime detalhes + `X-Correlation-Id` sanitizado). | Manter cobertura e adicionar alertas de falha de login repetida. |
| **V9 Comunicação (TLS)** | L2 | TLS em trânsito na borda e entre serviços sensíveis. | **Pendente** (HTTP simples na borda local `:5173` e rede interna). | Terminar TLS no proxy reverso + HSTS em produção real. |
| **V14 Configuração e Borda** | L1/L2 | Headers de segurança (`CSP`, `X-Frame-Options`, `nosniff`), sem vazamento de versão/topologia, sem portas de banco expostas. | **Falha** (ZAP reportou 9 avisos; `X-Upstream` exposto; Redis/Postgres/RabbitMQ publicados no host; fallbacks no Compose). | Hardening do `nginx.conf`, remover fallbacks de segredos no Compose, fechar portas internas e ativar senha no Redis. |

---

## 2. Mapeamento no NIST SSDF (SP 800-218) e AI-DLC

O **NIST SSDF** organiza práticas de segurança ao longo de todo o ciclo de vida em quatro grupos, conectando-se diretamente às fases do AI-DLC:

| Grupo NIST SSDF | Práticas-Chave | Fase no AI-DLC | Estado no Laboratório (`cap-10-seguranca`) |
| :--- | :--- | :--- | :--- |
| **PO (Prepare the Organization)** | `PO.1` Definir requisitos de segurança; `PO.3` Implementar cadeia de ferramentas de verificação. | **Inception / Transversal** | Requisitos de segurança agora formalizados em `docs/security/` (DFD, STRIDE, ASVS). |
| **PS (Protect the Software)** | `PS.1` Proteger código e artefatos; `PS.3` Verificar integridade de pacotes. | **Construction / Operations** | Tags Git anotadas por capítulo; falta assinatura de imagens (Cosign) e remoção de portas/segredos fallback. |
| **PW (Produce Well-Secured Software)** | `PW.1` Projetar para atender requisitos de segurança (Threat Modeling); `PW.4` Reutilizar componentes seguros (`npm audit`); `PW.7` Revisar código; `PW.8` Testar código executável (DAST/Casos de Abuso). | **Inception -> Construction** | Threat Modeling e DAST (`zap-baseline.py`) executados; `npm audit --omit=dev` com `0 vulnerabilities`; Casos de Abuso (`CA01`–`CA05`) prontos para virar testes automatizados. |
| **RV (Respond to Vulnerabilities)** | `RV.1` Identificar e confirmar vulnerabilidades continuamente; `RV.2` Avaliar, priorizar e remediar. | **Operations** | Auditoria direta documentada com evidências reproduzíveis e priorização `P × I` em `docs/security/matriz-stride.md`. |
