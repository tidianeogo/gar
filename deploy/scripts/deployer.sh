#!/usr/bin/env bash
# Déploie un environnement GAR sur ce serveur. Appelé par GitHub Actions après la construction des images.
# Usage : deployer.sh recette|prod <image-ghcr> <version>
#   ex. : deployer.sh prod ghcr.io/tidianeogo/gar 3f2a9c1
# Au premier passage, /opt/gar/<env>/.env est créé avec des secrets aléatoires (voir deploy/GUIDE-INSTALLATION-SERVEUR.md).
set -euo pipefail
ENV=${1:?environnement (recette|prod)}
IMAGE=${2:?image}
VERSION=${3:?version}
case "$ENV" in recette|prod) ;; *) echo "environnement inconnu : $ENV"; exit 1;; esac

SRC=$(cd "$(dirname "$0")/../.." && pwd)        # copie du dépôt (deploy/ et keycloak/) envoyée par GitHub Actions
BASE=/opt/gar
DIR=$BASE/$ENV
ENVFILE=$DIR/.env
# premier déploiement : création du fichier de secrets avec des valeurs aléatoires
[ -f "$ENVFILE" ] || bash "$SRC/deploy/scripts/generer-secrets.sh" "$ENV" "$SRC/deploy"
grep -q 'a-remplacer' "$ENVFILE" && { echo "ERREUR : $ENVFILE contient encore « a-remplacer »."; exit 1; }
DOMAINE=$(grep -E '^GAR_DOMAINE=' "$ENVFILE" | cut -d= -f2 | awk '{print $1}')
EMAIL=$(grep -E '^GAR_EMAIL_ACME=' "$ENVFILE" | cut -d= -f2 | awk '{print $1}')
[ -n "$DOMAINE" ] || { echo "ERREUR : GAR_DOMAINE vide dans $ENVFILE"; exit 1; }

echo "==> GAR $ENV $VERSION sur https://$DOMAINE"

# 1. réseau et proxy HTTPS partagés
docker network inspect gar-proxy >/dev/null 2>&1 || docker network create gar-proxy
mkdir -p "$BASE/proxy/sites"
cp "$SRC/deploy/proxy/docker-compose.yml" "$SRC/deploy/proxy/Caddyfile" "$BASE/proxy/"
cat > "$BASE/proxy/sites/$ENV.caddy" <<CADDY
$DOMAINE {
	${EMAIL:+tls $EMAIL}
	encode zstd gzip
	header {
		Strict-Transport-Security "max-age=31536000"
		X-Content-Type-Options nosniff
		Referrer-Policy strict-origin-when-cross-origin
		-Server
	}
	request_body {
		max_size 30MB
	}
	reverse_proxy gar-$ENV-portail:80
}
CADDY

# 2. dossiers de sauvegarde (prod) : le conteneur de sauvegarde PostgreSQL écrit en tant qu'utilisateur 999
if [ "$ENV" = prod ]; then
  SAUV=$(grep -E '^GAR_SAUVEGARDES=' "$ENVFILE" | cut -d= -f2 | awk '{print $1}')
  SAUV=${SAUV:-$DIR/sauvegardes}
  mkdir -p "$SAUV/postgres" "$SAUV/pieces" 2>/dev/null || true
  docker run --rm -v "$SAUV:/s" alpine:3.20 sh -c 'mkdir -p /s/postgres /s/pieces && chown -R 999:999 /s/postgres'
fi

# 3. application
COMPOSE=(docker compose -f "$SRC/deploy/$ENV/docker-compose.yml" --env-file "$ENVFILE")
export GAR_IMAGE="$IMAGE" GAR_VERSION="$VERSION"
"${COMPOSE[@]}" pull --quiet
"${COMPOSE[@]}" up -d --remove-orphans

# 4. proxy : démarrage ou rechargement de la configuration
(cd "$BASE/proxy" && docker compose up -d)
docker exec gar-proxy caddy reload --config /etc/caddy/Caddyfile >/dev/null 2>&1 || docker restart gar-proxy >/dev/null

# 5. vérification : le portail et l'API répondent derrière HTTPS
echo "==> Attente de l'application (jusqu'à 6 min, plus long au tout premier démarrage)…"
ok=""
for i in $(seq 1 72); do
  code=$(curl -s -o /dev/null -w '%{http_code}' --resolve "$DOMAINE:443:127.0.0.1" -k \
         "https://$DOMAINE/api/public/organisations/verification-deploiement" || true)
  # 404 = le backend répond (organisation inconnue) ; 000 ou 5xx = pas encore prêt
  case "$code" in 2??|4??) ok=1; break;; esac
  sleep 5
done
"${COMPOSE[@]}" ps
if [ -z "$ok" ]; then
  echo "ERREUR : l'API ne répond pas (dernier code HTTP : ${code:-aucun}). Journaux du backend :"
  "${COMPOSE[@]}" logs --tail 80 backend
  exit 1
fi

# 6. ménage des anciennes images
docker image prune -f >/dev/null
echo "==> Déployé : https://$DOMAINE ($VERSION)"
