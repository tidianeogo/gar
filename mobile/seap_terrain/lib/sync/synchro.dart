import 'dart:io';

import 'package:flutter/foundation.dart';

import '../data/api.dart';
import '../data/base_locale.dart';
import '../data/modeles.dart';

/// Résultat d'une synchronisation, affiché à l'agent.
class BilanSynchro {
  BilanSynchro({this.envoyes = 0, this.refuses = 0, this.restants = 0, this.horsLigne = false, this.reconnexion = false, this.message});
  int envoyes;
  int refuses;
  int restants;
  bool horsLigne;
  bool reconnexion;
  String? message;

  String get resume {
    if (reconnexion) return 'Session expirée : reconnectez-vous pour envoyer vos constats.';
    if (horsLigne) {
      return restants == 0
          ? 'Hors ligne : les données affichées sont celles du dernier téléchargement.'
          : 'Hors ligne : $restants constat${restants > 1 ? 's' : ''} partira${restants > 1 ? 'ont' : ''} au retour du réseau.';
    }
    final parts = <String>[];
    if (envoyes > 0) parts.add('$envoyes constat${envoyes > 1 ? 's' : ''} envoyé${envoyes > 1 ? 's' : ''}');
    if (refuses > 0) parts.add('$refuses refusé${refuses > 1 ? 's' : ''} par le serveur');
    if (parts.isEmpty) return 'Données à jour.';
    return '${parts.join(', ')}.';
  }
}

/// Synchronisation bidirectionnelle :
///  1. envoi de la file des constats (déclaration en brouillon, photos géolocalisées, soumission éventuelle) ;
///  2. téléchargement des tâches et des fiches d'avancement pour travailler hors ligne.
///
/// L'envoi est rejouable : l'identifiant de déclaration et les photos déjà déposées sont
/// mémorisés pas à pas, une coupure réseau au milieu reprend là où elle s'est arrêtée.
class Synchro extends ChangeNotifier {
  Synchro({required this.base, required this.api});

  final BaseLocale base;
  SeapApi api;

  bool _enCours = false;
  bool get enCours => _enCours;
  BilanSynchro? dernierBilan;
  DateTime? derniereSynchro;
  bool reconnexionRequise = false;

  static const cleDerniereSynchro = 'derniere_synchro';

  Future<void> charger() async {
    final s = await base.lire(cleDerniereSynchro);
    derniereSynchro = s == null ? null : DateTime.tryParse(s);
    notifyListeners();
  }

  /// Envoie puis télécharge. Ne fait rien si une synchronisation est déjà en cours.
  Future<BilanSynchro> synchroniser() async {
    if (_enCours) return dernierBilan ?? BilanSynchro();
    _enCours = true;
    notifyListeners();
    final bilan = BilanSynchro();
    try {
      await _envoyer(bilan);
      if (!bilan.horsLigne && !bilan.reconnexion) await _telecharger(bilan);
      if (!bilan.horsLigne && !bilan.reconnexion) {
        derniereSynchro = DateTime.now();
        await base.ecrire(cleDerniereSynchro, derniereSynchro!.toIso8601String());
        for (final p in await base.purgerSynchronises()) {
          try {
            await File(p.chemin).delete();
          } catch (_) {}
        }
      }
    } finally {
      bilan.restants = await base.nbEnAttente();
      reconnexionRequise = bilan.reconnexion;
      dernierBilan = bilan;
      _enCours = false;
      notifyListeners();
    }
    return bilan;
  }

  Future<void> _telecharger(BilanSynchro bilan) async {
    try {
      final taches = await api.taches();
      await base.remplacerTaches(taches.map(_tacheJson).toList());
      final gardes = <String>{};
      for (final t in taches.where((t) => t.type == 'AVANCEMENT')) {
        final f = await api.avancement(t.noeudId);
        await base.enregistrerFiche(f);
        gardes.add(t.noeudId);
      }
      await base.supprimerFichesHors(gardes);
    } on HorsLigne {
      bilan.horsLigne = true;
    } on ApiErreur catch (e) {
      if (e.nonAuthentifie) {
        bilan.reconnexion = true;
      } else {
        bilan.message = e.message;
      }
    }
  }

  Map<String, dynamic> _tacheJson(Tache t) => {
        'noeudId': t.noeudId,
        'code': t.code,
        'libelle': t.libelle,
        'chemin': t.chemin,
        'type': t.type,
        'declId': t.declId,
        'statut': t.statut,
        'limite': t.limite,
      };

  Future<void> _envoyer(BilanSynchro bilan) async {
    final file = await base.constats(etats: [EtatConstat.enAttente]);
    for (final c0 in file) {
      var c = c0;
      try {
        c = await envoyerConstat(c);
        bilan.envoyes++;
      } on HorsLigne {
        bilan.horsLigne = true;
        return;
      } on ApiErreur catch (e) {
        if (e.nonAuthentifie) {
          bilan.reconnexion = true;
          return;
        }
        final courant = await base.constat(c.id) ?? c;
        await base.enregistrerConstat(courant.copie(etat: EtatConstat.erreur, erreur: e.message, modifieLe: DateTime.now()));
        bilan.refuses++;
      }
      notifyListeners();
    }
  }

  /// Envoie un constat. Chaque étape réussie est enregistrée avant la suivante.
  @visibleForTesting
  Future<Constat> envoyerConstat(Constat c) async {
    // 1. Déclaration en brouillon sur le serveur (création ou mise à jour).
    FicheAvancement fiche;
    try {
      fiche = await api.enregistrerAvancement(c.versFormulaire());
    } on ApiErreur catch (e) {
      // Reprise après coupure : la soumission a pu passer sans que le téléphone le sache.
      if (e.statut == 409 && c.declId != null && c.soumettre) {
        final f = await api.avancement(c.noeudId, periodeId: c.periodeId);
        if (f.id == c.declId && const {'SOUMISE', 'VALIDEE_N1', 'VALIDEE'}.contains(f.statut)) {
          return _termine(c, f);
        }
      }
      rethrow;
    }
    if (fiche.id == null) throw ApiErreur(500, 'Réponse du serveur sans identifiant de déclaration');
    c = c.copie(declId: fiche.id);
    await base.enregistrerConstat(c);

    // 2. Photos géolocalisées, une par une.
    for (final p in await base.photos(c.id)) {
      if (p.envoyee) continue;
      final f = File(p.chemin);
      if (!await f.exists()) continue; // photo effacée du téléphone : on n'empêche pas l'envoi du reste
      final pieceId = await api.deposerPiece(declId: fiche.id!, fichier: f, latitude: p.latitude, longitude: p.longitude);
      await base.marquerPhotoEnvoyee(p.id, pieceId);
    }

    // 3. Soumission au validateur si l'agent l'a demandé.
    if (c.soumettre) fiche = await api.soumettreAvancement(fiche.id!);
    return _termine(c, fiche);
  }

  Future<Constat> _termine(Constat c, FicheAvancement fiche) async {
    final fin = c.copie(etat: EtatConstat.synchronise, effacerErreur: true, synchroLe: DateTime.now(), declId: fiche.id);
    await base.enregistrerConstat(fin);
    await base.enregistrerFiche(fiche);
    return fin;
  }
}
