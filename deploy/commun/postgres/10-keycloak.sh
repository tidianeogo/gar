#!/bin/sh
# Premier démarrage de PostgreSQL : base séparée pour Keycloak, mot de passe pris dans KC_DB_PASSWORD.
set -eu
psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" \
     -v kcpass="$KC_DB_PASSWORD" <<'SQL'
CREATE USER keycloak WITH PASSWORD :'kcpass';
CREATE DATABASE keycloak OWNER keycloak;
SQL
