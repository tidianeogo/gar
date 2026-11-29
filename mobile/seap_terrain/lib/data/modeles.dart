import 'dart:convert';

/// Modèles alignés sur les vues de l'API SEAP (sn.seap.saisie.SaisieVues).
/// Les nombres décimaux arrivent en JSON (BigDecimal) : on les lit en double.

double? _d(Object? v) => v == null ? null : (v is num ? v.toDouble() : double.tryParse(v.toString()));

class Tache {
  Tache({
    required this.noeudId,
    required this.code,
    required this.libelle,
    this.chemin,
    required this.type,
    this.declId,
    required this.statut,
    this.limite,
  });

  final String noeudId;
  final String code;
  final String libelle;
  final String? chemin;
  final String type; // AVANCEMENT | DECAISSEMENT
  final String? declId;
  final String statut;
  final String? limite; // date ISO

  factory Tache.fromJson(Map<String, dynamic> j) => Tache(
        noeudId: j['noeudId'] as String,
        code: j['code'] as String? ?? '',
        libelle: j['libelle'] as String? ?? '',
        chemin: j['chemin'] as String?,
        type: j['type'] as String? ?? 'AVANCEMENT',
        declId: j['declId'] as String?,
        statut: j['statut'] as String? ?? 'A_SAISIR',
        limite: j['limite'] as String?,
      );
}

class JalonSaisie {
  JalonSaisie({
    required this.id,
    required this.libelle,
    required this.poidsDansPhase,
    this.datePrevue,
    required this.preuveRequise,
    required this.franchiAvant,
    required this.franchi,
  });

  final String id;
  final String libelle;
  final double poidsDansPhase;
  final String? datePrevue;
  final bool preuveRequise;
  final bool franchiAvant;
  final bool franchi;

  factory JalonSaisie.fromJson(Map<String, dynamic> j) => JalonSaisie(
        id: j['id'] as String,
        libelle: j['libelle'] as String? ?? '',
        poidsDansPhase: _d(j['poidsDansPhase']) ?? 0,
        datePrevue: j['datePrevue'] as String?,
        preuveRequise: j['preuveRequise'] == true,
        franchiAvant: j['franchiAvant'] == true,
        franchi: j['franchi'] == true,
      );
}

class PhaseSaisie {
  PhaseSaisie({
    required this.phaseId,
    required this.code,
    required this.libelle,
    required this.poids,
    required this.tauxPrecedent,
    required this.taux,
    required this.mode,
    required this.jalons,
  });

  final String phaseId;
  final String code;
  final String libelle;
  final double poids; // % du nœud
  final double tauxPrecedent;
  final double taux;
  final String mode; // ESTIME | JALONS
  final List<JalonSaisie> jalons;

  bool get parJalons => jalons.isNotEmpty;

  factory PhaseSaisie.fromJson(Map<String, dynamic> j) => PhaseSaisie(
        phaseId: j['phaseId'] as String,
        code: j['code'] as String? ?? '',
        libelle: j['libelle'] as String? ?? '',
        poids: _d(j['poids']) ?? 0,
        tauxPrecedent: _d(j['tauxPrecedent']) ?? 0,
        taux: _d(j['taux']) ?? 0,
        mode: j['mode'] as String? ?? 'ESTIME',
        jalons: ((j['jalons'] as List?) ?? const []).map((e) => JalonSaisie.fromJson(e as Map<String, dynamic>)).toList(),
      );
}

/// Fiche d'avancement d'un nœud pour une période (AvancementVue).
class FicheAvancement {
  FicheAvancement({
    this.id,
    required this.noeudId,
    required this.noeud,
    required this.periodeId,
    required this.periode,
    required this.statut,
    this.commentaire,
    this.appDeclare,
    required this.appPrecedent,
    required this.phases,
    required this.nbPieces,
    required this.modifiable,
    required this.brut,
  });

  final String? id;
  final String noeudId;
  final String noeud;
  final String periodeId;
  final String periode;
  final String statut;
  final String? commentaire;
  final double? appDeclare;
  final double appPrecedent;
  final List<PhaseSaisie> phases;
  final int nbPieces;
  final bool modifiable;
  final Map<String, dynamic> brut;

