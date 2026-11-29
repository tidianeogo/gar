import 'dart:async';

import 'package:connectivity_plus/connectivity_plus.dart';
import 'package:material_ui/material_ui.dart';

import 'auth/authentification.dart';
import 'data/api.dart';
import 'data/base_locale.dart';
import 'sync/synchro.dart';

/// Services partagés de l'application, accessibles par [Services.de].
class Services extends InheritedWidget {
  const Services({super.key, required this.etat, required super.child});
  final EtatApp etat;

  static EtatApp de(BuildContext context) => context.dependOnInheritedWidgetOfExactType<Services>()!.etat;

  @override
  bool updateShouldNotify(Services oldWidget) => oldWidget.etat != etat;
}

/// État global : authentification, base locale, synchronisation, réseau.
class EtatApp extends ChangeNotifier with WidgetsBindingObserver {
  EtatApp({required this.auth, required this.base, required this.dossierPhotos, Connectivity? connectivite})
      : _connectivite = connectivite ?? Connectivity() {
    synchro = Synchro(base: base, api: _api());
    auth.addListener(_authChange);
  }

  final Authentification auth;
  final BaseLocale base;
  final String dossierPhotos;
  final Connectivity _connectivite;
  late final Synchro synchro;

  bool enLigne = true;
  StreamSubscription<List<ConnectivityResult>>? _abonnement;
  Timer? _minuteur;

  SeapApi _api() => SeapApi(baseUrl: auth.config?.apiUrl ?? '', jeton: auth.jeton);

  void _authChange() {
    synchro.api = _api();
    notifyListeners();
  }

  Future<void> demarrer() async {
    await synchro.charger();
    WidgetsBinding.instance.addObserver(this);
    try {
      enLigne = _aDuReseau(await _connectivite.checkConnectivity());
    } catch (_) {}
    _abonnement = _connectivite.onConnectivityChanged.listen((r) {
      final avant = enLigne;
      enLigne = _aDuReseau(r);
      notifyListeners();
      if (enLigne && !avant) synchroAuto();
    });
    // Tant que l'application est ouverte, une tentative toutes les 5 minutes s'il reste des envois.
    _minuteur = Timer.periodic(const Duration(minutes: 5), (_) => synchroAuto());
    synchroAuto();
  }

  static bool _aDuReseau(List<ConnectivityResult> r) => r.any((x) => x != ConnectivityResult.none);

  /// Synchronisation silencieuse : seulement si connecté, en ligne, et s'il y a quelque chose à envoyer
  /// (ou si le dernier téléchargement date de plus d'une heure).
  Future<void> synchroAuto() async {
    if (!enLigne || !auth.configure || !auth.aUneSession || synchro.enCours) return;
    final attente = await base.nbEnAttente();
    final vieux = synchro.derniereSynchro == null ||
        DateTime.now().difference(synchro.derniereSynchro!) > const Duration(hours: 1);
    if (attente > 0 || vieux) await synchro.synchroniser();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) synchroAuto();
  }

  @override
  void dispose() {
    _abonnement?.cancel();
    _minuteur?.cancel();
    WidgetsBinding.instance.removeObserver(this);
    auth.removeListener(_authChange);
    super.dispose();
  }
}

/// Dates lisibles sans dépendre des données de localisation.
String dateCourte(DateTime d) {
  final l = d.toLocal();
  String z(int n) => n.toString().padLeft(2, '0');
  return '${z(l.day)}/${z(l.month)}/${l.year} à ${z(l.hour)}:${z(l.minute)}';
}

String depuis(DateTime d) {
  final s = DateTime.now().difference(d);
  if (s.inMinutes < 1) return "à l'instant";
  if (s.inMinutes < 60) return 'il y a ${s.inMinutes} min';
  if (s.inHours < 24) return 'il y a ${s.inHours} h';
  return 'le ${dateCourte(d)}';
}

String pct(double? v, {int decimales = 1}) =>
    v == null ? '—' : '${v.toStringAsFixed(decimales).replaceAll('.', ',')} %';
