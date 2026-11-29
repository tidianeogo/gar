#!/usr/bin/env bash
# Tunnel HTTPS Cloudflare à ADRESSE FIXE (ex. https://seap.mondomaine.com) vers le socle SEAP du Mac.
# Contrairement à tunnel-https.sh (adresse trycloudflare qui change à chaque lancement),
# l'adresse reste la même : le téléphone n'a plus à la ressaisir.
#
# Prérequis : compte Cloudflare gratuit + un domaine géré par Cloudflare ; brew install cloudflared ; Docker démarré.
# Usage : ./scripts/tunnel-fixe.sh seap.mondomaine.com
#   1er lancement : ouvre le navigateur pour autoriser cloudflared sur votre compte, crée le tunnel « seap »
#   et l'enregistrement DNS. Lancements suivants : démarre directement. Ctrl+C ferme le tunnel.
set -euo pipefail
cd "$(dirname "$0")/.."
HOTE=${1:-$(grep -E '^SEAP_HOTE_FIXE=' .env 2>/dev/null | cut -d= -f2 || true)}
[ -n "$HOTE" ] || { echo "Usage : $0 seap.mondomaine.com"; exit 1; }
HOTE=${HOTE#https://}; HOTE=${HOTE%%/*}
URL="https://$HOTE"
NOM=seap
[ -f .env ] || touch .env
PORT=$(grep -E '^SEAP_PORT_PORTAIL=' .env | cut -d= -f2 || true)
PORT=${PORT:-18081}

command -v cloudflared >/dev/null || { echo "cloudflared introuvable : brew install cloudflared"; exit 1; }
command -v docker >/dev/null || { echo "Docker introuvable"; exit 1; }

ecrire_env() { # ecrire_env CLE valeur
  grep -v "^$1=" .env > .env.tmp || true
  echo "$1=$2" >> .env.tmp
  cat .env.tmp > .env && rm -f .env.tmp
}

# 1. Autorisation du compte (une seule fois : crée ~/.cloudflared/cert.pem)
if [ ! -f "$HOME/.cloudflared/cert.pem" ]; then
  echo "Autorisation de cloudflared : choisissez votre domaine dans la page qui s'ouvre…"
  cloudflared tunnel login
fi

# 2. Tunnel nommé (une seule fois)
if ! cloudflared tunnel list 2>/dev/null | awk '{print $2}' | grep -qx "$NOM"; then
  echo "Création du tunnel « $NOM »…"
  cloudflared tunnel create "$NOM"
fi

# 3. Enregistrement DNS hote -> tunnel (sans effet s'il existe déjà)
cloudflared tunnel route dns "$NOM" "$HOTE" 2>&1 | grep -v "already exists" || true

# 4. Socle configuré sur l'adresse fixe
ecrire_env SEAP_HOTE_FIXE "$HOTE"
ecrire_env SEAP_URL_PUBLIQUE "$URL"
pkill -f "cloudflared tunnel --no-autoupdate --url" 2>/dev/null || true   # anciens tunnels trycloudflare
echo "Redémarrage du socle avec $URL…"
docker compose up -d --build frontend
docker compose up -d

# 5. Tunnel (caffeinate empêche la mise en veille du Mac tant qu'il tourne)
echo "Démarrage du tunnel…"
caffeinate -i cloudflared tunnel --no-autoupdate run --url "http://localhost:$PORT" "$NOM" &
PID=$!
trap 'echo; echo "Fermeture du tunnel."; kill $PID 2>/dev/null || true' EXIT INT TERM

OK=0
for i in $(seq 1 90); do
  k=$(curl -s -o /dev/null -w '%{http_code}' "$URL/realms/seap-demo/.well-known/openid-configuration" || true)
  a=$(curl -s -o /dev/null -w '%{http_code}' "$URL/api/public/organisations/demo" || true)
  if [ "$k" = 200 ] && [ "$a" = 200 ]; then OK=1; break; fi
  kill -0 "$PID" 2>/dev/null || { echo "cloudflared s'est arrêté."; exit 1; }
  sleep 3
done
[ "$OK" = 1 ] || echo "Attention : Keycloak ($k) ou l'API ($a) ne répond pas encore (DNS en propagation ? quelques minutes la 1re fois)."

cat <<FIN

============================================================
  SEAP accessible en HTTPS, adresse fixe : $URL

  Téléphone (SEAP Terrain), une dernière fois : menu ⋮ › Changer d'organisation
     Portail : $URL     Organisation : demo
  Ensuite l'adresse ne change plus : relancez simplement ./scripts/tunnel-fixe.sh

  Laissez cette fenêtre ouverte. Ctrl+C ferme le tunnel (le socle reste sur $URL ;
  pour revenir à localhost, retirez SEAP_URL_PUBLIQUE de .env puis docker compose up -d).
============================================================
FIN
wait "$PID"