  factory FicheAvancement.fromJson(Map<String, dynamic> j) => FicheAvancement(
        id: j['id'] as String?,
        noeudId: j['noeudId'] as String,
        noeud: j['noeud'] as String? ?? '',
        periodeId: j['periodeId'] as String,
        periode: j['periode'] as String? ?? '',
        statut: j['statut'] as String? ?? 'A_SAISIR',
        commentaire: j['commentaire'] as String?,
        appDeclare: _d(j['appDeclare']),
        appPrecedent: _d(j['appPrecedent']) ?? 0,
        phases: ((j['phases'] as List?) ?? const []).map((e) => PhaseSaisie.fromJson(e as Map<String, dynamic>)).toList(),
        nbPieces: ((j['pieces'] as List?) ?? const []).length,
        modifiable: j['modifiable'] == true,
        brut: j,
      );

  String toJsonString() => jsonEncode(brut);
}

/// États locaux d'un constat terrain.
class EtatConstat {
  static const brouillon = 'BROUILLON_LOCAL'; // enregistré sur le téléphone, pas encore prêt
  static const enAttente = 'EN_ATTENTE'; // prêt, partira à la prochaine synchronisation
  static const synchronise = 'SYNCHRONISE';
  static const erreur = 'ERREUR'; // refusé par le serveur : à corriger
}

/// Constat terrain saisi hors ligne : une proposition de déclaration d'avancement
/// (taux estimés, jalons franchis, commentaire, photos géolocalisées).
class Constat {
  Constat({
    required this.id,
    required this.noeudId,
    required this.periodeId,
    required this.libelleNoeud,
    required this.taux,
    required this.jalons,
    required this.commentaire,
    required this.soumettre,
    required this.etat,
    this.erreur,
    this.declId,
    required this.creeLe,
    required this.modifieLe,
    this.synchroLe,
    this.latitude,
    this.longitude,
  });

  final String id;
  final String noeudId;
  final String periodeId;
  final String libelleNoeud;
  final Map<String, double> taux; // phaseId -> taux estimé (phases sans jalons)
  final Set<String> jalons; // jalons franchis (cumul)
  final String commentaire;
  final bool soumettre; // soumettre au validateur après envoi
  final String etat;
  final String? erreur;
  final String? declId;
  final DateTime creeLe;
  final DateTime modifieLe;
  final DateTime? synchroLe;
  final double? latitude;
  final double? longitude;

  Constat copie({
    Map<String, double>? taux,
    Set<String>? jalons,
    String? commentaire,
    bool? soumettre,
    String? etat,
    String? erreur,
    bool effacerErreur = false,
    String? declId,
    DateTime? modifieLe,
    DateTime? synchroLe,
    double? latitude,
    double? longitude,
  }) =>
      Constat(
        id: id,
        noeudId: noeudId,
        periodeId: periodeId,
        libelleNoeud: libelleNoeud,
        taux: taux ?? this.taux,
        jalons: jalons ?? this.jalons,
        commentaire: commentaire ?? this.commentaire,
        soumettre: soumettre ?? this.soumettre,
        etat: etat ?? this.etat,
        erreur: effacerErreur ? null : (erreur ?? this.erreur),
        declId: declId ?? this.declId,
        creeLe: creeLe,
        modifieLe: modifieLe ?? this.modifieLe,
        synchroLe: synchroLe ?? this.synchroLe,
        latitude: latitude ?? this.latitude,
        longitude: longitude ?? this.longitude,
      );

  Map<String, Object?> versLigne() => {
        'id': id,
        'noeud_id': noeudId,
        'periode_id': periodeId,
        'libelle_noeud': libelleNoeud,
        'taux': jsonEncode(taux),
        'jalons': jsonEncode(jalons.toList()),
        'commentaire': commentaire,
        'soumettre': soumettre ? 1 : 0,
        'etat': etat,
        'erreur': erreur,
        'decl_id': declId,
        'cree_le': creeLe.toIso8601String(),
        'modifie_le': modifieLe.toIso8601String(),
        'synchro_le': synchroLe?.toIso8601String(),
        'latitude': latitude,
        'longitude': longitude,
      };

