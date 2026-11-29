#!/usr/bin/env bash
# Ouvre un tunnel HTTPS Cloudflare (gratuit, sans compte) vers le socle SEAP du Mac,
# pour tester l'application mobile depuis n'importe quel téléphone (Wi-Fi ou 4G).
#
# Le portail (port 18081) relaie /api vers l'API et /realms, /resources vers Keycloak :
# une seule adresse https://xxxx.trycloudflare.com sert le portail, l'API et la connexion.
#
# Prérequis : brew install cloudflared ; Docker démarré.
# Usage : ./scripts/tunnel-https.sh      (Ctrl+C pour fermer le tunnel et revenir à localhost)
set -euo pipefail
cd "$(dirname "$0")/.."
[ -f .env ] || touch .env
PORT=$(grep -E '^SEAP_PORT_PORTAIL=' .env | cut -d= -f2 || true)
PORT=${PORT:-18081}

command -v cloudflared >/dev/null || { echo "cloudflared introuvable : brew install cloudflared"; exit 1; }
command -v docker >/dev/null || { echo "Docker introuvable"; exit 1; }

ecrire_env() { # ecrire_env [valeur] : remplace ou retire SEAP_URL_PUBLIQUE dans .env
  grep -v '^SEAP_URL_PUBLIQUE=' .env > .env.tmp || true
  [ -n "${1:-}" ] && echo "SEAP_URL_PUBLIQUE=$1" >> .env.tmp
  cat .env.tmp > .env && rm -f .env.tmp
}

# Un seul tunnel à la fois : on ferme ceux d'un lancement précédent resté ouvert.
if pgrep -f "cloudflared tunnel --no-autoupdate --url http://localhost:$PORT" >/dev/null 2>&1; then
  echo "Fermeture d'un tunnel précédent encore ouvert…"
  pkill -f "cloudflared tunnel --no-autoupdate --url http://localhost:$PORT" || true
  sleep 1
fi

JOURNAL=$(mktemp -t seap-tunnel)
cloudflared tunnel --no-autoupdate --url "http://localhost:$PORT" > "$JOURNAL" 2>&1 &
PID=$!

FINI=0
nettoyer() {
  [ "$FINI" = 1 ] && return; FINI=1
  echo; echo "Fermeture du tunnel et retour à localhost…"
  kill "$PID" 2>/dev/null || true
  ecrire_env ""
  docker compose up -d >/dev/null 2>&1 || true
  echo "Terminé. Portail : http://localhost:$PORT"
}
trap nettoyer EXIT INT TERM

echo "Ouverture du tunnel Cloudflare…"
URL=""
for i in $(seq 1 60); do
  URL=$(grep -Eo 'https://[a-z0-9-]+\.trycloudflare\.com' "$JOURNAL" | head -1 || true)
  [ -n "$URL" ] && break
  kill -0 "$PID" 2>/dev/null || { cat "$JOURNAL"; echo "cloudflared s'est arrêté."; exit 1; }
  sleep 1
done
[ -n "$URL" ] || { cat "$JOURNAL"; echo "Pas d'adresse de tunnel après 60 s."; exit 1; }
echo "Tunnel : $URL"

ecrire_env "$URL"
echo "Redémarrage du socle avec cette adresse (la première fois, la reconstruction du portail prend quelques minutes)…"
docker compose up -d --build frontend
docker compose up -d

echo "Attente de Keycloak et de l'API derrière le tunnel…"
OK=0
for i in $(seq 1 90); do
  k=$(curl -s -o /dev/null -w '%{http_code}' "$URL/realms/seap-demo/.well-known/openid-configuration" || true)
  a=$(curl -s -o /dev/null -w '%{http_code}' "$URL/api/public/organisations/demo" || true)
  if [ "$k" = 200 ] && [ "$a" = 200 ]; then OK=1; break; fi
  sleep 3
done
[ "$OK" = 1 ] || echo "Attention : Keycloak ($k) ou l'API ($a) ne répond pas encore. Vérifiez « docker compose logs keycloak backend »."

cat <<FIN

============================================================
  SEAP accessible en HTTPS : $URL

  Téléphone (SEAP Terrain) : menu ⋮ › Changer d'organisation
     Portail : $URL
     Organisation : demo     Compte : agent.physique / demo
  Portail web : $URL  (ou http://localhost:$PORT)

  Laissez cette fenêtre ouverte. Ctrl+C ferme le tunnel.
  L'adresse change à chaque lancement.
============================================================
FIN
wait "$PID"
