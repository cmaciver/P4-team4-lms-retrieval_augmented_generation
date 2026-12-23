ENV ?= dev
DOCKER = infrastructure/docker
COMPOSE = docker compose --project-directory $(DOCKER) -f $(DOCKER)/docker-compose.yml
OBSERVABILITY = -f $(DOCKER)/docker-compose.observability.yml -f $(DOCKER)/docker-compose.elk.yml
FILES_dev =
FILES_stage = -f $(DOCKER)/docker-compose.stage.yml
FILES_prod-like = -f $(DOCKER)/docker-compose.stage.yml -f $(DOCKER)/docker-compose.prod.yml

.PHONY: demo demo-clear up up-all down logs secrets certs test test-api test-e2e test-ui load stress

up: $(if $(filter dev,$(ENV)),,secrets certs)
	$(COMPOSE) $(FILES_$(ENV)) up -d --build

up-all: $(if $(filter dev,$(ENV)),,secrets certs)
	$(COMPOSE) $(FILES_$(ENV)) $(OBSERVABILITY) up -d --build

down:
	$(COMPOSE) $(FILES_$(ENV)) $(OBSERVABILITY) down

demo:
	demo/demo.sh start

demo-clear:
	demo/demo.sh clear

secrets:
	mkdir -p $(DOCKER)/secrets
	. $(DOCKER)/.env && printf '%s' "$$JWT_SECRET" > $(DOCKER)/secrets/jwt_secret && printf '%s' "$$MYSQL_ROOT_PASSWORD" > $(DOCKER)/secrets/mysql_root_password

certs:
	test -f $(DOCKER)/tls/certs/lms.crt || $(DOCKER)/tls/make-cert.sh

logs:
	$(COMPOSE) logs -f --tail=100

test:
	for pom in services/*/pom.xml platform/*/pom.xml; do (cd $$(dirname $$pom) && mvn -B -q verify) || exit 1; done

test-api:
	tests/api/smoke.sh

test-e2e:
	cd tests/e2e && npm ci && npx playwright test --project=api

test-ui:
	cd tests/e2e && npm ci && npx playwright test --project=ui

load:
	k6 run tests/perf/load.js

stress:
	k6 run tests/perf/stress.js
