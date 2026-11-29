-- Base séparée pour Keycloak, sur le même serveur PostgreSQL (développement).
CREATE USER keycloak WITH PASSWORD 'keycloak';
CREATE DATABASE keycloak OWNER keycloak;
