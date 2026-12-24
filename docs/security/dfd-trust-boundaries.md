# DFD e Fronteiras de Confiança (Trust Boundaries)

Este documento descreve o **Diagrama de Fluxo de Dados (DFD)** e as **Fronteiras de Confiança (*Trust Boundaries*)** do laboratório `vndmtrx/a-que-ponto-chegamos` na topologia de produção empacotada em `cap-09-devops` (`docker-compose.yml --profile full`).

## Topologia e Fluxos de Dados

```mermaid
flowchart TB
    subgraph TB0["Fronteira 0: Cliente Não Confiável (Internet / Rede Corporativa)"]
        Browser["Browser / Mobile SPA\n(Vue 3 + localStorage JWT)"]
    end

    subgraph TB1["Fronteira 1: Borda HTTP (Nginx :5173 -> :80)"]
        Nginx["Nginx 1.27.5\n(Proxy Reverso + SPA Estático)"]
    end

    subgraph TB2["Fronteira 2: Rede Interna Docker (Aplicação Stateless)"]
        BE1["backend-1\n(Spring Boot 4.2.1 :8080)"]
        BE2["backend-2\n(Spring Boot 4.2.1 :8080)"]
    end

    subgraph TB3["Fronteira 3: Camada de Dados, Estado e Mensageria"]
        PG[("PostgreSQL 16\n(ledger_eventos append-only)")]
        Redis[("Redis 7\n(refresh:token:*, idempotência)")]
        RMQ[("RabbitMQ 3.13\n(notificações assíncronas)")]
        SMTP["SMTP / Mailpit\n(e-mails de auditoria)"]
    end

    Browser -->|"HTTP :5173 (JSON + Bearer JWT)"| Nginx
    Nginx -->|"HTTP interno :8080 (X-Upstream)"| BE1
    Nginx -->|"HTTP interno :8080 (X-Upstream)"| BE2
    BE1 -->|"JDBC :5432"| PG
    BE2 -->|"JDBC :5432"| PG
    BE1 -->|"RESP :6379 (sem senha)"| Redis
    BE2 -->|"RESP :6379 (sem senha)"| Redis
    BE1 -->|"AMQP :5672"| RMQ
    BE2 -->|"AMQP :5672"| RMQ
    BE1 -->|"SMTP :1025"| SMTP
    BE2 -->|"SMTP :1025"| SMTP

    style TB0 stroke:#d97706,stroke-width:3px
    style TB1 stroke:#2563eb,stroke-width:3px
    style TB2 stroke:#16a34a,stroke-width:3px
    style TB3 stroke:#dc2626,stroke-width:3px
```

## Inventário das Fronteiras de Confiança

| Fronteira | Origem -> Destino | Protocolo / Porta | O que muda na confiança |
| :--- | :--- | :--- | :--- |
| **TB0 -> TB1** | Browser/Mobile -> Nginx | HTTP `:5173` (sem TLS local) | Entrada de dados controlados pelo usuário final; exige autenticação, cabeçalhos de segurança e proteção contra XSS/clickjacking. |
| **TB1 -> TB2** | Nginx -> `backend-1` / `backend-2` | HTTP `:8080` (rede Docker) | Balanceamento de carga; cabeçalhos internos (`X-Upstream`) não devem vazar de volta para TB0. |
| **TB2 -> TB3 (PostgreSQL)** | Backends -> PostgreSQL | JDBC `:5432` | Persistência do ledger imutável (`ledger_eventos`); porta `:5432` hoje publicada no host sem restrição a `127.0.0.1`. |
| **TB2 -> TB3 (Redis)** | Backends -> Redis | RESP `:6379` | Armazenamento de sessões (`refresh:token:*`) e idempotência; hoje **sem autenticação** e exposto no host `:6379`. |
| **TB2 -> TB3 (RabbitMQ / SMTP)** | Backends -> RabbitMQ / Mailpit | AMQP `:5672` / SMTP `:1025` | Filas de notificação de auditoria; RabbitMQ expõe `:5672` e `:15672` no host com fallback `frota_secret`. |

## Ativos Críticos Protegidos

1. **Integridade do Ledger (`ledger_eventos`):** Trilha imutável de saídas, chegadas, abastecimentos e retificações.
2. **Credenciais e Sessões (`accessToken` JWT + `refresh:token:*` no Redis):** Definem quem pode registrar eventos ou atuar como `ROLE_GESTAO_FROTA`.
3. **Dados de Condutores e Veículos:** Identificadores, status de CNH, histórico de deslocamentos e relatórios exportados em CSV.
4. **Disponibilidade do Registro Operacional:** Servidores precisam registrar saídas/chegadas sem bloqueio indevido por falha de componentes auxiliares ou abuso de requisições.
