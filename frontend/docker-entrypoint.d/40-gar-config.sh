#!/bin/sh
# Génère la configuration d'exécution du portail à partir des variables d'environnement.
envsubst '${GAR_API_URL} ${GAR_KEYCLOAK_URL} ${GAR_PLATFORM_REALM} ${GAR_CLIENT_ID} ${GAR_ORGANISATION_DEFAUT}' \
  < /etc/gar/config.json.template > /usr/share/nginx/html/config.json
chmod 644 /usr/share/nginx/html/config.json
