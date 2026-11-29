import 'package:material_ui/material_ui.dart';
import 'package:flutter/services.dart';

import '../app.dart';
import '../auth/authentification.dart';
import '../data/api.dart';
import '../theme.dart';

/// Premier lancement : adresse du portail SEAP et code de l'organisation,
/// puis connexion Keycloak dans le navigateur du téléphone.
/// Sert aussi à se reconnecter quand la session a expiré.
class EcranConnexion extends StatefulWidget {
  const EcranConnexion({super.key, this.reconnexion = false});
  final bool reconnexion;

  @override
  State<EcranConnexion> createState() => _EcranConnexionState();
}

class _EcranConnexionState extends State<EcranConnexion> {
  /// Adresse de production par défaut ; une autre (recette) se passe à la construction :
  /// flutter build apk --dart-define=SEAP_PORTAIL=https://recetteseap.inclusiveit.sn
  static const portailParDefaut =
      String.fromEnvironment('SEAP_PORTAIL', defaultValue: 'https://seap.inclusiveit.sn');
  final _portail = TextEditingController(text: portailParDefaut);
  final _code = TextEditingController(text: const String.fromEnvironment('SEAP_ORGANISATION'));
  bool _occupe = false;
  String? _erreur;

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    final c = Services.de(context).auth.config;
    if (c != null && c.portailUrl.isNotEmpty && _portail.text == portailParDefaut) {
      _portail.text = c.portailUrl;
      _code.text = c.organisationCode;
    }
  }

  Future<void> _connecter() async {
    final etat = Services.de(context);
    setState(() {
      _occupe = true;
      _erreur = null;
    });
    try {
      final cfg = await Authentification.resoudre(_portail.text, _code.text);
      await etat.auth.connecter(cfg);
      if (!mounted) return;
      if (widget.reconnexion) Navigator.of(context).pop(true);
      etat.synchro.synchroniser();
    } on HorsLigne {
      setState(() => _erreur = 'Serveur injoignable. Vérifiez l\'adresse et la connexion du téléphone.');
    } on ApiErreur catch (e) {
      setState(() => _erreur = e.message);
    } on PlatformException catch (e) {
      final annule = (e.code.contains('authorize') || '${e.message}'.toLowerCase().contains('cancel'));
      setState(() => _erreur = annule ? 'Connexion annulée.' : 'Connexion impossible : ${e.message ?? e.code}');
    } on FormatException {
      setState(() => _erreur = 'Réponse inattendue : l\'adresse est-elle bien celle du portail SEAP ?');
    } catch (e) {
      setState(() => _erreur = 'Connexion impossible : $e');
    } finally {
      if (mounted) setState(() => _occupe = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final tt = Theme.of(context).textTheme;
    return Scaffold(
      appBar: widget.reconnexion ? AppBar(title: const Text('Reconnexion')) : null,
      body: SafeArea(
        child: ListView(
          padding: const EdgeInsets.fromLTRB(24, 32, 24, 32),
          children: [
            if (!widget.reconnexion) ...[
              Row(children: [
                Container(
                  width: 44,
                  height: 44,
                  color: Seap.encre,
                  alignment: Alignment.center,
                  child: const Text('S',
                      style: TextStyle(fontFamily: Seap.titre, fontSize: 24, color: Colors.white, fontWeight: FontWeight.w500)),
                ),
                const SizedBox(width: 12),
                const Text('SEAP', style: TextStyle(fontFamily: Seap.titre, fontSize: 22, fontWeight: FontWeight.w500)),
                const SizedBox(width: 8),
                const Text('Terrain', style: TextStyle(fontFamily: Seap.titre, fontSize: 22, fontWeight: FontWeight.w300)),
              ]),
              const SizedBox(height: 40),
            ],
            const Surtitre('01', 'Saisie terrain'),
            Text('Vos constats,\nmême sans réseau.', style: tt.headlineMedium),
            const SizedBox(height: 12),
            const FiletDegrade(),
            const SizedBox(height: 16),
            Text(
              'Téléchargez vos activités, déclarez l\'avancement sur place avec photos géolocalisées. '
              'Tout part vers SEAP dès que le réseau revient.',
              style: tt.bodyMedium?.copyWith(color: Seap.encre2),
            ),
            const SizedBox(height: 32),
            const Surtitre('02', 'Votre organisation'),
            TextField(
              controller: _portail,
              keyboardType: TextInputType.url,
              autocorrect: false,
              decoration: const InputDecoration(
                labelText: 'Adresse du portail SEAP',
                hintText: 'seap.inclusiveit.sn',
              ),
            ),
            const SizedBox(height: 14),
            TextField(
              controller: _code,
              autocorrect: false,
              decoration: const InputDecoration(labelText: 'Code de l\'organisation'),
            ),
            if (_erreur != null) ...[
              const SizedBox(height: 16),
              Container(
                padding: const EdgeInsets.all(12),
                color: Seap.critiqueFond,
                child: Text(_erreur!, style: const TextStyle(color: Seap.critique)),
              ),
            ],
            const SizedBox(height: 24),
            FilledButton.icon(
              onPressed: _occupe ? null : _connecter,
              icon: _occupe
                  ? const SizedBox(width: 18, height: 18, child: CircularProgressIndicator(strokeWidth: 2, color: Colors.white))
                  : const Icon(Icons.login),
              label: Text(_occupe ? 'Connexion…' : 'Se connecter'),
            ),
            const SizedBox(height: 16),
            Text(
              'La connexion s\'ouvre dans le navigateur du téléphone, avec votre compte SEAP habituel. '
              'Une connexion réseau est nécessaire la première fois.',
              style: tt.bodySmall,
            ),
          ],
        ),
      ),
    );
  }
}
