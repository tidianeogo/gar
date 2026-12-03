import 'dart:convert';

import 'package:sqflite/sqflite.dart';

import 'modeles.dart';

/// Base SQLite du téléphone : référentiel téléchargé (tâches, fiches d'avancement)
/// et file des constats saisis hors ligne avec leurs photos.
class BaseLocale {
  BaseLocale(this.db);
  final Database db;

  static const _version = 1;

  static Future<BaseLocale> ouvrir(String chemin, {DatabaseFactory? fabrique}) async {
    final f = fabrique ?? databaseFactory;
    final db = await f.openDatabase(
      chemin,
      options: OpenDatabaseOptions(
        version: _version,
        onConfigure: (db) => db.execute('PRAGMA foreign_keys = ON'),
        onCreate: (db, v) async {
          final b = db.batch();
          b.execute('CREATE TABLE kv (cle TEXT PRIMARY KEY, valeur TEXT)');
          b.execute('''CREATE TABLE tache (
              noeud_id TEXT NOT NULL, type TEXT NOT NULL, json TEXT NOT NULL, rang INTEGER NOT NULL,
              PRIMARY KEY (noeud_id, type))''');
          b.execute('''CREATE TABLE fiche (
              noeud_id TEXT PRIMARY KEY, periode_id TEXT NOT NULL, json TEXT NOT NULL, maj_le TEXT NOT NULL)''');
          b.execute('''CREATE TABLE constat (
              id TEXT PRIMARY KEY, noeud_id TEXT NOT NULL, periode_id TEXT NOT NULL, libelle_noeud TEXT,
              taux TEXT NOT NULL, jalons TEXT NOT NULL, commentaire TEXT, soumettre INTEGER NOT NULL DEFAULT 0,
              etat TEXT NOT NULL, erreur TEXT, decl_id TEXT, cree_le TEXT NOT NULL, modifie_le TEXT NOT NULL,
              synchro_le TEXT, latitude REAL, longitude REAL)''');
          b.execute('CREATE INDEX constat_etat ON constat(etat)');
          b.execute('''CREATE TABLE photo (
              id TEXT PRIMARY KEY, constat_id TEXT NOT NULL REFERENCES constat(id) ON DELETE CASCADE,
              chemin TEXT NOT NULL, latitude REAL, longitude REAL, precision_m REAL, prise_le TEXT NOT NULL,
              piece_id TEXT)''');
          await b.commit(noResult: true);
        },
      ),
    );
    return BaseLocale(db);
  }

  Future<void> fermer() => db.close();

  // ------------------------------------------------------------ clé / valeur

  Future<String?> lire(String cle) async {
    final r = await db.query('kv', where: 'cle = ?', whereArgs: [cle]);
    return r.isEmpty ? null : r.first['valeur'] as String?;
  }

  Future<void> ecrire(String cle, String? valeur) async {
    if (valeur == null) {
      await db.delete('kv', where: 'cle = ?', whereArgs: [cle]);
    } else {
      await db.insert('kv', {'cle': cle, 'valeur': valeur}, conflictAlgorithm: ConflictAlgorithm.replace);
    }
  }

  // ------------------------------------------------------------ référentiel téléchargé

  Future<void> remplacerTaches(List<Map<String, dynamic>> taches) => db.transaction((t) async {
        await t.delete('tache');
        var i = 0;
        for (final j in taches) {
          await t.insert('tache', {'noeud_id': j['noeudId'], 'type': j['type'], 'json': jsonEncode(j), 'rang': i++});
        }
      });

  Future<List<Tache>> taches({String type = 'AVANCEMENT'}) async {
    final r = await db.query('tache', where: 'type = ?', whereArgs: [type], orderBy: 'rang');
    return r.map((l) => Tache.fromJson(jsonDecode(l['json'] as String) as Map<String, dynamic>)).toList();
  }

  Future<void> enregistrerFiche(FicheAvancement f) => db.insert(
        'fiche',
        {'noeud_id': f.noeudId, 'periode_id': f.periodeId, 'json': f.toJsonString(), 'maj_le': DateTime.now().toIso8601String()},
        conflictAlgorithm: ConflictAlgorithm.replace,
      );

