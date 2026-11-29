#!/bin/sh
# Génère la configuration d'exécution du portail à partir des variables d'environnement.
envsubst '${SEAP_API_URL} ${SEAP_KEYCLOAK_URL} ${SEAP_PLATFORM_REALM} ${SEAP_CLIENT_ID} ${SEAP_ORGANISATION_DEFAUT}' \
  < /etc/seap/config.json.template > /usr/share/nginx/html/config.json
chmod 644 /usr/share/nginx/html/config.json
