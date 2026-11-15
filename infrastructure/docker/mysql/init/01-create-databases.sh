#!/bin/bash
# Exécuté une seule fois, à la première initialisation du volume MySQL.
# Crée une base et un utilisateur dédié par microservice :
# chaque utilisateur n'a accès qu'à sa propre base (propriété des données).
set -euo pipefail

declare -A SERVICES=(
  [users]="${USERS_DB_PASSWORD:?}"
  [tickets]="${TICKETS_DB_PASSWORD:?}"
  [interventions]="${INTERVENTIONS_DB_PASSWORD:?}"
  [notifications]="${NOTIFICATIONS_DB_PASSWORD:?}"
  [audit]="${AUDIT_DB_PASSWORD:?}"
  [ai]="${AI_DB_PASSWORD:?}"
)

for name in "${!SERVICES[@]}"; do
  db="smartops_${name}_db"
  user="smartops_${name}"
  pass="${SERVICES[$name]}"
  echo ">> Création de ${db} et de l'utilisateur ${user}"
  mysql -uroot -p"${MYSQL_ROOT_PASSWORD}" <<SQL
CREATE DATABASE IF NOT EXISTS \`${db}\` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE USER IF NOT EXISTS '${user}'@'%' IDENTIFIED BY '${pass}';
GRANT ALL PRIVILEGES ON \`${db}\`.* TO '${user}'@'%';
SQL
done

mysql -uroot -p"${MYSQL_ROOT_PASSWORD}" -e "FLUSH PRIVILEGES;"
echo ">> Bases SmartOps initialisées."
