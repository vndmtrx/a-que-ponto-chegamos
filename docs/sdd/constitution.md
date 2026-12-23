# Constituição do Projeto — `a-que-ponto-chegamos`

Este documento define os princípios inegociáveis do projeto `a-que-ponto-chegamos`. Nenhuma especificação (`spec.md`), plano técnico (`plan.md`), tarefa (`tasks.md`) ou código gerado por humanos ou agentes de IA pode violar estas cláusulas sem alteração explícita e versionada deste arquivo.

## Artigo 1 — O Livro de Bordo é um Ledger Imutável (`append-only`)

- Eventos de movimentação (`SaidaRegistrada`, `ChegadaRegistrada`, `AbastecimentoRegistrado`, `PedagioRegistrado`, `DivergenciaHodometroDetectada`, `EventoRetificado`) **nunca** são apagados (`DELETE`) nem sobrescritos (`UPDATE`) na tabela de eventos.
- Toda correção de erro humano gera um novo evento `EventoRetificado` que referencia o evento original, preservando integralmente o histórico para auditoria.

## Artigo 2 — Separação entre Autor do Lançamento e Condutor Habilitado

- `AutorLancamento` (usuário autenticado via LDAP) e `CondutorHabilitado` (pessoa habilitada a dirigir o veículo) são conceitos distintos.
- Um passageiro autenticado pode registrar eventos em nome do condutor para não obrigar quem dirige a operar o celular. O ledger registra ambos os papéis de forma rastreável.

## Artigo 3 — Operação Não-Bloqueante com Correção Educativa

- Falhas do condutor anterior (esquecer de fechar uma viagem ou digitar um hodômetro maior por engano) **nunca** podem impedir o condutor atual de retirar o veículo e registrar sua viagem.
- O sistema trata anomalias com fechamento automático (`AUTOMATICA_POR_NOVA_SAIDA`) ou emissão de `DivergenciaHodometroDetectada`, disparando notificações educativas assíncronas sem punição automática e sem expor o erro do colega na tela de quem está pegando o carro.

## Artigo 4 — Governança Exclusiva de Retificação

- Condutores e autores comuns **nunca** editam nem retificam lançamentos já confirmados.
- Apenas usuários com perfil `Setor de Gestão da Frota` (`ROLE_GESTAO_FROTA`) podem emitir `EventoRetificado`, sempre mediante justificativa obrigatória.
- Para reduzir erros de digitação na origem, todo lançamento móvel passa por duas telas: preenchimento e confirmação explícita.

## Artigo 5 — Telemetria de Auditoria é Passiva na v1

- Coordenadas GPS (`CAPTURADA`, `INDISPONIVEL`, `NEGADA`) e `accuracy` são coletadas exclusivamente como evidência passiva de auditoria.
- A ausência ou negação de GPS **jamais** bloqueia um lançamento.
- O carimbo de data/hora oficial de todo evento é sempre gerado pelo relógio do servidor (`UTC`), nunca confiado ao relógio do celular.

## Artigo 6 — Arquitetura Stateless e Idempotente

- A aplicação backend não mantém estado de sessão em memória local da instância, permitindo escalar horizontalmente com múltiplas instâncias magras.
- Todo comando de escrita no ledger exige `Idempotency-Key` para suportar retentativas seguras em conexões móveis instáveis sem duplicar registros.

## Artigo 7 — Isolamento de Dependências Externas

- A autenticação corporativa (LDAP) e o despacho de notificações (SMTP/mensageria) devem ficar isolados atrás de portas/adaptadores claros, com dublês verificáveis em desenvolvimento e testes automatizados.
- O núcleo de domínio não depende de detalhes de framework web, driver de banco ou protocolo LDAP.

## Artigo 8 — Especificação Antes de Código

- Nenhuma funcionalidade entra em produção sem estar rastreável em `docs/ddd/` e `docs/sdd/`.
- Código que contradiga uma invariante do domínio ou uma cláusula desta Constituição deve ser rejeitado na revisão, independentemente de ter sido escrito por humano ou por agente de IA.
