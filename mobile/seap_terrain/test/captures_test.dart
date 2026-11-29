// Captures d'écran des principaux écrans, avec les vraies polices.
// Générer : flutter test test/captures_test.dart --update-goldens
@Tags(['captures'])
library;

import 'dart:convert';
import 'dart:io';

import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:material_ui/material_ui.dart';
import 'package:seap_terrain/app.dart';
import 'package:seap_terrain/auth/authentification.dart';
import 'package:seap_terrain/data/base_locale.dart';
import 'package:seap_terrain/data/modeles.dart';
import 'package:seap_terrain/theme.dart';
import 'package:seap_terrain/ui/ecran_connexion.dart';
import 'package:seap_terrain/ui/ecran_constat.dart';
import 'package:seap_terrain/ui/ecran_file.dart';
import 'package:seap_terrain/ui/ecran_taches.dart';
import 'package:sqflite_common_ffi/sqflite_ffi.dart';

import 'synchro_test.dart' show FauxServeur;

Future<void> chargerPolices() async {
  final manifeste = jsonDecode(await rootBundle.loadString('FontManifest.json')) as List;
  for (final f in manifeste) {
    final l = FontLoader(f['family'] as String);
    for (final a in f['fonts'] as List) {
      l.addFont(rootBundle.load(a['asset'] as String));
    }
    await l.load();
  }
  // Icônes Material du SDK
  final icones = File('${Platform.environment['FLUTTER_ROOT'] ?? '/opt/sdk/flutter'}'
      '/bin/cache/artifacts/material_fonts/MaterialIcons-Regular.otf');
  if (icones.existsSync()) {
    await (FontLoader('MaterialIcons')..addFont(Future.value(ByteData.sublistView(icones.readAsBytesSync())))).load();
  }
}

class _AuthDemo extends Authentification {
  _AuthDemo() {
    config = ConfigServeur(
      portailUrl: 'https://seap.demo.sn',
      apiUrl: 'https://api.seap.demo.sn',
      keycloakUrl: 'https://auth.seap.demo.sn',
      clientId: 'seap-portail',
      organisationCode: 'demo',
      organisationNom: 'Agence de démonstration',
      realm: 'seap-demo',
    );
    nomAgent = 'Awa Ndiaye · agent de suivi terrain';
  }
  @override
  bool get aUneSession => true;
}

void main() {
  sqfliteFfiInit();

  Future<EtatApp> preparer(WidgetTester tester, {bool enLigne = false}) async {
    late EtatApp etat;
    await tester.runAsync(() async {
      await chargerPolices();
      final base = await BaseLocale.ouvrir(inMemoryDatabasePath, fabrique: databaseFactoryFfiNoIsolate);
      final s = FauxServeur()..statut = 'BROUILLON';
      final f = s.fiche(app: 59);
      await base.remplacerTaches([
        {'noeudId': FauxServeur.noeud, 'code': '1.2.1', 'libelle': 'Déploiement de l\'intranet sur 12 sites',
          'chemin': '1 Infrastructures › 1.2 Connectivité', 'type': 'AVANCEMENT', 'statut': 'BROUILLON'},
        {'noeudId': 'n-122', 'code': '1.2.2', 'libelle': 'Raccordement fibre des sites régionaux',
          'chemin': '1 Infrastructures › 1.2 Connectivité', 'type': 'AVANCEMENT', 'statut': 'A_SAISIR'},
        {'noeudId': 'n-113', 'code': '1.1.3', 'libelle': 'Réhabilitation du centre de données',
          'chemin': '1 Infrastructures › 1.1 Hébergement', 'type': 'AVANCEMENT', 'statut': 'SOUMISE'},
      ]);
      await base.enregistrerFiche(FicheAvancement.fromJson(f));
      await base.enregistrerFiche(FicheAvancement.fromJson({
        ...f, 'noeudId': 'n-122', 'noeud': '1.2.2 · Raccordement fibre', 'statut': 'A_SAISIR', 'appPrecedent': 18.0,
        'appDeclare': null,
      }));
      await base.enregistrerFiche(FicheAvancement.fromJson({
        ...f, 'noeudId': 'n-113', 'noeud': '1.1.3 · Centre de données', 'statut': 'SOUMISE', 'appDeclare': 81.5,
        'modifiable': false,
      }));
      await base.enregistrerConstat(Constat(
        id: 'c-1',
        noeudId: FauxServeur.noeud,
        periodeId: FauxServeur.periode,
        libelleNoeud: '1.2.1 · Déploiement de l\'intranet sur 12 sites',
        taux: {FauxServeur.phEtudes: 100},
        jalons: {FauxServeur.jalonA, FauxServeur.jalonB},
        commentaire: '8 sites raccordés sur 12. Retard à Kaolack : matériel livré la semaine dernière.',
        soumettre: true,
        etat: EtatConstat.enAttente,
        creeLe: DateTime.now(),
        modifieLe: DateTime.now().subtract(const Duration(minutes: 12)),
      ));
      await base.enregistrerConstat(Constat(
        id: 'c-2',
        noeudId: 'n-122',
        periodeId: FauxServeur.periode,
        libelleNoeud: '1.2.2 · Raccordement fibre des sites régionaux',
        taux: {FauxServeur.phEtudes: 100},
        jalons: {FauxServeur.jalonA},
        commentaire: '',
        soumettre: true,
        etat: EtatConstat.erreur,
        erreur: 'Un jalon franchi exige une preuve : joignez un procès-verbal, une photo ou un rapport avant de soumettre',
        creeLe: DateTime.now(),
        modifieLe: DateTime.now().subtract(const Duration(hours: 3)),
      ));
      etat = EtatApp(auth: _AuthDemo(), base: base, dossierPhotos: Directory.systemTemp.path);
      etat.enLigne = enLigne;
      etat.synchro.derniereSynchro = DateTime.now().subtract(const Duration(hours: 2));
    });
    return etat;
  }

  Future<void> capture(WidgetTester tester, EtatApp etat, Widget ecran, String nom) async {
    tester.view.physicalSize = const Size(1080, 2280);
    tester.view.devicePixelRatio = 2.625;
    addTearDown(tester.view.reset);
    await tester.pumpWidget(Services(
      etat: etat,
      child: MaterialApp(debugShowCheckedModeBanner: false, theme: Seap.theme(), home: ecran),
    ));
    for (var i = 0; i < 6; i++) {
      await tester.runAsync(() => Future<void>.delayed(const Duration(milliseconds: 50)));
      await tester.pump(const Duration(milliseconds: 100));
    }
    await expectLater(find.byType(MaterialApp), matchesGoldenFile('../captures/$nom.png'));
  }

  testWidgets('connexion', (t) async => capture(t, await preparer(t), const EcranConnexion(), '1-connexion'));
  testWidgets('taches', (t) async => capture(t, await preparer(t), const EcranTaches(), '2-activites-hors-ligne'));
  testWidgets('constat', (t) async =>
      capture(t, await preparer(t), const EcranConstat(noeudId: FauxServeur.noeud), '3-constat'));
  testWidgets('file', (t) async => capture(t, await preparer(t), const EcranFile(), '4-file-envoi'));
}