  factory Constat.depuisLigne(Map<String, Object?> l) => Constat(
        id: l['id'] as String,
        noeudId: l['noeud_id'] as String,
        periodeId: l['periode_id'] as String,
        libelleNoeud: l['libelle_noeud'] as String? ?? '',
        taux: (jsonDecode(l['taux'] as String) as Map<String, dynamic>).map((k, v) => MapEntry(k, (v as num).toDouble())),
        jalons: (jsonDecode(l['jalons'] as String) as List).cast<String>().toSet(),
        commentaire: l['commentaire'] as String? ?? '',
        soumettre: (l['soumettre'] as int? ?? 0) == 1,
        etat: l['etat'] as String,
        erreur: l['erreur'] as String?,
        declId: l['decl_id'] as String?,
        creeLe: DateTime.parse(l['cree_le'] as String),
        modifieLe: DateTime.parse(l['modifie_le'] as String),
        synchroLe: l['synchro_le'] == null ? null : DateTime.parse(l['synchro_le'] as String),
        latitude: (l['latitude'] as num?)?.toDouble(),
        longitude: (l['longitude'] as num?)?.toDouble(),
      );

  /// Corps de PUT /api/saisies/avancement (SaisieService.AvancementForm).
  Map<String, Object?> versFormulaire() => {
        'noeudId': noeudId,
        'periodeId': periodeId,
        'lignes': taux.entries.map((e) => {'phaseId': e.key, 'taux': e.value}).toList(),
        'jalonsFranchis': jalons.toList(),
        'commentaire': commentaire,
      };

  /// APP estimé localement, même formule que le serveur : Σ Pi × Ai.
  double appEstime(FicheAvancement f) {
    var app = 0.0;
    for (final p in f.phases) {
      double t;
      if (p.parJalons) {
        t = p.jalons.where((j) => jalons.contains(j.id)).fold(0.0, (s, j) => s + j.poidsDansPhase);
        if (t > 100) t = 100;
      } else {
        t = taux[p.phaseId] ?? 0;
      }
      app += p.poids * t / 100;
    }
    return app;
  }
}

class Photo {
  Photo({
    required this.id,
    required this.constatId,
    required this.chemin,
    this.latitude,
    this.longitude,
    this.precision,
    required this.priseLe,
    this.pieceId,
  });

  final String id;
  final String constatId;
  final String chemin;
  final double? latitude;
  final double? longitude;
  final double? precision; // mètres
  final DateTime priseLe;
  final String? pieceId; // renseigné une fois déposée sur le serveur

  bool get envoyee => pieceId != null;

  Map<String, Object?> versLigne() => {
        'id': id,
        'constat_id': constatId,
        'chemin': chemin,
        'latitude': latitude,
        'longitude': longitude,
        'precision_m': precision,
        'prise_le': priseLe.toIso8601String(),
        'piece_id': pieceId,
      };

  factory Photo.depuisLigne(Map<String, Object?> l) => Photo(
        id: l['id'] as String,
        constatId: l['constat_id'] as String,
        chemin: l['chemin'] as String,
        latitude: (l['latitude'] as num?)?.toDouble(),
        longitude: (l['longitude'] as num?)?.toDouble(),
        precision: (l['precision_m'] as num?)?.toDouble(),
        priseLe: DateTime.parse(l['prise_le'] as String),
        pieceId: l['piece_id'] as String?,
      );
}

/// Paramètres de connexion au serveur SEAP, lus dans le config.json du portail.
class ConfigServeur {
  ConfigServeur({
    required this.portailUrl,
    required this.apiUrl,
    required this.keycloakUrl,
    required this.clientId,
    required this.organisationCode,
    required this.organisationNom,
    required this.realm,
  });

  final String portailUrl;
  final String apiUrl;
  final String keycloakUrl;
  final String clientId;
  final String organisationCode;
  final String organisationNom;
  final String realm;

  String get emetteur => '${keycloakUrl.replaceAll(RegExp(r'/+$'), '')}/realms/$realm';

  Map<String, String> toJson() => {
        'portailUrl': portailUrl,
        'apiUrl': apiUrl,
        'keycloakUrl': keycloakUrl,
        'clientId': clientId,
        'organisationCode': organisationCode,
        'organisationNom': organisationNom,
        'realm': realm,
      };

  factory ConfigServeur.fromJson(Map<String, dynamic> j) => ConfigServeur(
        portailUrl: j['portailUrl'] as String? ?? '',
        apiUrl: j['apiUrl'] as String,
        keycloakUrl: j['keycloakUrl'] as String,
        clientId: j['clientId'] as String? ?? 'seap-portail',
        organisationCode: j['organisationCode'] as String,
        organisationNom: j['organisationNom'] as String? ?? '',
        realm: j['realm'] as String,
      );
}
