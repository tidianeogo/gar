# GAR · Gestion axée sur les résultats

Socle exécutable de la plateforme GAR (version 0.1, novembre 2026).
Backend Java 21 / Spring Boot 3.3, frontend Angular 18, PostgreSQL 16, Keycloak 25, stockage objet S3 (MinIO ou SeaweedFS).

## Démarrer

Prérequis : Docker et Docker Compose.

```bash
docker compose up --build
```

| Service | Adresse |
|---|---|
| Portail GAR | http://localhost:18081 |
| API | http://localhost:18080 (santé : `/actuator/health`) |
| Keycloak (console : admin / admin) | http://localhost:18180 |
| Stockage S3 des pièces (SeaweedFS, clé gar / gar-minio-secret) | http://localhost:18333 |

Les ports de la machine hôte se changent dans le fichier `.env` en cas de conflit : toutes les adresses (Keycloak, API, portail) en sont dérivées. PostgreSQL est exposé sur le port 15432.
Le client Keycloak `gar-portail` des realms de démonstration accepte toute adresse de retour : à restreindre hors développement.

Au premier démarrage, le backend crée l'organisation de démonstration « demo » (variable `GAR_DEMO=true`),
et Keycloak importe les realms `gar-demo` et `gar-plateforme` depuis le dossier `keycloak/`.

Sur l'écran de connexion, saisir le code d'organisation **demo**, puis un des comptes ci-dessous.

### Comptes de démonstration (mot de passe : `demo`, développement uniquement)

| Identifiant | Profil | Ce qu'il voit / fait |
|---|---|---|
| `cprog` | Coordonnateur de programme (CPROG), aussi RPROG du programme 2 | Saisie du référentiel, contrôle AE/CP des cibles et contrôle du suivi |
| `rprog` | Responsable du programme 1 (RPROG) | Validation sectorielle du référentiel, arbitrage des cibles, validation du suivi |
| `raction` | Responsable des actions 1.1 et 1.2 (RACTION) | Référentiel de ses actions, pré-cibles, compléments, suivi trimestriel ; validation de 2e niveau des déclarations |
| `ractivite` | Chef du service réseaux | Validation de 1er niveau des activités 1.1.x et 1.2.x |
| `agent.physique` | Agent de suivi terrain | Saisie de l'avancement physique uniquement |
| `agent.financier` | Comptable | Saisie des décaissements uniquement |
| `cg` | Contrôle de gestion (CG) | Lecture de tout, référentiels, retour des saisies de performance, contestation |
| `cep` | Cellule d'études et de planification (CEP) | Saisie des cibles, retour des saisies de performance |
| `rfim` | RFIM / DAGE | Validation sectorielle du référentiel ministériel, lecture de tout |
| `dpb` | DGB / Direction de la programmation budgétaire (DPB) | Validation centrale et verrouillage du référentiel, entérinement des cibles, phases de campagne, ouverture et clôture des versions de suivi |
| `bailleur` | Partenaire financier | Lecture seule sur son périmètre |
| `admin.acces` | Administrateur des accès | Comptes, unités, affectations de rôles |
| `admin.fonctionnel` | Administrateur fonctionnel | Règles de calcul, niveaux, modèles de phasage, périodes, audit |
| `superadmin` (bouton « Console plateforme ») | Opérateur | Création et suspension des organisations clientes |

Le portefeuille de démonstration reproduit l'exemple du document de conception :
l'activité 1.2.1 « Déploiement de l'intranet sur 12 sites » est à 42,1 % d'APP pour 52 % de TCB (IEB 0,81, critique) à fin T3,
et une déclaration T4 à 47,5 % attend la validation de `ractivite`.

Le cadre de performance de démonstration couvre la chaîne Objectif général › Programme › Objectif spécifique › Action ›
Résultat attendu › Indicateur pondéré, une campagne CMR de l'année précédente en version LFI, la campagne de l'année en
version initiale, et le suivi trimestriel de l'année (V0 à V2 clôturées, V3 ouverte : action 1.2 soumise, action 1.1 en brouillon).

### Développement sans Docker

