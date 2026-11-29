# SEAP · Guide d'installation des serveurs (recette et production)

| Environnement | Adresse | Branche Git | Environnement GitHub |
|---|---|---|---|
| Recette | https://recetteseap.inclusiveit.sn | `recette` | `recette` |
| Production | https://seap.inclusiveit.sn | `main` | `production` |

Chaque fusion (merge) sur une de ces branches lance automatiquement : tests du backend, construction des images Docker
(publiées dans GitHub Packages, `ghcr.io/tidianeogo/seap`), puis déploiement par SSH sur le serveur correspondant.
Le serveur ne compile rien : il télécharge les images et les démarre.

```
Internet ──443──▶ Caddy (HTTPS automatique Let's Encrypt, partagé)
                    ├─ recetteseap.inclusiveit.sn ─▶ portail recette ─┬─ /api        ─▶ backend
                    └─ seap.inclusiveit.sn        ─▶ portail prod     ├─ /realms     ─▶ Keycloak
                                                                       └─ /seap-pieces ─▶ stockage S3
                       PostgreSQL, Keycloak, S3 : jamais exposés sur Internet (réseau Docker interne)
```

Fichiers du dépôt concernés :

| Fichier | Rôle |
|---|---|
| `deploy/recette/docker-compose.yml` | pile de recette (avec l'organisation de démonstration « demo ») |
| `deploy/prod/docker-compose.yml` | pile de production (sans démo, avec sauvegardes quotidiennes) |
| `deploy/*/.env.example` | modèle des secrets de chaque environnement |
| `deploy/proxy/` | Caddy, reverse proxy HTTPS commun aux deux environnements |
| `deploy/scripts/deployer.sh` | exécuté sur le serveur à chaque déploiement |
| `deploy/scripts/generer-secrets.sh` | crée `/opt/seap/<env>/.env` avec des mots de passe aléatoires |
| `.github/workflows/deploiement.yml` | tests, images, déploiement |

---

## 1. Choisir les serveurs

- **Deux serveurs** (recommandé) : un pour la recette, un pour la production, **4 Go de RAM minimum chacun**, 2 vCPU, 40 Go de disque (plus selon le volume de pièces justificatives).
- **Un seul serveur** pour les deux : **8 Go de RAM**, 4 vCPU, 80 Go. Le proxy Caddy est partagé automatiquement.
- Système : **Ubuntu Server 24.04 LTS** (les commandes ci-dessous supposent Ubuntu ou Debian).

Ce qui suit est à faire sur chaque serveur.

## 2. DNS (Cloudflare)

Dans Cloudflare, zone `inclusiveit.sn`, onglet **DNS > Records**, créer :

| Type | Nom | Contenu | Proxy |
|---|---|---|---|
| A | `recetteseap` | IP publique du serveur de recette | **DNS only** (nuage gris) |
| A | `seap` | IP publique du serveur de production | **DNS only** (nuage gris) |

Gardez le nuage **gris** au moins jusqu'au premier certificat : Caddy obtient lui-même le certificat Let's Encrypt.
Si vous voulez ensuite le proxy Cloudflare (nuage orange), mettez **SSL/TLS > Overview** sur **Full (strict)**,
sinon vous aurez une boucle de redirection.

Vérification depuis le Mac : `dig +short seap.inclusiveit.sn` doit renvoyer l'IP du serveur.

## 3. Préparer le serveur

Connecté en `root` (ou avec `sudo`) :

```bash
# mises à jour et outils
apt update && apt -y upgrade
apt -y install curl ca-certificates ufw unattended-upgrades
dpkg-reconfigure -plow unattended-upgrades          # mises à jour de sécurité automatiques

# Docker (dépôt officiel)
curl -fsSL https://get.docker.com | sh

# utilisateur de déploiement, sans mot de passe, membre du groupe docker
adduser --disabled-password --gecos "" deploy
usermod -aG docker deploy
mkdir -p /opt/seap && chown deploy:deploy /opt/seap

# pare-feu : SSH, HTTP (certificats) et HTTPS uniquement
ufw allow OpenSSH
ufw allow 80/tcp
ufw allow 443/tcp
ufw allow 443/udp
ufw --force enable

# mémoire d'échange de 2 Go (utile avec 4 Go de RAM)
fallocate -l 2G /swapfile && chmod 600 /swapfile && mkswap /swapfile && swapon /swapfile
echo '/swapfile none swap sw 0 0' >> /etc/fstab
```

Seuls les ports 80 et 443 sont publiés par Docker ; PostgreSQL, Keycloak et le stockage restent internes.

## 4. Clé SSH de déploiement (pour GitHub Actions)

Sur le Mac :

```bash
ssh-keygen -t ed25519 -f ~/.ssh/seap-deploiement -N "" -C "github-actions-seap"
cat ~/.ssh/seap-deploiement.pub          # clé publique, à mettre sur le serveur
```

Sur le serveur (en root), coller la clé publique :

```bash
mkdir -p /home/deploy/.ssh
echo "ssh-ed25519 AAAA... github-actions-seap" >> /home/deploy/.ssh/authorized_keys
chown -R deploy:deploy /home/deploy/.ssh && chmod 700 /home/deploy/.ssh && chmod 600 /home/deploy/.ssh/authorized_keys
```

Test depuis le Mac : `ssh -i ~/.ssh/seap-deploiement deploy@IP_DU_SERVEUR docker ps` doit répondre sans mot de passe.

Empreinte du serveur (pour le secret `DEPLOY_KNOWN_HOSTS`, facultatif mais conseillé) :

```bash
ssh-keyscan -t ed25519 IP_DU_SERVEUR
```

## 5. Secrets GitHub

Sur https://github.com/tidianeogo/seap : **Settings > Environments > New environment**.

1. Créer l'environnement **`recette`**. Dans *Deployment branches and tags*, choisir *Selected branches* et ajouter `recette`.
2. Créer l'environnement **`production`**, branche autorisée `main`. Conseillé : cocher *Required reviewers* et vous ajouter,
   pour valider chaque mise en production d'un clic.
3. Dans chaque environnement, **Add environment secret** :

| Secret | Valeur |
|---|---|
| `DEPLOY_HOST` | IP (ou nom) du serveur de cet environnement |
| `DEPLOY_USER` | `deploy` |
| `DEPLOY_SSH_KEY` | tout le contenu de `~/.ssh/seap-deploiement` (la clé **privée**, lignes BEGIN/END comprises) |
| `DEPLOY_PORT` | facultatif, si SSH n'écoute pas sur 22 |
| `DEPLOY_KNOWN_HOSTS` | facultatif : la ligne renvoyée par `ssh-keyscan` |

Avec un seul serveur, mettez la même IP dans les deux environnements.

Les images sont privées dans GitHub Packages : le déploiement s'y authentifie avec le jeton temporaire de GitHub Actions,
il n'y a rien à configurer.

## 6. Premier déploiement

1. Pousser sur la branche `recette` (ou relancer le workflow : onglet **Actions > Déploiement > Run workflow**, branche `recette`).
2. Au premier passage, le serveur crée `/opt/seap/recette/.env` avec des mots de passe aléatoires
   (PostgreSQL, Keycloak, stockage, compte `superadmin`). Le premier démarrage prend 3 à 5 minutes.
3. Lire le mot de passe du compte opérateur et le ranger dans votre coffre-fort :

   ```bash
   ssh deploy@IP_DU_SERVEUR grep -E 'SUPERADMIN|KEYCLOAK_ADMIN' /opt/seap/recette/.env
   ```

4. Facultatif : modifier `SEAP_EMAIL_ACME` (contact Let's Encrypt) et `SEAP_SUPERADMIN_EMAIL` dans ce fichier
   **avant** le premier déploiement réussi (le compte `superadmin` est créé une seule fois).
5. Ouvrir https://recetteseap.inclusiveit.sn :
   - recette : organisation **demo**, comptes de démonstration du README (mot de passe `demo`) ;
   - console plateforme : bouton « Console plateforme », compte `superadmin` et le mot de passe lu à l'étape 3.
6. Quand la recette est validée : sur GitHub, **Pull request** `recette` → `main`, puis **Merge**. La production se
   déploie de la même façon (`/opt/seap/prod/.env`), sans organisation de démonstration. Créez la première organisation
   cliente depuis la console plateforme.

> Les mots de passe ne contiennent que des lettres et des chiffres : ils sont insérés dans des fichiers JSON.
> Changer un mot de passe PostgreSQL ou Keycloak après le premier démarrage ne suffit pas à le modifier dans les bases :
> demandez la procédure avant de le faire.

## 7. Cycle de travail

```
branche de travail ──PR──▶ recette ──(tests + déploiement recette)──▶ validation ──PR──▶ main ──▶ production
```

- Les pull requests vers `recette` ou `main` lancent les tests sans déployer.
- Suivi : onglet **Actions** du dépôt. Un déploiement échoué n'arrête pas l'ancienne version tant que les nouvelles images
  ne sont pas démarrées ; le journal du backend s'affiche dans le workflow.
- Revenir à une version précédente : **Actions > Déploiement**, ouvrir l'exécution réussie voulue, **Re-run all jobs**.
  Ou sur le serveur : `bash /opt/seap/_depot/prod/deploy/scripts/deployer.sh prod ghcr.io/tidianeogo/seap <7 premiers caractères du commit>`
  (après un `docker login ghcr.io`).

## 8. Sauvegardes (production)

Deux conteneurs de la pile de production s'en chargent, sans cron à configurer :

| Quoi | Quand | Où (sur le serveur) | Conservation |
|---|---|---|---|
| Bases `seap` et `keycloak` (pg_dump compressé) | chaque jour à minuit + à chaque démarrage | `/opt/seap/prod/sauvegardes/postgres/{daily,weekly,monthly}` | 14 jours, 8 semaines, 12 mois |
| Pièces justificatives (archive du stockage S3) | chaque jour à 02:30 | `/opt/seap/prod/sauvegardes/pieces` | 14 jours |

**Copiez-les aussi hors du serveur** (une panne de disque emporterait tout). Le plus simple, depuis le Mac ou un autre serveur :

```bash
rsync -az deploy@IP_PROD:/opt/seap/prod/sauvegardes/ ~/Sauvegardes/seap-prod/
```

ou l'option de sauvegarde automatique de votre hébergeur (snapshots), ou `rclone` vers un stockage objet.

Restaurer la base `seap` (exemple ; arrêter le backend pendant l'opération) :

```bash
cd /opt/seap/_depot/prod/deploy/prod
C="docker compose --env-file /opt/seap/prod/.env"
$C stop backend
$C exec -T postgres psql -U seap -d postgres -c "DROP DATABASE seap WITH (FORCE)" -c "CREATE DATABASE seap OWNER seap"
zcat /opt/seap/prod/sauvegardes/postgres/daily/seap-AAAAMMJJ.sql.gz | $C exec -T postgres psql -U seap -d seap
$C start backend
```

Testez une restauration sur la recette au moins une fois : une sauvegarde jamais restaurée n'est pas une sauvegarde.

## 9. Administration courante

```bash
cd /opt/seap/_depot/prod/deploy/prod        # ou recette
C="docker compose --env-file /opt/seap/prod/.env"
$C ps                       # état des services
$C logs -f --tail 100 backend
$C restart backend
docker stats --no-stream    # mémoire utilisée
```

La console d'administration Keycloak n'est **pas** exposée sur Internet (seuls `/realms` et `/resources` le sont).
Pour une opération ponctuelle, utilisez l'outil en ligne de commande, par exemple pour réinitialiser un mot de passe :

```bash
$C exec keycloak /opt/keycloak/bin/kcadm.sh config credentials --server http://localhost:8080 --realm master --user admin
$C exec keycloak /opt/keycloak/bin/kcadm.sh set-password -r seap-plateforme --username superadmin --new-password 'NouveauMotDePasse'
```

Les comptes des organisations se gèrent depuis SEAP (module Accès), pas dans Keycloak.

## 10. Application mobile SEAP Terrain

L'adresse proposée par défaut est désormais `https://seap.inclusiveit.sn` (modifiable sur l'écran de connexion).
Pour une version de recette :

```bash
cd mobile/seap_terrain
flutter build apk --release --dart-define=SEAP_PORTAIL=https://recetteseap.inclusiveit.sn --dart-define=SEAP_ORGANISATION=demo
```

La clé de signature (`android/key.properties`, fichier `.jks`) reste sur votre Mac et n'est jamais versionnée :
sauvegardez-la à part, sans elle les mises à jour de l'application ne pourront plus être installées par-dessus.

## 11. Dépannage

| Symptôme | Piste |
|---|---|
| Le workflow échoue à « Clé SSH » | secrets `DEPLOY_HOST`, `DEPLOY_USER`, `DEPLOY_SSH_KEY` absents de l'environnement GitHub |
| `Permission denied (publickey)` | clé publique mal copiée dans `/home/deploy/.ssh/authorized_keys` |
| `permission denied ... docker.sock` | `usermod -aG docker deploy` oublié (se reconnecter ensuite) |
| Certificat absent, erreur TLS | DNS pas encore propagé, nuage Cloudflare orange, ou ports 80/443 fermés chez l'hébergeur : `docker logs seap-proxy` |
| « L'API ne répond pas » à la fin du déploiement | journal affiché dans le workflow ; souvent la mémoire : `docker stats`, `dmesg | grep -i oom` |
| Page de connexion Keycloak en erreur « Invalid redirect uri » | `SEAP_DOMAINE` différent de l'adresse ouverte dans le navigateur |
