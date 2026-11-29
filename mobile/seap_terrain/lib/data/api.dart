import 'dart:async';
import 'dart:convert';
import 'dart:io';

import 'package:http/http.dart' as http;
import 'package:http_parser/http_parser.dart' show MediaType;

import 'modeles.dart';

/// Erreur renvoyée par l'API (ProblemDetail : champ « detail »).
class ApiErreur implements Exception {
  ApiErreur(this.statut, this.message);
  final int statut;
  final String message;

  /// Refus métier définitif tant que le constat n'est pas corrigé (400, 403, 404, 409, 422).
  bool get refusMetier => statut >= 400 && statut < 500 && statut != 401 && statut != 408 && statut != 429;
  bool get nonAuthentifie => statut == 401;

  @override
  String toString() => message;
}

/// Réseau absent ou serveur injoignable : on réessaiera plus tard.
class HorsLigne implements Exception {
  HorsLigne([this.cause]);
  final Object? cause;
  @override
  String toString() => 'Serveur injoignable';
}

/// Fournit un jeton d'accès valide (rafraîchi si besoin). [forcer] demande un rafraîchissement.
typedef FournisseurJeton = Future<String?> Function({bool forcer});

class SeapApi {
  SeapApi({required this.baseUrl, required this.jeton, http.Client? client, this.delai = const Duration(seconds: 30)})
      : _client = client ?? http.Client();

  final String baseUrl;
  final FournisseurJeton jeton;
  final http.Client _client;
  final Duration delai;

  Uri _u(String chemin, [Map<String, String>? q]) =>
      Uri.parse('${baseUrl.replaceAll(RegExp(r'/+$'), '')}$chemin').replace(queryParameters: q);

  // ------------------------------------------------------------ public (sans jeton)

  /// Lit le config.json du portail web pour retrouver l'API et Keycloak.
  static Future<Map<String, dynamic>> configPortail(String portailUrl, {http.Client? client}) async {
    final c = client ?? http.Client();
    final u = Uri.parse('${portailUrl.replaceAll(RegExp(r'/+$'), '')}/config.json');
    final r = await _envoi(() => c.get(u, headers: {'Accept': 'application/json'}), const Duration(seconds: 20));
    if (r.statusCode != 200) throw ApiErreur(r.statusCode, 'config.json introuvable sur $portailUrl');
    return jsonDecode(utf8.decode(r.bodyBytes)) as Map<String, dynamic>;
  }

  /// GET /api/public/organisations/{code} → {code, nom, realm}.
  static Future<Map<String, dynamic>> organisation(String apiUrl, String code, {http.Client? client}) async {
    final c = client ?? http.Client();
    final u = Uri.parse('${apiUrl.replaceAll(RegExp(r'/+$'), '')}/api/public/organisations/${Uri.encodeComponent(code)}');
    final r = await _envoi(() => c.get(u, headers: {'Accept': 'application/json'}), const Duration(seconds: 20));
    if (r.statusCode == 404) throw ApiErreur(404, 'Organisation « $code » inconnue');
    _verifier(r);
    return jsonDecode(utf8.decode(r.bodyBytes)) as Map<String, dynamic>;
  }

  // ------------------------------------------------------------ authentifié

  Future<Map<String, dynamic>> moi() async => (await _json('GET', '/api/moi')) as Map<String, dynamic>;

  Future<List<Tache>> taches() async {
    final l = (await _json('GET', '/api/saisies/taches')) as List;
    return l.map((e) => Tache.fromJson(e as Map<String, dynamic>)).toList();
  }

  Future<FicheAvancement> avancement(String noeudId, {String? periodeId}) async {
    final q = {'noeudId': noeudId, 'periodeId': ?periodeId};
    return FicheAvancement.fromJson((await _json('GET', '/api/saisies/avancement', q: q)) as Map<String, dynamic>);
  }

  Future<FicheAvancement> enregistrerAvancement(Map<String, Object?> formulaire) async =>
      FicheAvancement.fromJson((await _json('PUT', '/api/saisies/avancement', corps: formulaire)) as Map<String, dynamic>);

  Future<FicheAvancement> soumettreAvancement(String declId) async =>
      FicheAvancement.fromJson((await _json('POST', '/api/saisies/avancement/$declId/soumettre')) as Map<String, dynamic>);

