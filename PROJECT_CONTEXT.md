# PROJECT_CONTEXT — SmartOps

> **Dernière mise à jour : 2026-11-20** · Phase en cours : **Phase 3 (Backend)**
> Ce fichier est la mémoire du projet. À coller (ou joindre) au début de toute nouvelle conversation avec l'assistant,
> et à mettre à jour **à la fin de chaque phase** (section 13 « État d'avancement » + cases cochées section 12).

---

## 1. Résumé du projet

**SmartOps** est une plateforme distribuée de gestion d'incidents et de demandes de service (entreprises, universités,
usines, hôtels, administrations). Les employés déclarent des incidents, la plateforme les classe (avec l'aide d'une IA),
propose un technicien, notifie les bonnes personnes, suit les interventions et le respect des SLA, et produit des
statistiques. Le projet doit démontrer de vrais concepts de **systèmes répartis** : microservices indépendants,
messagerie asynchrone (RabbitMQ), tolérance aux pannes, cohérence à terme, observabilité, conteneurisation, cloud (AWS).

- Module : *Systèmes Répartis et Distribués* (Master d'Excellence), année 2026.
- Cahier des charges d'origine : `MASTER PROJECT SPECIFICATION — SMARTOPS` (écrit pour 3–4 étudiants).
- **Réalisé seule**, projet personnel, **sans date de rendu imposée**.

## 2. Contexte technique et contraintes

| Élément | Valeur |
|---|---|
| Machine | Windows 11, PowerShell, dossier du projet `C:\Users\hp\Desktop\smartops` |
| Java / Maven | JDK 21.0.5, Maven 3.10.1 (Spring Boot 3.5.0) |
| Docker | Docker Desktop installé |
| MySQL (Docker) | exposé sur **localhost:3307** (`MYSQL_PORT=3307` dans `.env`) |
| LLM | **API externe uniquement** (pas d'Ollama ni de modèle local) ; clés en variables d'environnement |
| Coûts | Outils gratuits ou peu coûteux ; AWS minimal (1 EC2 + RDS + S3) |
| Langue de travail | Français |
| Principe | L'application doit fonctionner **localement avec Docker Compose** avant AWS, et le cœur métier doit fonctionner **sans le LLM** |

## 3. Façon de travailler (accord)

1. **Chaque phase est livrée complète d'un coup**, avec ses tests (pas de sous-étapes séparées).
2. L'assistant fournit un ZIP à extraire dans `smartops` (fusion des dossiers) + les commandes de test.
3. L'utilisatrice lance `mvn test`, démarre le service, exécute le scénario PowerShell et **colle les résultats**.
4. On corrige si besoin, puis on passe à la phase suivante.
5. À la fin de chaque phase, ce fichier est mis à jour (cases cochées, journal, points ouverts).
6. Règle : **aucun résultat de test ou de performance inventé** ; toutes les mesures viennent d'expériences réelles.

## 4. Architecture

| Service | Techno | Port | Base / données | Responsabilité |
|---|---|---|---|---|
| api-gateway | Spring Cloud Gateway | 8080 | — (Redis pour le rate limiting) | Point d'entrée, validation JWT, routage, circuit breaker, `X-Correlation-Id` |
| user-service | Spring Boot | 8081 | `smartops_users_db` | Auth JWT RS256, utilisateurs, rôles, départements, compétences, profils techniciens |
| ticket-service | Spring Boot | 8082 | `smartops_tickets_db` | Tickets, cycle de vie, SLA, assignation, commentaires, pièces jointes, outbox, stats de base |
| intervention-service | Spring Boot | 8083 | `smartops_interventions_db` | Interventions, actions, rapports de résolution |
| notification-service | Spring Boot | 8084 | `smartops_notifications_db` | Consommation d'événements, emails SMTP, notifications in-app, retries |
| audit-service | Spring Boot | 8085 | `smartops_audit_db` | Journal immuable de tous les événements |
| ai-service | Python / FastAPI | 8000 | `smartops_ai_db` + ChromaDB | Classification, résumé, similarité, RAG, abstraction du fournisseur LLM |
| frontend | React + TypeScript + Vite | 5173 (dev) | — | Interface par rôle |
| reporting-service | *(reporté)* | — | — | KPI calculés pour l'instant par `ticket-service` (`/stats`) |

Infrastructure : MySQL 8.4 (un conteneur, **6 bases, 6 utilisateurs MySQL** avec droits limités à leur base),
RabbitMQ 3.13 (+ management, ports 5672/15672), Redis 7, ChromaDB, Prometheus, Grafana (ces deux derniers + ChromaDB
arrivent plus tard).

## 5. Décisions d'architecture (et pourquoi)

1. **Chaque service possède ses données** ; pas de clé étrangère entre services (ids seulement), cohérence par événements.
2. **Assignation dans le ticket-service** : appel REST au user-service (compétences, disponibilité) avec **le JWT de
   l'appelant transmis** ; charge de travail calculée localement ; circuit breaker (Resilience4j) + timeouts 2 s/3 s.
   L'IA ne fait **que suggérer** ; l'assignation réelle est faite par un administrateur.
3. **SLA dans le ticket-service** (politiques par priorité, surveillance planifiée, pause en `PENDING`).
4. **Notification-service : copie locale des destinataires** alimentée par les événements `user.*` (aucun appel
   synchrone au user-service) → exemple de cohérence à terme.
5. **IA doublement découplée** : `TicketCreated` publié sans attendre l'IA ; l'ai-service consomme, analyse, publie
   `TicketAnalyzed`. Si le LLM est indisponible : **repli par règles/mots-clés** (`source=FALLBACK`).
6. **JWT RS256** : le user-service signe (clé privée), les autres services vérifient avec la **clé publique** seulement.
7. **Un seul MySQL, plusieurs bases + utilisateurs distincts** (compromis coût/RAM ; RDS multi-schémas sur AWS).
8. **Transactional outbox** (écriture de l'événement dans la même transaction que le changement métier) +
   **consommateurs idempotents** (`processed_events`) + retries + **DLQ**.
9. **Reporting-service reporté** ; gRPC non utilisé ; pas de Lombok ; `ddl-auto: none` (Flyway = seule source du schéma).
10. **Refresh tokens** opaques, stockés hachés (SHA-256), **rotation** + détection de réutilisation (révocation de toutes
    les sessions de l'utilisateur).

## 6. Messagerie RabbitMQ

- Exchange principal **`smartops.events`** (topic, durable) ; dead-letter exchange `smartops.dlx` ; queues durables,
  messages persistants, acquittements manuels, `prefetch` 10, publisher confirms.
- Enveloppe JSON : `eventId`, `eventType`, `version`, `occurredAt`, `correlationId`, `producer`, `data`.

| Routing key | Événement | Producteur | Consommateurs |
|---|---|---|---|
| `ticket.created` | TicketCreated (inclut la description) | ticket | notification, audit, ai |
| `ticket.assigned` | TicketAssigned | ticket | notification, audit |
| `ticket.updated` | TicketUpdated (`changes`: statut, priorité, catégorie…) | ticket | notification, audit |
| `ticket.resolved` | TicketResolved | ticket | notification, audit |
| `ticket.commented` | CommentAdded | ticket | notification, audit |
| `ticket.analyzed` | TicketAnalyzed | ai | ticket, audit |
| `sla.warning` | SlaDeadlineApproaching | ticket | notification, audit |
| `incident.escalated` | IncidentEscalated | ticket | notification, audit |
| `intervention.started` / `intervention.completed` | InterventionStarted / Completed | intervention | ticket, notification, audit |
| `user.created` / `user.updated` / `user.deactivated` | événements utilisateur | user | notification, audit |
| `notification.requested` | NotificationRequested (ex. mot de passe oublié) | user | notification |

Queues prévues : `notification.domain-events`, `notification.user-events`, `audit.all-events` (`#`), `ai.ticket-created`,
`ticket.ai-results`, `ticket.intervention-events` (+ une `.dlq` chacune).
Distinction importante : **service arrêté** → les messages restent dans la queue durable ; **échec de traitement** →
retries locaux (3, backoff exponentiel) puis DLQ.

## 7. Modèles de données (résumé)

- **users_db** : `users`, `departments`, `skills`, `technician_profiles`, `technician_skills`, `refresh_tokens`,
  `password_reset_tokens`, `outbox_events`. Rôles : `ADMIN`, `EMPLOYEE`, `TECHNICIAN`, `MANAGER`.
- **tickets_db** : `tickets`, `categories` (8 du cahier des charges + compétence requise), `sla_policies`,
  `ticket_status_history`, `comments`, `attachments`, `assignment_rejections`, `ai_suggestions`, `outbox_events`,
  `processed_events`.
- **interventions_db** (à venir) : `interventions`, `intervention_actions`, `outbox_events`, `processed_events`.
- **notifications_db** (à venir) : `recipients` (copie), `notifications`, `notification_attempts`, `processed_events`.
- **audit_db** (à venir) : `audit_events` (ajout seul, `event_id` unique).
- **ai_db** (à venir) : `documents`, `llm_usage`, `processed_events` ; ChromaDB (collection `tech_docs`).

## 8. Cycle de vie des tickets et SLA

Statuts : `OPEN → ASSIGNED → IN_PROGRESS ⇄ PENDING → RESOLVED → CLOSED`, avec `REOPENED` (depuis `RESOLVED`).
Transitions autorisées : OPEN→ASSIGNED/CLOSED · ASSIGNED→IN_PROGRESS/OPEN · IN_PROGRESS→PENDING/RESOLVED ·
PENDING→IN_PROGRESS · RESOLVED→CLOSED/REOPENED · REOPENED→ASSIGNED/IN_PROGRESS · CLOSED = terminal.
Toute autre transition : **409**.

Actions (`POST /tickets/{id}/actions`) : `ACCEPT`, `REJECT` (motif), `HOLD` (motif, pause SLA), `RESUME`,
`RESOLVE` (détails), `CONFIRM`, `REOPEN` (motif, relance SLA), `CANCEL`. Assignation : `POST /tickets/{id}/assign` (ADMIN).
Clôture automatique des tickets `RESOLVED` sans réponse après 3 jours.

SLA par défaut (modifiables) : CRITICAL 15 min / 4 h · HIGH 1 h / 8 h · MEDIUM 4 h / 24 h · LOW 8 h / 72 h
(réponse / résolution), avertissement à 80 %, escalade au dépassement.

## 9. Sécurité

- JWT RS256 : claims `sub` (id), `email`, `role`, `iss=smartops-user-service`, `jti`, `exp` (access 15 min, refresh 7 jours).
- Clés dans `backend/user-service/keys/` (`private.pem` PKCS#8, `public.pem` X.509), générées au 1er démarrage en
  développement, **jamais commitées**. Les autres services lisent uniquement `public.pem`.
- Mots de passe BCrypt (coût 12) ; politique : 10 caractères min., une lettre et un chiffre.
- Erreurs au format RFC 7807 ; CSRF désactivé (API stateless Bearer) ; validation des fichiers (extension + signature
  binaire, 10 Mo max) ; secrets uniquement en variables d'environnement.

## 10. Conventions

- Packages : `com.smartops.<service-sans-tiret>` (ex. `com.smartops.ticketservice`) ; Java 21, sans Lombok.
- Pagination : `{content, page, size, totalElements, totalPages}` ; taille max 100.
- Logs avec `correlationId` (MDC, header `X-Correlation-Id` propagé entre services et dans les événements).
- Migrations Flyway `V1__...`, `V2__...` par service ; Alembic côté Python.
- Tests : JUnit 5 + Mockito + AssertJ ; Testcontainers pour l'intégration (Phase 7).

## 11. Structure du dépôt

```
smartops/
├── PROJECT_CONTEXT.md       ← ce fichier
├── docker-compose.yml  .env.example  .env (non commité)  README.md
├── frontend/
├── backend/  api-gateway/ user-service/ ticket-service/ intervention-service/ notification-service/ audit-service/
├── ai-service/
├── infrastructure/  docker/mysql/init/  aws/  monitoring/
├── documentation/  architecture/  diagrams/
├── tests/   scripts/
```

Variables d'environnement utiles (PowerShell, fenêtre de lancement d'un service) :
```
$env:DB_PASSWORD        = "<mot de passe de la base du service, cf. .env>"
$env:ADMIN_EMAIL        = "admin@smartops.local"      # user-service (1er démarrage)
$env:ADMIN_PASSWORD     = "UnMotDePasseSolide123"     # user-service (1er démarrage)
$env:RABBITMQ_PASSWORD  = "<RABBITMQ_PASSWORD du .env>"   # ticket-service et suivants
```
Lancement d'un service : `cd backend\<service>` puis `mvn test` et `mvn spring-boot:run`.

## 12. Plan des phases (détails)

### Phase 1 — Exigences et architecture — ✅ TERMINÉE
- [x] 1.1 Découpage en services, propriété des données, API
- [x] 1.2 Topologie RabbitMQ, catalogue d'événements, outbox, idempotence, DLQ
- [x] 1.3 Modèles de données, machine à états, règles SLA
- [x] 1.4 Diagrammes Mermaid (cas d'utilisation, déploiement local et AWS, séquences : création de ticket, scénarios 1 et 2)
- [ ] (reste) enregistrer ces diagrammes dans `documentation/diagrams/`

### Phase 2 — Infrastructure — ✅ TERMINÉE
- [x] Monorepo, `docker-compose.yml` (MySQL, RabbitMQ, Redis, health checks, volumes, réseau), script de création des 6 bases/utilisateurs, `.env.example`, README
- [x] Validé : 3 conteneurs `healthy`, 6 bases créées, droits isolés par service

### Phase 3 — Backend (services métier + gateway) — 🔄 EN COURS
- [x] **user-service** : auth (login, refresh avec rotation, logout, `/auth/me`), admin initial, CRUD utilisateurs / départements / compétences, profils techniciens, RBAC (`@PreAuthorize`) — validé à la main ; `mvn test` à relancer
- [x] **ticket-service** (livré le 2026-11-20, **à valider**) : tickets, machine à états, actions, assignation + candidats classés, commentaires, pièces jointes, catégories, SLA + surveillance, clôture auto, stats, outbox → RabbitMQ, circuit breaker vers user-service, tests unitaires
- [ ] **intervention-service** : interventions (description, dates, statut PLANNED/IN_PROGRESS/COMPLETED/CANCELLED, actions, rapport de résolution), vérification auprès du ticket-service que le technicien est bien assigné (JWT transmis + circuit breaker), outbox (`intervention.started/completed`), historique, tests
- [ ] **api-gateway** : routage vers tous les services, validation JWT (clé publique), rate limiting Redis (dont `/auth/login`, protection force brute), circuit breaker + réponses 503 JSON propres (scénario 3), CORS, propagation `X-Correlation-Id`, tests
- [ ] **Dockerisation** : Dockerfile de chaque service + ajout au `docker-compose.yml` (health checks Actuator, dépendances, volumes pour `uploads/` et clés JWT)
- Critères de validation : `mvn test` vert dans chaque service ; scénario complet via la gateway (login → créer ticket → assigner → accepter → intervention → résoudre → confirmer) ; arrêt du user-service → les tickets restent utilisables, l'assignation répond 503.

### Phase 4 — Communication distribuée — ⏳
- Déclaration de la topologie (exchange, queues, bindings, DLX/DLQ) dans une définition RabbitMQ chargée au démarrage (pour qu'aucun événement ne soit perdu avant la création des queues)
- **notification-service** : consommateurs idempotents, emails SMTP (Mailpit en développement), notifications in-app (`/notifications/me`), copie des destinataires via `user.*`, retries + DLQ
- **audit-service** : consommateur `#`, table en ajout seul, `GET /audit-logs` (ADMIN)
- Outbox + événements `user.*` dans le user-service ; consommateurs du ticket-service (`ticket.analyzed`, `intervention.*`)
- Mot de passe oublié (`notification.requested`)
- Décider l'authentification de service à service (token de service) pour les flux initiés par le système (ex. auto-assignation)
- Expériences : scénario 1 (notification arrêté puis relancé), rejouer une DLQ, doublons (idempotence)

### Phase 5 — Frontend — ⏳
- React + TypeScript + Vite + Tailwind + React Router + Axios + TanStack Query + Recharts
- Pages publiques : connexion, mot de passe oublié. Admin : dashboard, utilisateurs, départements, techniciens, tickets, assignation, SLA, rapports, audit. Employé : dashboard, créer un ticket, mes tickets, détail + commentaires, notifications, profil. Technicien : dashboard, tickets assignés, interventions, suggestions IA, documentation, rapports. Manager : analytique, départements, techniciens, SLA
- États de chargement/erreur, validation de formulaires, interface responsive par rôle

### Phase 6 — IA — ⏳
- FastAPI : classification (catégorie, priorité, type, département, compétences) avec validation stricte de la sortie, résumé, incidents similaires, causes possibles (suggestions, jamais des diagnostics)
- Abstraction du fournisseur LLM (timeouts, retries limités, suivi des tokens, **repli par règles**, circuit breaker)
- RAG : upload PDF (validation), extraction, découpage, embeddings (API externe), ChromaDB, réponse avec références, message clair si l'information est insuffisante ; consommation de `ticket.created`, publication de `ticket.analyzed`
- Scénario 2 : fournisseur LLM indisponible

### Phase 7 — Monitoring et tests — ⏳
- Micrometer/Actuator + métriques Python, Prometheus, dashboards Grafana (disponibilité, requêtes, latences, erreurs, CPU/RAM, files RabbitMQ, latence IA, santé BDD)
- Tests d'intégration (Testcontainers : MySQL, RabbitMQ), E2E, tests de charge **k6** (50/100/200 utilisateurs : temps moyen, P95, req/s, taux d'erreur, CPU/RAM), tests de pannes (notification, IA, base, consommateur RabbitMQ) avec **résultats réels interprétés**

### Phase 8 — Cloud AWS — ⏳
- ECR (images), EC2 (Docker Compose), RDS MySQL, S3 (documents/pièces jointes via `StorageService`), S3 + CloudFront (frontend), CloudWatch, IAM, HTTPS ; déploiement documenté et économe

### Phase 9 — Finalisation — ⏳
- Correction des bugs, README, documentation d'API, rapport PDF (≤ 20 pages : architecture, protocoles, cohérence, pannes, déploiement, résultats), présentation PDF, démonstration

## 13. État d'avancement (journal)

| Date | Événement |
|---|---|
| 2026-11-15 | Phases 1 et 2 terminées ; user-service 3.1 (schéma Flyway) validé |
| 2026-11-20 | user-service : auth (3.2) et gestion utilisateurs/départements/compétences/techniciens (3.3) validés à la main ; ticket-service livré (à valider) ; création de ce fichier |

**Prochaine action** : valider le ticket-service (`mvn test` + scénario), puis livrer intervention-service + api-gateway + dockerisation pour clore la Phase 3.

## 14. Points ouverts / dette technique

- Relancer `mvn test` dans le user-service (interrompu) et vérifier le **403** d'un technicien sur `GET /users`.
- Affichage des accents dans PowerShell 5.1 (`Invoke-RestMethod` décode le JSON en Latin-1) : très probablement un simple problème d'affichage — à confirmer avec `curl.exe` (le navigateur/React décodera en UTF-8).
- Les événements publiés avant la création des queues sont perdus (exchange topic) → déclarer la topologie en Phase 4.
- Authentification de service à service pour les flux automatiques (Phase 4).
- Le ticket-service ne vérifie pas l'issuer du JWT (à ajouter, ou à déléguer à la gateway) ; l'existence du département n'est pas validée à la création d'un ticket (cohérence à terme).
- Purge périodique des événements publiés de la table `outbox_events` ; JSON de l'outbox renormalisé par MySQL (ordre des clés sans importance).
- Séparer l'utilisateur MySQL de migration de celui d'exécution (audit en ajout seul) ; Flyway avertit que MySQL 8.4 n'est pas officiellement testé (sans conséquence constatée).
- Clés JWT : en production, fournies comme secret (jamais générées au démarrage).
- Initialiser Git/GitHub (`git init`, premier commit, branche par fonctionnalité).
