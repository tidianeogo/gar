#!/usr/bin/env bash
# Autorise le retour de connexion de l'application mobile SEAP Terrain
# (sn.seap.terrain:/oauth2redirect) sur le client seap-portail d'un realm Keycloak déjà créé.
# Usage, depuis le dossier seap, socle démarré :  ./scripts/autoriser-mobile.sh [realm]   (défaut : seap-demo)
# Le conteneur Keycloak n'a ni awk ni sed : uniquement du bash.
set -euo pipefail
REALM="${1:-seap-demo}"
cd "$(dirname "$0")/.."
docker compose exec -T -e REALM="$REALM" keycloak bash -c '
set -e
KC=/opt/keycloak/bin/kcadm.sh
CIBLE="sn.seap.terrain:/oauth2redirect"
$KC config credentials --server http://localhost:8080 --realm master --user "$KEYCLOAK_ADMIN" --password "$KEYCLOAK_ADMIN_PASSWORD" >/dev/null
ID=$($KC get clients -r "$REALM" -q clientId=seap-portail --fields id --format csv --noquotes)
[ -n "$ID" ] || { echo "Client seap-portail introuvable dans le realm $REALM"; exit 1; }
URIS=$($KC get clients/$ID -r "$REALM" --fields redirectUris --format csv --noquotes)
LISTE=""
IFS="," read -ra ELEMENTS <<< "$URIS"
for u in "${ELEMENTS[@]}"; do
  [ -z "$u" ] && continue
  [ "$u" = "$CIBLE" ] && { echo "Déjà autorisé : $URIS"; exit 0; }
  LISTE="${LISTE}\"${u}\","
done
$KC update clients/$ID -r "$REALM" -s "redirectUris=[${LISTE}\"${CIBLE}\"]"
echo "Autorisé. Adresses de retour : $($KC get clients/$ID -r "$REALM" --fields redirectUris --format csv --noquotes)"
'
