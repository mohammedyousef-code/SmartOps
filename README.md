# SmartOps

Plateforme distribuée de gestion d'incidents et de demandes de service
(microservices Spring Boot, service IA FastAPI, RabbitMQ, MySQL, Redis, React).

> État actuel : **Phase 2 — infrastructure** (MySQL, RabbitMQ, Redis). Les microservices arrivent dans les phases suivantes.

## Prérequis
- Docker Desktop (ou Docker Engine + plugin Compose v2)
- Git

## Démarrage

```bash
cp .env.example .env        # puis éditer .env et changer tous les mots de passe
docker compose up -d
docker compose ps           # attendre que les 3 services soient "healthy"
```

## Vérifications

```bash
# Les 6 bases doivent apparaître
docker compose exec mysql sh -c 'mysql -uroot -p"$MYSQL_ROOT_PASSWORD" -e "SHOW DATABASES LIKE '\''smartops%'\'';"'

# Redis
docker compose exec redis sh -c 'redis-cli --no-auth-warning -a "$REDIS_PASSWORD" ping'
```

Interface RabbitMQ : http://localhost:15672 (identifiants = `RABBITMQ_USER` / `RABBITMQ_PASSWORD` du `.env`).

## Réinitialiser

```bash
docker compose down -v      # supprime aussi les volumes (données perdues)
```

Important : le script `infrastructure/docker/mysql/init/` ne s'exécute qu'à la **première** création du volume.
Si vous changez les mots de passe dans `.env` après coup, faites `docker compose down -v` avant de relancer.

## Structure du dépôt

```
smartops/
├── frontend/                 React + TypeScript (Phase 5)
├── backend/                  api-gateway, user, ticket, intervention, notification, audit
├── ai-service/               FastAPI : classification, RAG (Phase 6)
├── infrastructure/
│   ├── docker/mysql/init/    création des 6 bases et utilisateurs
│   ├── aws/                  déploiement AWS (Phase 8)
│   └── monitoring/           Prometheus, Grafana (Phase 7)
├── documentation/            architecture et diagrammes
├── tests/                    tests d'intégration, e2e, k6
├── scripts/
├── docker-compose.yml
└── .env.example
```

## Bases de données (une par microservice)

| Base | Utilisateur | Service |
|---|---|---|
| smartops_users_db | smartops_users | user-service |
| smartops_tickets_db | smartops_tickets | ticket-service |
| smartops_interventions_db | smartops_interventions | intervention-service |
| smartops_notifications_db | smartops_notifications | notification-service |
| smartops_audit_db | smartops_audit | audit-service |
| smartops_ai_db | smartops_ai | ai-service |
