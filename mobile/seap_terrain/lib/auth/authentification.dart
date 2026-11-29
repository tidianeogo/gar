import 'dart:convert';

import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:flutter_appauth/flutter_appauth.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';

import '../data/api.dart';
import '../data/modeles.dart';

/// Connexion Keycloak (OpenID Connect, code d'autorisation + PKCE) dans le navigateur
/// du téléphone, sur le realm de l'organisation, comme le portail web.
///
/// Les jetons sont gardés dans le stockage chiffré du système (Keystore Android,
/// Trousseau iOS). L'application s'ouvre et se saisit sans réseau : le jeton n'est
/// demandé qu'au moment de synchroniser.
class Authentification extends ChangeNotifier {
  Authentification({FlutterAppAuth? appAuth, FlutterSecureStorage? stockage})
      : _appAuth = appAuth ?? const FlutterAppAuth(),
        _stockage = stockage ?? const FlutterSecureStorage();

  static const redirection = 'sn.seap.terrain:/oauth2redirect';
  static const _cleConfig = 'seap.config';
  static const _cleJetons = 'seap.jetons';

  final FlutterAppAuth _appAuth;
  final FlutterSecureStorage _stockage;

  ConfigServeur? config;
  String? _acces;
  String? _rafraichissement;
  String? _idToken;
  DateTime? _expiration;

  /// Identité de l'agent (lue dans le jeton d'identité).
  String? nomAgent;
  String? identifiant;

  bool get configure => config != null;
  bool get aUneSession => _rafraichissement != null || _acces != null;

  Future<void> charger() async {
    try {
      final c = await _stockage.read(key: _cleConfig);
      if (c != null) config = ConfigServeur.fromJson(jsonDecode(c) as Map<String, dynamic>);
      final j = await _stockage.read(key: _cleJetons);
      if (j != null) _lireJetons(jsonDecode(j) as Map<String, dynamic>);
    } catch (_) {
      // Stockage illisible (restauration de sauvegarde sur un autre appareil) : on repart de zéro.
      await _stockage.deleteAll();
    }
    notifyListeners();
  }

  /// Résout l'organisation à partir de l'adresse du portail et de son code.
  static Future<ConfigServeur> resoudre(String portailUrl, String code) async {
    var url = portailUrl.trim();
    if (!url.startsWith('http://') && !url.startsWith('https://')) url = 'https://$url';
    url = url.replaceAll(RegExp(r'/+$'), '');
    final cfg = await SeapApi.configPortail(url);
    final apiUrl = cfg['apiUrl'] as String;
    final org = await SeapApi.organisation(apiUrl, code.trim());
    return ConfigServeur(
      portailUrl: url,
      apiUrl: apiUrl,
      keycloakUrl: cfg['keycloakUrl'] as String,
      clientId: cfg['clientId'] as String? ?? 'seap-portail',
      organisationCode: org['code'] as String? ?? code.trim(),
      organisationNom: org['nom'] as String? ?? '',
      realm: org['realm'] as String,
    );
  }

  /// Ouvre la page de connexion Keycloak du realm de l'organisation.
  Future<void> connecter(ConfigServeur c) async {
    final r = await _appAuth.authorizeAndExchangeCode(AuthorizationTokenRequest(
      c.clientId,
      redirection,
      issuer: c.emetteur,
      scopes: const ['openid', 'profile'],
      promptValues: const ['login'],
      allowInsecureConnections: c.keycloakUrl.startsWith('http://'),
    ));
    config = c;
    await _stockage.write(key: _cleConfig, value: jsonEncode(c.toJson()));
    await _garder(r.accessToken, r.refreshToken, r.idToken, r.accessTokenExpirationDateTime);
    notifyListeners();
  }

