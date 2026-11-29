# SEAP Terrain · application mobile

Saisie **hors ligne** des constats terrain (avancement physique), synchronisée avec l'API SEAP au retour du réseau.
Flutter 3.50 / Dart 3.14. Livré pour Android ; le code est prêt pour iOS (identifiant `sn.seap.terrain`,
permissions caméra et localisation, schéma de retour de connexion déjà déclarés dans `ios/Runner/Info.plist`).

## Ce que fait l'application

| Écran | Rôle |
|---|---|
| Connexion | Adresse du portail SEAP + code d'organisation, puis connexion Keycloak dans le navigateur du téléphone (code d'autorisation + PKCE, realm de l'organisation, client `seap-portail`). |
| Mes activités | Activités d'avancement physique affectées à l'agent (`GET /api/saisies/taches`), avec l'état serveur et l'état local. Bandeau en ligne / hors ligne, dernière synchro, nombre de constats à envoyer ou refusés. |
| Constat | Taux par phase (curseur) ou jalons franchis (cases), APP estimé en direct (Σ poids × taux, même formule que le serveur), photos prises à l'appareil avec position GPS (le GPS marche sans réseau), commentaire, option « soumettre au validateur ». Contrôle local de la preuve exigée par un jalon. |
| File d'envoi | Tous les constats du téléphone : brouillon local, à synchroniser, synchronisé, refusé (avec le message du serveur). |

Une fois l'organisation choisie, l'application s'ouvre et se saisit **sans réseau ni session**. Le jeton n'est demandé qu'à la synchronisation.

## Synchronisation

Déclenchée au retour du réseau, au retour dans l'application, toutes les 5 minutes quand l'application est ouverte, ou à la main (bouton, tirer vers le bas).

1. **Envoi** de chaque constat en file, du plus ancien au plus récent :
   `PUT /api/saisies/avancement` (brouillon) → `POST /api/pieces` pour chaque photo (`objetType=AVANCEMENT`, latitude, longitude) → `POST /api/saisies/avancement/{id}/soumettre` si demandé.
   Chaque étape réussie est enregistrée avant la suivante : une coupure au milieu reprend sans redéposer les photos déjà parties.
   Si la soumission est passée mais que la réponse s'est perdue, le constat est reconnu comme envoyé.
2. **Téléchargement** des tâches et des fiches d'avancement (phases, jalons, taux précédents) pour travailler hors ligne.

Erreurs : réseau absent → le constat reste en file ; refus du serveur (période fermée, déclaration déjà soumise, preuve manquante…) → constat « refusé » avec le message, à corriger puis renvoyer ; session expirée → bandeau « Se reconnecter », rien n'est perdu.

Les constats synchronisés et leurs photos sont purgés du téléphone après 30 jours.

## Installer l'APK

`seap-terrain-0.1.0-arm64.apk` (19 Mo, la plupart des téléphones depuis 2017) ou `seap-terrain-0.1.0.apk` (universel, 53 Mo) : Android 7.0 (API 24) ou plus récent. Copier le fichier sur le téléphone et l'ouvrir
(autoriser « Installer des applications inconnues » pour le gestionnaire de fichiers ou le navigateur).

## Tester avec le socle SEAP en local

Le téléphone doit joindre le portail, l'API et Keycloak **à la même adresse que celle inscrite dans les jetons** :
`localhost` ne convient donc pas.

1. Téléphone et ordinateur sur le même Wi-Fi. Dans le `.env` du socle : `SEAP_HOTE=<adresse IP de l'ordinateur>` (par exemple `192.168.1.20`).
2. `docker compose up -d --build` (recrée Keycloak et l'API avec la nouvelle adresse).
   Le portail web reste à ouvrir sur **http://localhost:18081** depuis l'ordinateur : keycloak-js exige un contexte sécurisé (HTTPS ou localhost), il ne fonctionne pas sur `http://<IP>`.
3. Dans l'application : portail `http://192.168.1.20:18081`, organisation `demo`, compte `agent.physique` / `demo`.

L'application lit `config.json` du portail pour trouver l'API et Keycloak, puis `GET /api/public/organisations/{code}` pour le realm.
Le HTTP en clair est autorisé pour ces essais ; en production, servir le portail, l'API et Keycloak en HTTPS.

Les dépôts de photos exigent le stockage S3 (SeaweedFS ou MinIO) du socle.

## Changements côté serveur

- `KeycloakAdminClient` : les realms des nouvelles organisations acceptent aussi le retour `sn.seap.terrain:/oauth2redirect`
  (les realms de démonstration acceptent déjà toute adresse). Pour une organisation créée avant ce changement, ajouter cette adresse
  aux « Valid redirect URIs » du client `seap-portail` dans la console Keycloak.
- `docker-compose.yml` : variable `SEAP_HOTE` (par défaut `localhost`) pour les adresses publiques.

## Construire

```bash
flutter pub get
flutter analyze
flutter test                       # 9 tests de synchronisation + 4 captures d'écran (test/captures_test.dart)
flutter build apk --release        # build/app/outputs/flutter-apk/app-release.apk
```

Signature : `android/key.properties` (non versionné) pointe vers le magasin de clés. Sans ce fichier, l'APK est signé avec la clé de débogage.
**Toutes les mises à jour doivent être signées avec la même clé** : conserver `signature/seap-terrain.jks` et ses mots de passe en lieu sûr.

iOS (plus tard, sur un Mac avec Xcode) : `flutter build ipa` après avoir renseigné l'équipe de signature Apple.

## Structure

```
lib/
  main.dart, app.dart        démarrage, état global (réseau, synchro automatique)
  theme.dart                 système visuel du portail (encre #0E0E47, cyan → violet, Jost + Atkinson Hyperlegible, angles droits)
  auth/authentification.dart Keycloak via flutter_appauth, jetons dans le stockage chiffré (Keystore / Trousseau)
  data/api.dart              client de l'API SEAP
  data/base_locale.dart      SQLite : tâches, fiches, constats, photos
  data/modeles.dart          modèles alignés sur SaisieVues
  sync/synchro.dart          envoi rejouable + téléchargement
  ui/                        écrans
test/                        tests de synchronisation (faux serveur), captures
```

## Limites de cette version (0.1)

- Avancement physique seulement (profil agent physique). Les décaissements restent sur le portail web.
- Synchronisation quand l'application est ouverte ; pas encore de synchronisation en arrière-plan (WorkManager).
- Session Keycloak de démonstration : 1 h d'inactivité. Après une longue journée hors ligne, l'agent se reconnecte avant
  d'envoyer (ses constats restent sur le téléphone). Pour des missions de plusieurs jours, activer les jetons hors ligne
  (`offline_access`) dans Keycloak et l'application.
- Les photos sont redimensionnées à 2048 px (qualité 78) pour limiter les données mobiles.
