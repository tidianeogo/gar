# SEAP · Suivi-évaluation axé sur les résultats

Socle exécutable de la plateforme SEAP (version 0.1, novembre 2026).
Backend Java 21 / Spring Boot 3.3, frontend Angular 18, PostgreSQL 16, Keycloak 25, stockage objet S3 (MinIO ou SeaweedFS).

## Démarrer

Prérequis : Docker et Docker Compose.

```bash
docker compose up --build
```

| Service | Adresse |
|---|---|
| Portail SEAP | http://localhost:18081 |
| API | http://localhost:18080 (santé : `/actuator/health`) |
| Keycloak (console : admin / admin) | http://localhost:18180 |
| Stockage S3 des pièces (SeaweedFS, clé seap / seap-minio-secret) | http://localhost:18333 |

Les ports de la machine hôte se changent dans le fichier `.env` en cas de conflit : toutes les adresses (Keycloak, API, portail) en sont dérivées. PostgreSQL est exposé sur le port 15432.
Le client Keycloak `seap-portail` des realms de démonstration accepte toute adresse de retour : à restreindre hors développement.

Au premier démarrage, le backend crée l'organisation de démonstration « demo » (variable `SEAP_DEMO=true`),
et Keycloak importe les realms `seap-demo` et `seap-plateforme` depuis le dossier `keycloak/`.

Sur l'écran de connexion, saisir le code d'organisation **demo**, puis un des comptes ci-dessous.

### Comptes de démonstration (mot de passe : `demo`, développement uniquement)

| Identifiant | Profil | Ce qu'il voit / fait |
|---|---|---|
| `decideur` | Directrice générale | Tableau de bord du portefeuille, vue descendante complète |
| `chef.programme` | Chef de programme 1 | Pilotage du programme, planification |
| `resp.action` | Responsable de l'action 1.2 | Validation de 2e niveau |
| `resp.activite` | Chef du service réseaux | Validation de 1er niveau des activités 1.1.x et 1.2.x |
| `agent.physique` | Agent de suivi terrain | Saisie de l'avancement physique uniquement |
| `agent.financier` | Comptable | Saisie des décaissements uniquement |
| `controleur` | Contrôleuse S&E | Lecture de tout, contestation |
| `bailleur` | Partenaire financier | Lecture seule sur son périmètre |
| `admin.acces` | Administrateur des accès | Comptes, unités, affectations de rôles |
| `admin.fonctionnel` | Administrateur fonctionnel | Règles de calcul, niveaux, modèles de phasage, périodes, audit |
| `superadmin` (bouton « Console plateforme ») | Opérateur | Création et suspension des organisations clientes |

Le portefeuille de démonstration reproduit l'exemple du document de conception :
l'activité 1.2.1 « Déploiement de l'intranet sur 12 sites » est à 42,1 % d'APP pour 52 % de TCB (IEB 0,81, critique) à fin T3,
et une déclaration T4 à 47,5 % attend la validation de `resp.activite`.

### Développement sans Docker

```bash
# PostgreSQL local (base seap / utilisateur seap / mot de passe seap) et Keycloak sur le port 8180
cd backend && SEAP_DEMO=true SEAP_MINIO_ENABLED=false mvn spring-boot:run
cd frontend && npm ci && npx ng serve        # http://localhost:4200
cd backend && mvn test                        # tests d'intégration (base seap_test)
```

## Architecture

```
frontend/   Angular (composants autonomes, signaux) — keycloak-js, configuration chargée à l'exécution (config.json)
backend/    Spring Boot — un seul déployable, découpé en modules :
  plateforme/   organisations clientes, un realm Keycloak par organisation, provisionnement
  acces/        comptes, unités organisationnelles, rôles métier, affectations, périmètres (module d'administration des accès)
  parametrage/  niveaux de l'arbre, modèles de phasage, paramètres de calcul, périodes (module d'administration fonctionnelle)
  resultats/    chaîne Programme → Action → Activité, phases, jalons, lignes budgétaires
  saisie/       déclarations d'avancement et de décaissement, circuit de validation, pièces (MinIO)
  calcul/       consolidations APP / TCB / IEB, contrôles de cohérence et alertes, tableaux de bord
  commun/       multi-organisation, journal d'audit chaîné, erreurs
keycloak/   realms importés au démarrage (démonstration)
```

Points clés :

- **Multi-organisation** : chaque table porte `tenant_id`, filtré automatiquement par Hibernate à partir du realm du jeton.
  Un jeton d'une organisation ne peut jamais lire les données d'une autre.
