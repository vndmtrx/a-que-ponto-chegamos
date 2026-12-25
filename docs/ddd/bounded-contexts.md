# Contextos Delimitados (Bounded Contexts)

O sistema `a-que-ponto-chegamos` separa responsabilidades em quatro Contextos Delimitados para evitar que detalhes de infraestrutura (como diretórios LDAP ou consultas analíticas de auditoria) contaminem as regras do Livro de Bordo.

## 1. Livro de Bordo (Core Domain)

- **Responsabilidade:** Garantir a integridade cronológica e imutável dos eventos de cada Veículo (`SaidaRegistrada`, `ChegadaRegistrada`, `AbastecimentoRegistrado`, `PedagioRegistrado`, `EventoRetificado` e `DivergenciaHodometroDetectada`), aplicar fechamento automático educativo e detectar divergências de hodômetro sem travar a operação de campo.
- **Por que é Core:** É aqui que moram as invariantes e a governança que substituem a confiança frágil da prancheta de papel.

## 2. Identidade e Acesso (Generic Subdomain)

- **Responsabilidade:** Autenticar o **Autor do Lançamento** contra o diretório corporativo (LDAP) e verificar se o usuário pertence ao perfil **Setor de Gestão da Frota** quando aplicável.
- **Fronteira (ACL):** O Livro de Bordo nunca fala LDAP diretamente. Uma **Camada Anticorrupção (Anti-Corruption Layer)** traduz o retorno do diretório externo para um Objeto de Valor `IdentidadeAutor`, permitindo testar o núcleo sem servidor LDAP ativo.

## 3. Cadastro de Frota e Condutores (Supporting Subdomain)

- **Responsabilidade:** Manter o catálogo de veículos ativos, placas, vínculo ao **Setor**, mapeamento do QR Code físico para `veiculo_id` e a lista de **Condutores Habilitados** a dirigir.
- **Fronteira:** Fornece leitura de referência para o Livro de Bordo validar se o QR Code pertence a um veículo ativo e se o condutor indicado está habilitado.

## 4. Auditoria, Prestação de Contas e Notificações (Supporting Subdomain)

- **Responsabilidade:** Consolidar extratos imutáveis do Livro de Bordo para conferência de abastecimentos e pedágios contra cupons físicos e cartão corporativo; reagir a eventos de domínio (`ChegadaRegistrada` automática e `DivergenciaHodometroDetectada`) para enviar orientações educativas ou chamados de justificativa ao condutor anterior e ao **Setor de Gestão da Frota**.
- **Fronteira:** Consome eventos do Livro de Bordo em modo somente leitura (Published Language / Read Model). Nunca muta o Livro de Bordo diretamente; correções entram sempre como novos comandos de `Retificacao` autorizados pelo Setor de Gestão da Frota.