  /// Jeton d'accès valide, rafraîchi si besoin.
  /// Renvoie null si la session est expirée (reconnexion nécessaire) ;
  /// lève [HorsLigne] si le serveur d'identité est injoignable.
  Future<String?> jeton({bool forcer = false}) async {
    final c = config;
    if (c == null) return null;
    final marge = DateTime.now().add(const Duration(seconds: 30));
    if (!forcer && _acces != null && _expiration != null && _expiration!.isAfter(marge)) return _acces;
    final rt = _rafraichissement;
    if (rt == null) return null;
    if (_expire(rt)) {
      await _oublierJetons();
      return null;
    }
    try {
      final r = await _appAuth.token(TokenRequest(
        c.clientId,
        redirection,
        issuer: c.emetteur,
        refreshToken: rt,
        scopes: const ['openid', 'profile'],
        allowInsecureConnections: c.keycloakUrl.startsWith('http://'),
      ));
      await _garder(r.accessToken, r.refreshToken ?? rt, r.idToken ?? _idToken, r.accessTokenExpirationDateTime);
      return _acces;
    } on PlatformException catch (e) {
      // Jeton de rafraîchissement encore valide en apparence : c'est le réseau qui manque…
      final msg = '${e.code} ${e.message}'.toLowerCase();
      if (msg.contains('invalid_grant') || msg.contains('session not active') || msg.contains('token is not active')) {
        await _oublierJetons();
        return null;
      }
      throw HorsLigne(e);
    }
  }

  /// Déconnexion : ferme la session Keycloak si possible et efface les jetons.
  /// La configuration et les constats en attente restent sur le téléphone.
  Future<void> deconnecter() async {
    final c = config;
    final id = _idToken;
    await _oublierJetons();
    if (c != null && id != null) {
      try {
        await _appAuth.endSession(EndSessionRequest(
          idTokenHint: id,
          postLogoutRedirectUrl: redirection,
          issuer: c.emetteur,
          allowInsecureConnections: c.keycloakUrl.startsWith('http://'),
        ));
      } catch (_) {/* hors ligne : la session Keycloak expirera d'elle-même */}
    }
    notifyListeners();
  }

  /// Change d'organisation ou de serveur : tout est effacé.
  Future<void> oublierTout() async {
    await _oublierJetons();
    config = null;
    await _stockage.delete(key: _cleConfig);
    notifyListeners();
  }

  // ------------------------------------------------------------ interne

  Future<void> _garder(String? acces, String? rt, String? id, DateTime? exp) async {
    _acces = acces;
    _rafraichissement = rt;
    _idToken = id;
    _expiration = exp ?? _expirationJwt(acces);
    _lireIdentite();
    await _stockage.write(
      key: _cleJetons,
      value: jsonEncode({'a': _acces, 'r': _rafraichissement, 'i': _idToken, 'e': _expiration?.toIso8601String()}),
    );
  }

  void _lireJetons(Map<String, dynamic> j) {
    _acces = j['a'] as String?;
    _rafraichissement = j['r'] as String?;
    _idToken = j['i'] as String?;
    _expiration = j['e'] == null ? null : DateTime.tryParse(j['e'] as String);
    _lireIdentite();
  }

  void _lireIdentite() {
    final c = revendications(_idToken ?? _acces);
    if (c == null) return;
    nomAgent = (c['name'] as String?) ?? [c['given_name'], c['family_name']].whereType<String>().join(' ');
    identifiant = c['preferred_username'] as String?;
    if (nomAgent != null && nomAgent!.isEmpty) nomAgent = identifiant;
  }

  Future<void> _oublierJetons() async {
    _acces = _rafraichissement = _idToken = null;
    _expiration = null;
    await _stockage.delete(key: _cleJetons);
  }

  static bool _expire(String jwt) {
    final e = _expirationJwt(jwt);
    // jeton opaque ou sans « exp » (jeton hors ligne) : on laisse le serveur trancher
    return e != null && e.isBefore(DateTime.now());
  }

  static DateTime? _expirationJwt(String? jwt) {
    final c = revendications(jwt);
    final exp = c?['exp'];
    if (exp is! num || exp == 0) return null;
    return DateTime.fromMillisecondsSinceEpoch(exp.toInt() * 1000);
  }

  /// Charge utile d'un JWT, sans vérification de signature (affichage seulement).
  static Map<String, dynamic>? revendications(String? jwt) {
    if (jwt == null) return null;
    final p = jwt.split('.');
    if (p.length != 3) return null;
    try {
      return jsonDecode(utf8.decode(base64Url.decode(base64Url.normalize(p[1])))) as Map<String, dynamic>;
    } catch (_) {
      return null;
    }
  }
}
