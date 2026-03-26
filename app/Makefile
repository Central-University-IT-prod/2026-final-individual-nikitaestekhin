COMPOSE_FILE := compose/dev.compose.yaml
DEV_DB_COMPOSE_FILE := compose/dev-db.compose.yaml
DETEKT_JAR := tools-cache/detekt-cli-1.23.8-all.jar
DETEKT_VERSION := 1.23.8

.PHONY: start-dev stop-dev down-dev run-dev run-db-dev down-db-dev \
        run-lint lint-main-server format-main-server \
        lint-dsl format-dsl \
        lint-events-processor format-events-processor \
        lint-feature-processor format-feature-processor \
        lint-notification format-notification \
        format-all lint-all

# ==============================================================================
# Docker / Dev Environment
# ==============================================================================

run-dev:
	docker compose -f $(COMPOSE_FILE) up -d --build

stop-dev:
	docker compose -f $(COMPOSE_FILE) stop

down-dev:
	docker compose -f $(COMPOSE_FILE) down

run-db-dev:
	docker compose -f $(DEV_DB_COMPOSE_FILE) up -d --build

down-db-dev:
	docker compose -f $(DEV_DB_COMPOSE_FILE) down

logs-admin-server:
	docker logs nikshet-prod-admin-server

logs-all:
	cd compose && docker compose -f dev.compose.yaml logs

logs-all-ft:
	cd compose && docker compose -f dev.compose.yaml logs -f --tail 0


# ==============================================================================
# Lint & Format - Main Server (Kotlin)
# ==============================================================================

# Ensure the tools directory exists and detekt JAR is downloaded
$(DETEKT_JAR):
	mkdir -p $(dir $@)
	wget -O $@ https://github.com/detekt/detekt/releases/download/v$(DETEKT_VERSION)/detekt-cli-$(DETEKT_VERSION)-all.jar

lint-main-server: $(DETEKT_JAR)
	java -jar $(DETEKT_JAR) --input main-server/src/ --config main-server/detekt.yml

format-main-server:
	cd main-server && gradle ktlintFormat

# ==============================================================================
# Lint & Format - Rust Services (dsl, events-processor, feature-processor)
# ==============================================================================

lint-dsl:
	cd dsl && cargo clippy --all-targets --all-features

format-dsl:
	cd dsl && cargo fmt

lint-events-processor:
	cd events-processor && cargo clippy --all-targets --all-features

format-events-processor:
	cd events-processor && cargo fmt

lint-feature-processor:
	cd feature-processor && cargo clippy --all-targets --all-features

format-feature-processor:
	cd feature-processor && cargo fmt

# ==============================================================================
# Lint & Format - Notification Service (Python)
# ==============================================================================

lint-notification:
	cd notification && uv run pylint app

format-notification:
	cd notification && uv run black app

# ==============================================================================
# Aggregate Commands
# ==============================================================================

format-all: format-main-server format-dsl format-events-processor format-feature-processor format-notification

lint-all: lint-main-server lint-dsl lint-events-processor lint-feature-processor lint-notification

# ==============================================================================
# Tests
# ==============================================================================

run-test-admin-local:
	cd main-server && gradle jacocoTestReport

run-test-e2e:
	cd compose && docker compose -f test.compose.yaml up --build -d
	docker logs -f nikshet-prod-tests