  /// POST /api/pieces (multipart) : photo géolocalisée jointe à la déclaration.
  Future<String> deposerPiece({
    required String declId,
    required File fichier,
    double? latitude,
    double? longitude,
  }) async {
    Future<http.BaseRequest> requete(String? j) async {
      final r = http.MultipartRequest('POST', _u('/api/pieces'));
      if (j != null) r.headers['Authorization'] = 'Bearer $j';
      r.headers['Accept'] = 'application/json';
      r.fields['objetType'] = 'AVANCEMENT';
      r.fields['objetId'] = declId;
      if (latitude != null) r.fields['latitude'] = latitude.toStringAsFixed(7);
      if (longitude != null) r.fields['longitude'] = longitude.toStringAsFixed(7);
      final nom = fichier.uri.pathSegments.last;
      // Type explicite : sans lui, la photo part en application/octet-stream et le navigateur ne sait pas l'afficher.
      final ext = nom.contains('.') ? nom.split('.').last.toLowerCase() : '';
      final type = switch (ext) {
        'png' => MediaType('image', 'png'),
        'webp' => MediaType('image', 'webp'),
        'heic' => MediaType('image', 'heic'),
        _ => MediaType('image', 'jpeg'),
      };
      r.files.add(await http.MultipartFile.fromPath('fichier', fichier.path, filename: nom, contentType: type));
      return r;
    }

    final res = await _avecJeton((j) async {
      final req = await requete(j);
      final s = await _envoiStream(() => _client.send(req), const Duration(minutes: 3));
      return http.Response.fromStream(s);
    });
    final m = jsonDecode(utf8.decode(res.bodyBytes)) as Map<String, dynamic>;
    return m['id'] as String;
  }

  // ------------------------------------------------------------ plomberie

  Future<Object?> _json(String methode, String chemin, {Map<String, String>? q, Object? corps}) async {
    final res = await _avecJeton((j) {
      final h = {
        'Accept': 'application/json',
        'Authorization': ?(j == null ? null : 'Bearer $j'),
        if (corps != null) 'Content-Type': 'application/json; charset=utf-8',
      };
      final u = _u(chemin, q);
      final b = corps == null ? null : jsonEncode(corps);
      return _envoi(() {
        switch (methode) {
          case 'GET':
            return _client.get(u, headers: h);
          case 'PUT':
            return _client.put(u, headers: h, body: b);
          case 'POST':
            return _client.post(u, headers: h, body: b);
          case 'DELETE':
            return _client.delete(u, headers: h);
        }
        throw ArgumentError(methode);
      }, delai);
    });
    if (res.bodyBytes.isEmpty) return null;
    return jsonDecode(utf8.decode(res.bodyBytes));
  }

  /// Exécute la requête ; sur 401, rafraîchit le jeton une fois et rejoue.
  Future<http.Response> _avecJeton(Future<http.Response> Function(String? jeton) appel) async {
    var r = await appel(await jeton());
    if (r.statusCode == 401) {
      final neuf = await jeton(forcer: true);
      if (neuf == null) throw ApiErreur(401, 'Session expirée : reconnectez-vous');
      r = await appel(neuf);
    }
    _verifier(r);
    return r;
  }

  static void _verifier(http.Response r) {
    if (r.statusCode >= 200 && r.statusCode < 300) return;
    String msg = 'Erreur ${r.statusCode}';
    try {
      final m = jsonDecode(utf8.decode(r.bodyBytes));
      if (m is Map && m['detail'] is String) msg = m['detail'] as String;
    } catch (_) {/* corps non JSON */}
    if (r.statusCode == 401) msg = 'Session expirée : reconnectez-vous';
    if (r.statusCode >= 500 && r.statusCode != 501 && r.statusCode != 503) throw HorsLigne(msg);
    throw ApiErreur(r.statusCode, msg);
  }

  static Future<http.Response> _envoi(Future<http.Response> Function() f, Duration d) async {
    try {
      return await f().timeout(d);
    } on SocketException catch (e) {
      throw HorsLigne(e);
    } on TimeoutException catch (e) {
      throw HorsLigne(e);
    } on http.ClientException catch (e) {
      throw HorsLigne(e);
    } on HandshakeException catch (e) {
      throw HorsLigne(e);
    }
  }

  static Future<http.StreamedResponse> _envoiStream(Future<http.StreamedResponse> Function() f, Duration d) async {
    try {
      return await f().timeout(d);
    } on SocketException catch (e) {
      throw HorsLigne(e);
    } on TimeoutException catch (e) {
      throw HorsLigne(e);
    } on http.ClientException catch (e) {
      throw HorsLigne(e);
    }
  }
}
