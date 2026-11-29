import 'dart:convert';
import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:seap_terrain/data/api.dart';
import 'package:seap_terrain/data/base_locale.dart';
import 'package:seap_terrain/data/modeles.dart';
import 'package:seap_terrain/sync/synchro.dart';
import 'package:sqflite_common_ffi/sqflite_ffi.dart';

/// Faux serveur SEAP en mémoire, qui reproduit les règles du SaisieService
/// utiles à la synchronisation (brouillon, pièces, soumission, statuts non modifiables).
class FauxServeur {
  final appels = <String>[];
  final corpsPut = <Map<String, dynamic>>[];
  final pieces = <Map<String, String>>[];
  String statut = 'A_SAISIR';
  String? declId;
  int coupureApresPieces = -1; // coupe le réseau quand ce nombre de pièces est atteint
  bool refuserPut = false;
  bool jetonInvalide = false;

  static const noeud = 'n-121';
  static const periode = 'p-t4';
  static const phEtudes = 'ph-1';
  static const phBuild = 'ph-3';
  static const jalonA = 'j-a';
  static const jalonB = 'j-b';

  Map<String, dynamic> fiche({double? app}) => {
        'id': declId,
        'noeudId': noeud,
        'noeud': '1.2.1 · Déploiement de l\'intranet sur 12 sites',
        'periodeId': periode,
        'periode': 'T4 2026',
        'statut': statut,
        'version': 1,
        'commentaire': null,
        'appDeclare': app,
        'appPrecedent': 42.1,
        'phases': [
          {
            'phaseId': phEtudes, 'code': 'P1', 'libelle': 'Études', 'poids': 10, 'tauxPrecedent': 100, 'taux': 100,
            'mode': 'ESTIME', 'jalons': []
          },
          {
            'phaseId': phBuild, 'code': 'P3', 'libelle': 'Réalisation', 'poids': 70, 'tauxPrecedent': 40, 'taux': 40,
            'mode': 'JALONS',
            'jalons': [
              {'id': jalonA, 'libelle': '4 sites', 'poidsDansPhase': 40, 'datePrevue': '2026-09-30', 'preuveRequise': false,
                'franchiAvant': true, 'franchi': true},
              {'id': jalonB, 'libelle': '8 sites', 'poidsDansPhase': 30, 'datePrevue': '2026-12-15', 'preuveRequise': true,
                'franchiAvant': false, 'franchi': false},
            ]
          },
        ],
        'validations': [],
        'pieces': pieces.map((p) => {'id': p['id']}).toList(),
        'modifiable': statut == 'A_SAISIR' || statut == 'BROUILLON',
      };

  http.Response _json(Object o, [int s = 200]) =>
      http.Response.bytes(utf8.encode(jsonEncode(o)), s, headers: {'content-type': 'application/json'});

  http.Response _pb(int s, String detail) => _json({'status': s, 'detail': detail}, s);

  MockClient client() => MockClient((r) async {
        final cle = '${r.method} ${r.url.path}';
        appels.add(cle);
        if (jetonInvalide) return _pb(401, 'Unauthorized');
        if (r.headers['Authorization'] != 'Bearer JETON') return _pb(401, 'Unauthorized');
        switch (cle) {
          case 'GET /api/saisies/taches':
            return _json([
              {'noeudId': noeud, 'code': '1.2.1', 'libelle': 'Déploiement de l\'intranet sur 12 sites',
                'chemin': '1 Infrastructures › 1.2 Connectivité', 'type': 'AVANCEMENT', 'declId': declId, 'statut': statut,
                'limite': '2027-01-15'},
              {'noeudId': noeud, 'code': '1.2.1', 'libelle': 'x', 'type': 'DECAISSEMENT', 'statut': 'A_SAISIR'},
            ]);
          case 'GET /api/saisies/avancement':
            return _json(fiche());
          case 'PUT /api/saisies/avancement':
            if (refuserPut) return _pb(409, 'La période T4 2026 n\'est pas ouverte à la saisie');
            if (!(statut == 'A_SAISIR' || statut == 'BROUILLON')) {
              return _pb(409, 'La déclaration est soumise : elle n\'est plus modifiable');
            }
            corpsPut.add(jsonDecode(r.body) as Map<String, dynamic>);
            declId ??= 'd-1';
            statut = 'BROUILLON';
            return _json(fiche(app: 75));
          case 'POST /api/pieces':
            if (pieces.length == coupureApresPieces) throw const SocketException('Réseau perdu');
            final corps = latin1.decode(r.bodyBytes);
            String champ(String n) {
              final m = RegExp('name="$n"\\r\\n\\r\\n([^\\r]*)').firstMatch(corps);
              return m?.group(1) ?? '';
            }
            final id = 'pc-${pieces.length + 1}';
            pieces.add({
              'id': id,
              'objetType': champ('objetType'),
              'objetId': champ('objetId'),
              'latitude': champ('latitude'),
              'longitude': champ('longitude'),
            });
            return _json({'id': id, 'nomFichier': 'x.jpg', 'empreinteSha256': 'abc'});
        }
        if (r.method == 'POST' && r.url.path == '/api/saisies/avancement/$declId/soumettre') {
          statut = 'SOUMISE';
          return _json(fiche(app: 75));
        }
        return _pb(404, 'Introuvable $cle');
      });
}