- **Hiérarchie** : arbre des résultats en chemin matérialisé ; un rôle affecté sur un nœud vaut pour ses descendants.
  Vue descendante (tableau de bord, arbre) et vue ascendante (« Ma contribution »).
  Les ancêtres d'un nœud affecté sont visibles en lecture agrégée seulement.
- **Deux agents indépendants** : l'agent physique ne voit pas les décaissements et inversement ;
  l'incompatibilité « agent physique / agent financier sur un même nœud » est contrôlée à l'affectation (paramétrable).
  Les deux saisies sont corrélées à la validation (IEB provisoire) et dans l'écran Corrélation.
- **Calcul** : APP = Σ Pi × Ai ; au parent, APP stratégique (poids) et APP budgétaire (budget), TCB = Σ consommé / Σ budget,
  IEB = APP budgétaire / TCB. Les pourcentages ne sont jamais moyennés. Les consolidations sont recalculées après chaque
  validation (asynchrone, verrou par organisation) et les tableaux de bord lisent ces résultats précalculés, ce qui garde
  des temps de réponse stables de 100 à 2000 utilisateurs.
- **Contrôles de cohérence** : IEB hors bande, décaissement sans progression, progression sans décaissement,
  écart au planning, saisie manquante.
- **Traçabilité** : journal d'audit chaîné par empreinte SHA-256 (vérification d'intégrité dans l'écran Journal d'audit),
  périodes clôturées figées, contestation par nouvelle version.

## Choix par défaut à valider

Ces options sont actives par défaut, modifiables dans **Paramétrage › Règles de calcul**, et signalées par le badge
« Choix par défaut à valider » :

| Paramètre | Valeur par défaut |
|---|---|
| Bornes de l'IEB | vigilance 0,85 · aligné 0,95 · haut 1,05 (la présentation laissait 0,95–1,00 non classé) |
| Pondération de l'APP au parent | double APP : stratégique (poids) pour l'affichage, budgétaire pour l'IEB |
| Définition du consommé | montant payé (l'engagé reste affiché) |
| Budget de référence | budget révisé |
| Périodicité | trimestrielle |
| Niveau de saisie | niveau le plus bas (Activité) |
| Saisie mobile hors ligne | prévue, pas encore livrée dans le socle |
| Isolement des organisations | mutualisé (base dédiée et instance dédiée enregistrées, pas encore servies) |
| Realms Keycloak | un realm par organisation |

## Prochaines étapes proposées

1. Dépôt des pièces directement vers MinIO par URL présignée (pour les gros fichiers) et antivirus.
2. Application mobile hors ligne pour les constats terrain (photos géolocalisées).
3. Indicateurs GAR au-delà de l'avancement : dictionnaire d'indicateurs, cibles, réalisations, règles d'agrégation.
4. Sécurité au niveau des lignes PostgreSQL (RLS) en plus du filtrage applicatif ; double authentification pour les rôles d'administration.
5. Exports (Excel, PDF) et connecteurs vers Metabase ou Superset.
6. Tests de charge (Gatling) sur le scénario de fin de période à 2000 utilisateurs.

## Déploiement (recette et production)

| Environnement | Adresse | Branche |
|---|---|---|
| Recette | https://recetteseap.inclusiveit.sn | `recette` |
| Production | https://seap.inclusiveit.sn | `main` |

Chaque fusion sur `recette` ou `main` lance les tests, construit les images (GitHub Packages) et les déploie par SSH
(`.github/workflows/deploiement.yml`). Fichiers Docker dédiés : `deploy/recette/` et `deploy/prod/`, HTTPS automatique
par Caddy (`deploy/proxy/`), sauvegarde quotidienne de PostgreSQL et des pièces en production.
Installation des serveurs, DNS, pare-feu et secrets : **[deploy/GUIDE-INSTALLATION-SERVEUR.md](deploy/GUIDE-INSTALLATION-SERVEUR.md)**.

## Sécurité

Les mots de passe `demo`, `admin` et les secrets du fichier `docker-compose.yml` servent uniquement au développement.
En recette et en production (`deploy/`) : Keycloak en mode `start` derrière HTTPS, secrets aléatoires dans `/opt/seap/<env>/.env` sur le serveur (jamais dans le dépôt), `SEAP_DEMO=false` en production.
Ne versionnez jamais `.env`, la clé de signature Android (`*.jks`, `key.properties`) ni aucun mot de passe : le `.gitignore` les exclut.