```bash
# PostgreSQL local (base gar / utilisateur gar / mot de passe gar) et Keycloak sur le port 8180
cd backend && GAR_DEMO=true GAR_MINIO_ENABLED=false mvn spring-boot:run
cd frontend && npm ci && npx ng serve        # http://localhost:4200
cd backend && mvn test                        # tests d'intégration (base gar_test)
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

## Cadre de performance (cahier des charges GAR V1.1)

Menu **Cadre de performance** du portail, API `/api/performance` :

| Écran | Contenu |
|---|---|
| E-00 Tableau de bord de la performance | État des référentiels, avancement du CMR, appréciation de la version de suivi courante |
| E-01 Référentiels du CMR | Objectifs généraux et spécifiques, résultats attendus, indicateurs (format, sens, périodicité, poids) ; brouillon › soumis › validé, obsolescence, pas d'auto-validation |
| E-02 / E-03 CMR | Campagne par exercice (cadre stratégique, versions initiale, actualisée, PLF, LFI), cibles N+1 à N+3 et compléments par action, crédits lus depuis le budget |
| E-04 Suivi de la performance | Versions V0 à V4 (règles PERF-01 à PERF-14), prévu / réalisé par trimestre, prévisions AE/CP, appréciation Efficacité · Efficience · Cohérence |

Ce qui est conservé du socle : l'arbre Programme › Action › Activité et ses pondérations, le suivi de la réalisation
(phases et jalons pondérés, APP) et le suivi des décaissements (engagé, liquidé, payé, TCB, IEB) avec leur double validation.
L'exécution budgétaire du suivi de performance (AE engagées, CP consommés, crédits LFI et ouverts) est lue de ces saisies.

**Crédits AE / CP.** Chaque ligne budgétaire porte des AE et des CP (initiaux = LFI, révisés = ouverts). Le cadre de
performance n'en garde aucune copie : il les relit à chaque affichage via l'interface `SourceCredits`
(aujourd'hui les lignes budgétaires de GAR, demain l'API du micro-service Crédit), au niveau de l'action et consolidés
au niveau du programme. Dans le CMR, ils s'affichent au-dessus des cibles, alignés sur les exercices N à N+3, en saisie
comme en consultation. Dans le suivi, les contrôles PERF-02 et PERF-03 portent séparément sur les AE et les CP.

## Circuits de validation (RACI)

| Processus | Proposition / saisie | Contrôle / consolidation | Validation / décision |
|---|---|---|---|
| Référentiels CMR (PO-PERF-01/02) | CPROG, RACTION (et CEP, CG) | RPROG du programme ou DAGE : validation sectorielle | DGB / DPB : validation centrale, publication, verrouillage de l'exercice |
| Cibles du PAP (PO-PERF-05) | RACTION : pré-cibles | CPROG : cohérence avec les AE / CP | RPROG : arbitrage (cibles retenues) › DGB / DPB : entérinement |
| Suivi trimestriel (PO-PERF-06) | DGB / DPB : ouverture et clôture des versions ; RACTION : saisie | CPROG : complétude et écarts | RPROG : validation |

Un acteur ne franchit jamais une étape sur sa propre saisie ni deux étapes consécutives du même circuit.

## Appréciation de la performance (ratios UEMOA)

Paramétrable dans **Paramétrage › Règles de calcul** :

| Axe | Formule | Appréciation |
|---|---|---|
| Efficacité | Teff d'un indicateur = réalisé cumulé / cible de la période × 100 (croissant), cible / réalisé × 100 (décroissant), (réalisé − V0) / (cible − V0) × 100 si V0 non nulle ; Teff de l'action = moyenne pondérée par le poids des indicateurs | ≥ 100 % efficace · 80 à 100 % partiellement efficace · < 80 % non efficace |
| Taux financier | Tfin = crédits consommés / crédits de référence × 100, en CP (base par défaut) et en AE | — |
| Efficience | Indice = Teff / Tfin | ≥ 1 efficient · < 1 non efficient |
| Cohérence | Δ = Teff − Tfin (points) | \|Δ\| ≤ 10 cohérent · Δ < −15 sur-consommation sans résultat (alerte critique) · Δ > +15 sous-consommation avec bon résultat (alerte de sincérité / trésorerie) · entre 10 et 15 à surveiller |

## Choix par défaut à valider

Ces options sont actives par défaut, modifiables dans **Paramétrage › Règles de calcul**, et signalées par le badge
« Choix par défaut à valider » :

| Paramètre | Valeur par défaut |
|---|---|
| Bornes de l'IEB | vigilance 0,85 · aligné 0,95 · haut 1,05 (la présentation laissait 0,95–1,00 non classé) |
| Pondération de l'APP au parent | double APP : stratégique (poids) pour l'affichage, budgétaire pour l'IEB |
| Définition du consommé | montant payé (l'engagé reste affiché) |
| Budget de référence (TCB, IEB) | CP ouverts (révisés) ; les AE servent au suivi des engagements |
| Périodicité | trimestrielle |
| Niveau de saisie | niveau le plus bas (Activité) |
| Saisie mobile hors ligne | prévue, pas encore livrée dans le socle |
| Isolement des organisations | mutualisé (base dédiée et instance dédiée enregistrées, pas encore servies) |
| Realms Keycloak | un realm par organisation |
| Dénominateur du taux d'exécution financière Tfin | crédits budgétisés pour la période (prévisionnel cumulé du trimestre) ; option : crédits ouverts de l'exercice |

## Prochaines étapes proposées

1. Dépôt des pièces directement vers MinIO par URL présignée (pour les gros fichiers) et antivirus.
2. Application mobile hors ligne pour les constats terrain (photos géolocalisées).
3. Exports du CMR et des rapports trimestriels de performance (Excel, PDF) ; client de l'API du micro-service Crédit du SIGIF (`SourceCredits`).
4. Sécurité au niveau des lignes PostgreSQL (RLS) en plus du filtrage applicatif ; double authentification pour les rôles d'administration.
5. Exports (Excel, PDF) et connecteurs vers Metabase ou Superset.
6. Tests de charge (Gatling) sur le scénario de fin de période à 2000 utilisateurs.

## Déploiement (recette et production)

**Pour l'instant, GAR se déploie uniquement en local** (`docker compose up --build`, voir « Démarrer ») en attendant
l'installation des serveurs de recette et de production. Le job de déploiement du workflow est désactivé tant que la
variable de dépôt `DEPLOIEMENT_ACTIF` ne vaut pas `true` ; les tests et la construction des images continuent de tourner.
En attendant, les domaines pointent vers la machine locale : ajouter dans `/etc/hosts`

```
127.0.0.1  gar.inclusiveit.sn recettegar.inclusiveit.sn
```

puis mettre `GAR_HOTE=gar.inclusiveit.sn` dans `.env` (voir `.env.example`) et ouvrir http://gar.inclusiveit.sn:18081.
Adresses cibles des futurs serveurs :

| Environnement | Adresse | Branche |
|---|---|---|
| Recette | https://recettegar.inclusiveit.sn | `recette` |
| Production | https://gar.inclusiveit.sn | `main` |

Chaque fusion sur `recette` ou `main` lance les tests, construit les images (GitHub Packages) et les déploie par SSH
(`.github/workflows/deploiement.yml`). Fichiers Docker dédiés : `deploy/recette/` et `deploy/prod/`, HTTPS automatique
par Caddy (`deploy/proxy/`), sauvegarde quotidienne de PostgreSQL et des pièces en production.
Installation des serveurs, DNS, pare-feu et secrets : **[deploy/GUIDE-INSTALLATION-SERVEUR.md](deploy/GUIDE-INSTALLATION-SERVEUR.md)**.

## Sécurité

Les mots de passe `demo`, `admin` et les secrets du fichier `docker-compose.yml` servent uniquement au développement.
En recette et en production (`deploy/`) : Keycloak en mode `start` derrière HTTPS, secrets aléatoires dans `/opt/gar/<env>/.env` sur le serveur (jamais dans le dépôt), `GAR_DEMO=false` en production.
Ne versionnez jamais `.env`, la clé de signature Android (`*.jks`, `key.properties`) ni aucun mot de passe : le `.gitignore` les exclut.