  Future<FicheAvancement?> fiche(String noeudId) async {
    final r = await db.query('fiche', where: 'noeud_id = ?', whereArgs: [noeudId]);
    if (r.isEmpty) return null;
    return FicheAvancement.fromJson(jsonDecode(r.first['json'] as String) as Map<String, dynamic>);
  }

  Future<void> supprimerFichesHors(Set<String> noeudsGardes) async {
    final r = await db.query('fiche', columns: ['noeud_id']);
    for (final l in r) {
      final id = l['noeud_id'] as String;
      if (!noeudsGardes.contains(id)) await db.delete('fiche', where: 'noeud_id = ?', whereArgs: [id]);
    }
  }

  // ------------------------------------------------------------ constats

  /// Création ou mise à jour. Pas d'INSERT OR REPLACE : il supprimerait la ligne,
  /// et avec elle les photos du constat (ON DELETE CASCADE).
  Future<void> enregistrerConstat(Constat c) => db.transaction((t) async {
        final n = await t.update('constat', c.versLigne(), where: 'id = ?', whereArgs: [c.id]);
        if (n == 0) await t.insert('constat', c.versLigne());
      });

  Future<Constat?> constat(String id) async {
    final r = await db.query('constat', where: 'id = ?', whereArgs: [id]);
    return r.isEmpty ? null : Constat.depuisLigne(r.first);
  }

  /// Constat en cours (non synchronisé) pour un nœud et une période, s'il existe.
  Future<Constat?> constatOuvert(String noeudId, String periodeId) async {
    final r = await db.query('constat',
        where: 'noeud_id = ? AND periode_id = ? AND etat != ?',
        whereArgs: [noeudId, periodeId, EtatConstat.synchronise],
        orderBy: 'modifie_le DESC',
        limit: 1);
    return r.isEmpty ? null : Constat.depuisLigne(r.first);
  }

  Future<List<Constat>> constats({List<String>? etats}) async {
    final r = etats == null
        ? await db.query('constat', orderBy: 'modifie_le DESC')
        : await db.query('constat',
            where: 'etat IN (${List.filled(etats.length, '?').join(',')})', whereArgs: etats, orderBy: 'modifie_le ASC');
    return r.map(Constat.depuisLigne).toList();
  }

  Future<int> nbEnAttente() async => Sqflite.firstIntValue(
          await db.rawQuery('SELECT COUNT(*) FROM constat WHERE etat = ?', [EtatConstat.enAttente])) ??
      0;

  Future<void> supprimerConstat(String id) => db.delete('constat', where: 'id = ?', whereArgs: [id]);

  /// Purge les constats synchronisés de plus de [jours] jours (et renvoie les photos à effacer).
  Future<List<Photo>> purgerSynchronises({int jours = 30}) async {
    final limite = DateTime.now().subtract(Duration(days: jours)).toIso8601String();
    final ids = (await db.query('constat',
            columns: ['id'], where: 'etat = ? AND synchro_le < ?', whereArgs: [EtatConstat.synchronise, limite]))
        .map((l) => l['id'] as String)
        .toList();
    final photos = <Photo>[];
    for (final id in ids) {
      photos.addAll(await this.photos(id));
      await supprimerConstat(id);
    }
    return photos;
  }

  // ------------------------------------------------------------ photos

  Future<void> ajouterPhoto(Photo p) => db.insert('photo', p.versLigne());

  Future<List<Photo>> photos(String constatId) async =>
      (await db.query('photo', where: 'constat_id = ?', whereArgs: [constatId], orderBy: 'prise_le'))
          .map(Photo.depuisLigne)
          .toList();

  Future<void> marquerPhotoEnvoyee(String photoId, String pieceId) =>
      db.update('photo', {'piece_id': pieceId}, where: 'id = ?', whereArgs: [photoId]);

  Future<void> supprimerPhoto(String photoId) => db.delete('photo', where: 'id = ?', whereArgs: [photoId]);
}