void main() {
  sqfliteFfiInit();
  late BaseLocale base;
  late FauxServeur serveur;
  late Synchro synchro;
  late Directory tmp;
  var jetonOk = true;

  Future<String?> jeton({bool forcer = false}) async => jetonOk ? 'JETON' : null;

  Future<Constat> constat({bool soumettre = true, int photos = 2, String id = 'c-1'}) async {
    final c = Constat(
      id: id,
      noeudId: FauxServeur.noeud,
      periodeId: FauxServeur.periode,
      libelleNoeud: '1.2.1 · Déploiement',
      taux: {FauxServeur.phEtudes: 100},
      jalons: {FauxServeur.jalonA, FauxServeur.jalonB},
      commentaire: '8 sites raccordés, constaté sur place',
      soumettre: soumettre,
      etat: EtatConstat.enAttente,
      creeLe: DateTime.now(),
      modifieLe: DateTime.now(),
    );
    await base.enregistrerConstat(c);
    for (var i = 0; i < photos; i++) {
      final f = File('${tmp.path}/$id-$i.jpg')..writeAsBytesSync(List.filled(2048, i));
      await base.ajouterPhoto(Photo(
        id: '$id-ph$i',
        constatId: id,
        chemin: f.path,
        latitude: 14.6928 + i / 1000,
        longitude: -17.4467,
        priseLe: DateTime.now().add(Duration(seconds: i)),
      ));
    }
    return c;
  }

  setUp(() async {
    tmp = await Directory.systemTemp.createTemp('seap');
    base = await BaseLocale.ouvrir(inMemoryDatabasePath, fabrique: databaseFactoryFfiNoIsolate);
    serveur = FauxServeur();
    jetonOk = true;
    synchro = Synchro(
      base: base,
      api: SeapApi(baseUrl: 'https://api.seap.test', jeton: jeton, client: serveur.client()),
    );
  });

  tearDown(() async {
    await base.fermer();
    await tmp.delete(recursive: true);
  });

  test('envoie le brouillon, les photos géolocalisées puis soumet, et télécharge les fiches', () async {
    await constat();
    final b = await synchro.synchroniser();

    expect(b.envoyes, 1);
    expect(b.restants, 0);
    expect(serveur.appels.take(4), [
      'PUT /api/saisies/avancement',
      'POST /api/pieces',
      'POST /api/pieces',
      'POST /api/saisies/avancement/d-1/soumettre',
    ]);
    final put = serveur.corpsPut.single;
    expect(put['noeudId'], FauxServeur.noeud);
    expect(put['periodeId'], FauxServeur.periode);
    expect(put['lignes'], [
      {'phaseId': FauxServeur.phEtudes, 'taux': 100.0}
    ]);
    expect((put['jalonsFranchis'] as List).toSet(), {FauxServeur.jalonA, FauxServeur.jalonB});
    expect(put['commentaire'], '8 sites raccordés, constaté sur place');
    expect(serveur.pieces.first, containsPair('objetType', 'AVANCEMENT'));
    expect(serveur.pieces.first, containsPair('objetId', 'd-1'));
    expect(serveur.pieces.first, containsPair('latitude', '14.6928000'));
    expect(serveur.pieces.first, containsPair('longitude', '-17.4467000'));
    expect(serveur.statut, 'SOUMISE');

    final c = (await base.constat('c-1'))!;
    expect(c.etat, EtatConstat.synchronise);
    expect(c.declId, 'd-1');
    expect((await base.photos('c-1')).every((p) => p.envoyee), isTrue);
    // téléchargement : seules les tâches d'avancement sont gardées pour le terrain
    expect((await base.taches()).length, 1);
    expect((await base.fiche(FauxServeur.noeud))!.statut, 'SOUMISE');
    expect(synchro.derniereSynchro, isNotNull);
  });

  test('reprend après une coupure réseau sans renvoyer les photos déjà déposées', () async {
    await constat();
    serveur.coupureApresPieces = 1;
    final b1 = await synchro.synchroniser();
    expect(b1.horsLigne, isTrue);
    expect(b1.restants, 1);
    var c = (await base.constat('c-1'))!;
    expect(c.etat, EtatConstat.enAttente);
    expect(c.declId, 'd-1');
    expect((await base.photos('c-1')).where((p) => p.envoyee).length, 1);
    expect(serveur.statut, 'BROUILLON');

    serveur.coupureApresPieces = -1;
    serveur.appels.clear();
    final b2 = await synchro.synchroniser();
    expect(b2.envoyes, 1);
    expect(serveur.pieces.length, 2, reason: 'la première photo ne doit pas être redéposée');
    expect(serveur.appels.where((a) => a == 'POST /api/pieces').length, 1);
    c = (await base.constat('c-1'))!;
    expect(c.etat, EtatConstat.synchronise);
    expect(serveur.statut, 'SOUMISE');
  });

  test('un refus métier met le constat en erreur avec le message du serveur et passe au suivant', () async {
    await constat(id: 'c-1', photos: 0);
    serveur.refuserPut = true;
    final b = await synchro.synchroniser();
    expect(b.refuses, 1);
    expect(b.horsLigne, isFalse);
    final c = (await base.constat('c-1'))!;
    expect(c.etat, EtatConstat.erreur);
    expect(c.erreur, 'La période T4 2026 n\'est pas ouverte à la saisie');
  });

  test('session expirée : rien n\'est perdu, reconnexion demandée', () async {
    await constat();
    jetonOk = false;
    final b = await synchro.synchroniser();
    expect(b.reconnexion, isTrue);
    expect(synchro.reconnexionRequise, isTrue);
    expect((await base.constat('c-1'))!.etat, EtatConstat.enAttente);
    expect(serveur.pieces, isEmpty);
  });

  test('soumission passée mais réponse perdue : le constat est reconnu comme envoyé', () async {
    await constat(photos: 0);
    // le serveur a déjà reçu et soumis la déclaration d-1
    serveur.declId = 'd-1';
    serveur.statut = 'SOUMISE';
    final c0 = (await base.constat('c-1'))!;
    await base.enregistrerConstat(c0.copie(declId: 'd-1'));
    final b = await synchro.synchroniser();
    expect(b.envoyes, 1);
    expect((await base.constat('c-1'))!.etat, EtatConstat.synchronise);
  });

  test('mettre à jour un constat ne détache pas ses photos', () async {
    final c = await constat();
    await base.enregistrerConstat(c.copie(commentaire: 'modifié', declId: 'd-9'));
    expect((await base.photos('c-1')).length, 2);
    expect((await base.constat('c-1'))!.commentaire, 'modifié');
  });

  test('brouillon local et constat en erreur ne partent pas tant qu\'ils ne sont pas remis en file', () async {
    final c = await constat(photos: 0);
    await base.enregistrerConstat(c.copie(etat: EtatConstat.brouillon));
    await synchro.synchroniser();
    expect(serveur.corpsPut, isEmpty);
    expect((await base.constat('c-1'))!.etat, EtatConstat.brouillon);
  });

  test('l\'APP estimé localement suit la formule du serveur (Σ Pi × Ai)', () async {
    final f = FicheAvancement.fromJson(serveur.fiche());
    final c = await constat(photos: 0);
    // P1 : 10 % × 100 % = 10 ; P3 : 70 % × (40 + 30) % = 49 → 59
    expect(c.appEstime(f), closeTo(59, 1e-9));
    expect(c.copie(jalons: {FauxServeur.jalonA}).appEstime(f), closeTo(38, 1e-9));
  });

  test('hors ligne au téléchargement : on garde les fiches déjà en cache', () async {
    await synchro.synchroniser();
    expect((await base.taches()).length, 1);
    final horsLigne = Synchro(
      base: base,
      api: SeapApi(
        baseUrl: 'https://api.seap.test',
        jeton: jeton,
        client: MockClient((_) async => throw const SocketException('pas de réseau')),
      ),
    );
    final b = await horsLigne.synchroniser();
    expect(b.horsLigne, isTrue);
    expect((await base.taches()).length, 1);
    expect(await base.fiche(FauxServeur.noeud), isNotNull);
  });
}
