#!/bin/sh
# Archive quotidienne des pièces justificatives (volume SeaweedFS monté en lecture seule sur /data).
# Conserve SEAP_PIECES_JOURS jours (14 par défaut).
set -eu
mkdir -p /sauvegardes
f="/sauvegardes/pieces-$(date +%Y-%m-%d).tgz"
tar czf "$f.tmp" -C /data . && mv "$f.tmp" "$f"
find /sauvegardes -name 'pieces-*.tgz' -mtime +"${SEAP_PIECES_JOURS:-14}" -delete
echo "$(date) sauvegarde des pièces : $f"
