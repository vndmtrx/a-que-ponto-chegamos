.PHONY: help infra-up infra-down run-dev run-prod prod-up prod-down build test verify clean

help: ## Exibe os comandos disponíveis
	@echo "Comandos disponíveis no a-que-ponto-chegamos:"
	@echo "  make infra-up   - Sobe PostgreSQL, Redis, RabbitMQ e Mailpit via Docker Compose"
	@echo "  make infra-down - Para e remove os containers de infraestrutura"
	@echo "  make run-dev    - Sobe a infraestrutura e inicia o backend Spring Boot em modo dev"
	@echo "  make run-prod   - Inicia o backend Spring Boot com o perfil prod (exige variáveis de ambiente)"
	@echo "  make prod-up    - Compila e sobe todo o stack empacotado (infra + backend + frontend Nginx)"
	@echo "  make prod-down  - Encerra todos os containers do stack completo"
	@echo "  make build      - Empacota o JAR do backend e gera o bundle estático do frontend"
	@echo "  make test       - Executa os testes automatizados do backend (unitários, integração e BDD)"
	@echo "  make verify     - Executa a verificação completa do Harness (./scripts/verify-harness.sh)"
	@echo "  make clean      - Limpa artefatos de build (backend/target e frontend/dist)"

infra-up: ## Sobe apenas a infraestrutura de apoio
	docker compose up -d

infra-down: ## Encerra a infraestrutura de apoio
	docker compose down

run-dev: infra-up ## Inicia o backend localmente em modo dev
	cd backend && ./mvnw spring-boot:run

run-prod: ## Inicia o backend localmente com perfil prod (exige .env / variáveis exportadas)
	cd backend && ./mvnw spring-boot:run -Dspring-boot.run.profiles=prod

prod-up: ## Sobe todo o stack empacotado em containers (profile full)
	@test -f .env || (echo "ERRO: arquivo .env não encontrado. Execute: cp .env.prod.example .env e preencha os segredos." && exit 1)
	docker compose --profile full up -d --build

prod-down: ## Encerra todos os containers do stack completo
	docker compose --profile full down

build: ## Empacota o JAR do backend e o bundle estático do frontend
	cd backend && ./mvnw -B clean package -DskipTests
	cd frontend && npm ci && npm run build

test: ## Executa a suíte de testes do backend
	cd backend && ./mvnw test

verify: ## Executa o Harness completo
	./scripts/verify-harness.sh

clean: ## Limpa artefatos de compilação
	cd backend && ./mvnw clean
	rm -rf frontend/dist
