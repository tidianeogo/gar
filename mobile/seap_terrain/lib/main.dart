import 'dart:io';

import 'package:material_ui/material_ui.dart';
import 'package:flutter/services.dart';
import 'package:path/path.dart' as p;
import 'package:path_provider/path_provider.dart';

import 'app.dart';
import 'auth/authentification.dart';
import 'data/base_locale.dart';
import 'theme.dart';
import 'ui/ecran_connexion.dart';
import 'ui/ecran_taches.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();
  SystemChrome.setSystemUIOverlayStyle(SystemUiOverlayStyle.light);
  final docs = await getApplicationDocumentsDirectory();
  final photos = Directory(p.join(docs.path, 'photos'));
  await photos.create(recursive: true);
  final base = await BaseLocale.ouvrir(p.join(docs.path, 'seap_terrain.db'));
  final auth = Authentification();
  await auth.charger();
  final etat = EtatApp(auth: auth, base: base, dossierPhotos: photos.path);
  runApp(SeapTerrain(etat: etat));
  await etat.demarrer();
}

class SeapTerrain extends StatelessWidget {
  const SeapTerrain({super.key, required this.etat});
  final EtatApp etat;

  @override
  Widget build(BuildContext context) => Services(
        etat: etat,
        child: MaterialApp(
          title: 'SEAP Terrain',
          debugShowCheckedModeBanner: false,
          theme: Seap.theme(),
          locale: const Locale('fr', 'FR'),
          home: ListenableBuilder(
            listenable: etat.auth,
            // Une fois l'organisation choisie, l'application s'ouvre même sans réseau ni session.
            builder: (context, _) => etat.auth.configure ? const EcranTaches() : const EcranConnexion(),
          ),
        ),
      );
}
