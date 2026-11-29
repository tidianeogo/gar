#!/usr/bin/env bash
# Crée /opt/seap/<env>/.env à partir du modèle, avec des secrets aléatoires (à lancer sur le serveur).
# Usage : bash generer-secrets.sh recette|prod [dossier-du-modele]
set -euo pipefail
ENV=${1:?usage: generer-secrets.sh recette|prod}
case "$ENV" in recette|prod) ;; *) echo "environnement inconnu : $ENV"; exit 1;; esac
MODELE_DIR=${2:-$(cd "$(dirname "$0")/.." && pwd)}
CIBLE=/opt/seap/$ENV/.env
[ -e "$CIBLE" ] && { echo "$CIBLE existe déjà : rien n'est modifié."; exit 0; }
mkdir -p "/opt/seap/$ENV"
secret() { tr -dc 'A-Za-z0-9' < /dev/urandom | head -c 32; }
while IFS= read -r ligne; do
  if [[ "$ligne" == *=a-remplacer* ]]; then echo "${ligne%%=*}=$(secret)"; else echo "$ligne"; fi
done < "$MODELE_DIR/$ENV/.env.example" > "$CIBLE"
chmod 600 "$CIBLE"
echo "Créé : $CIBLE (droits 600). Vérifiez SEAP_EMAIL_ACME et SEAP_SUPERADMIN_EMAIL, et notez"
echo "le mot de passe superadmin dans votre coffre-fort : grep SUPERADMIN_PASSWORD $CIBLE"
