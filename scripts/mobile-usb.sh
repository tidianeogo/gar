#!/usr/bin/env bash
# Relie le téléphone Android branché en USB au socle SEAP du Mac :
# sur le téléphone, http://localhost:18081 (portail), :18080 (API), :18180 (Keycloak), :18333 (photos)
# arrivent sur le Mac. Navigateurs et Android considèrent localhost comme sûr : pas besoin de HTTPS.
# Prérequis : brew install android-platform-tools ; débogage USB activé sur le téléphone.
set -euo pipefail
cd "$(dirname "$0")/.."
[ -f .env ] && set -a && . ./.env && set +a
command -v adb >/dev/null || { echo "adb introuvable : brew install android-platform-tools"; exit 1; }
adb get-state >/dev/null 2>&1 || { echo "Aucun téléphone détecté : branchez-le en USB, activez le débogage USB et acceptez l'autorisation sur l'écran."; exit 1; }
for p in "${SEAP_PORT_PORTAIL:-18081}" "${SEAP_PORT_API:-18080}" "${SEAP_PORT_KEYCLOAK:-18180}" "${SEAP_PORT_S3:-18333}"; do
  adb reverse tcp:$p tcp:$p
done
echo "Téléphone relié. Dans SEAP Terrain : portail http://localhost:${SEAP_PORT_PORTAIL:-18081}, organisation demo."
adb reverse --list
