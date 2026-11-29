import 'package:material_ui/material_ui.dart';

/// Système visuel SEAP, aligné sur le portail web (inspiré d'Inclusive IT) :
/// encre marine, accents cyan → violet, titres Jost légers, texte Atkinson
/// Hyperlegible, angles droits, filets fins.
class Seap {
  Seap._();

  static const encre = Color(0xFF0E0E47);
  static const encre2 = Color(0xFF3E4A5E);
  static const encre3 = Color(0xFF5A6478);
  static const encre4 = Color(0xFF8A96A8);
  static const filet = Color(0x1F0E0E47);
  static const filetFort = Color(0x380E0E47);
  static const fond = Color(0xFFFFFFFF);
  static const surface = Color(0xFFF5F7FB);
  static const surface2 = Color(0xFFE9EEF5);
  static const bleu = Color(0xFF1565D8);
  static const cyan = Color(0xFF00D7FC);
  static const violet = Color(0xFF9175FD);

  static const ok = Color(0xFF13865A);
  static const okFond = Color(0xFFE3F4EC);
  static const vigilance = Color(0xFFB86E00);
  static const vigilanceFond = Color(0xFFFDF1DC);
  static const critique = Color(0xFFC0262D);
  static const critiqueFond = Color(0xFFFBE5E6);
  static const verifier = Color(0xFF1565D8);
  static const verifierFond = Color(0xFFE4EEFC);
  static const neutreFond = Color(0xFFEEF0F4);

  static const degrade = LinearGradient(colors: [cyan, violet]);

  static const titre = 'Jost';
  static const texte = 'Atkinson';

  static ThemeData theme() {
    const rien = RoundedRectangleBorder(borderRadius: BorderRadius.zero);
    final base = ThemeData(
      useMaterial3: true,
      fontFamily: texte,
      colorScheme: ColorScheme.fromSeed(
        seedColor: bleu,
        primary: encre,
        onPrimary: Colors.white,
        secondary: bleu,
        surface: fond,
        onSurface: encre,
        error: critique,
      ),
      scaffoldBackgroundColor: fond,
    );
    TextStyle t(double s, FontWeight w, {Color c = encre, String f = titre, double? h}) =>
        TextStyle(fontFamily: f, fontSize: s, fontWeight: w, color: c, height: h, letterSpacing: f == titre ? -0.1 : 0);
    return base.copyWith(
      textTheme: base.textTheme.copyWith(
        headlineMedium: t(28, FontWeight.w300, h: 1.15),
        headlineSmall: t(22, FontWeight.w400),
        titleLarge: t(19, FontWeight.w500),
        titleMedium: t(16, FontWeight.w500),
        titleSmall: t(14, FontWeight.w500),
        bodyLarge: t(16, FontWeight.w400, f: texte, h: 1.45),
        bodyMedium: t(15, FontWeight.w400, f: texte, h: 1.45),
        bodySmall: t(13, FontWeight.w400, f: texte, c: encre3, h: 1.4),
        labelLarge: t(15, FontWeight.w600, f: texte),
      ),
      appBarTheme: const AppBarTheme(
        backgroundColor: encre,
        foregroundColor: Colors.white,
        elevation: 0,
        centerTitle: false,
        titleTextStyle: TextStyle(fontFamily: titre, fontSize: 20, fontWeight: FontWeight.w400, color: Colors.white),
      ),
      filledButtonTheme: FilledButtonThemeData(
        style: FilledButton.styleFrom(
          backgroundColor: encre,
          foregroundColor: Colors.white,
          shape: rien,
          minimumSize: const Size(48, 50),
          padding: const EdgeInsets.symmetric(horizontal: 20),
          textStyle: const TextStyle(fontFamily: texte, fontWeight: FontWeight.w700, fontSize: 15),
        ),
      ),
      outlinedButtonTheme: OutlinedButtonThemeData(
        style: OutlinedButton.styleFrom(
          foregroundColor: encre,
          shape: rien,
          side: const BorderSide(color: filetFort),
          minimumSize: const Size(48, 50),
          padding: const EdgeInsets.symmetric(horizontal: 18),
          textStyle: const TextStyle(fontFamily: texte, fontWeight: FontWeight.w700, fontSize: 15),
        ),
      ),
      textButtonTheme: TextButtonThemeData(
        style: TextButton.styleFrom(foregroundColor: bleu, shape: rien),
      ),
      inputDecorationTheme: const InputDecorationTheme(
        filled: true,
        fillColor: fond,
        border: OutlineInputBorder(borderRadius: BorderRadius.zero, borderSide: BorderSide(color: filetFort)),
        enabledBorder: OutlineInputBorder(borderRadius: BorderRadius.zero, borderSide: BorderSide(color: filetFort)),
        focusedBorder: OutlineInputBorder(borderRadius: BorderRadius.zero, borderSide: BorderSide(color: bleu, width: 2)),
        labelStyle: TextStyle(color: encre3),
        contentPadding: EdgeInsets.symmetric(horizontal: 14, vertical: 14),
      ),
      cardTheme: const CardThemeData(
        shape: RoundedRectangleBorder(borderRadius: BorderRadius.zero, side: BorderSide(color: filet)),
        elevation: 0,
        margin: EdgeInsets.zero,
        color: fond,
      ),
      dividerTheme: const DividerThemeData(color: filet, thickness: 1, space: 1),
      snackBarTheme: const SnackBarThemeData(
        backgroundColor: encre,
        behavior: SnackBarBehavior.floating,
        shape: rien,
      ),
      checkboxTheme: CheckboxThemeData(
        shape: const RoundedRectangleBorder(borderRadius: BorderRadius.zero),
        fillColor: WidgetStateProperty.resolveWith((s) => s.contains(WidgetState.selected) ? encre : null),
      ),
      sliderTheme: const SliderThemeData(
        activeTrackColor: bleu,
        thumbColor: encre,
        inactiveTrackColor: surface2,
        trackHeight: 4,
      ),
      progressIndicatorTheme: const ProgressIndicatorThemeData(color: bleu, linearTrackColor: surface2),
    );
  }
}

/// Filet dégradé cyan → violet, signature visuelle du portail.
class FiletDegrade extends StatelessWidget {
  const FiletDegrade({super.key, this.hauteur = 3});
  final double hauteur;
  @override
  Widget build(BuildContext context) =>
      Container(height: hauteur, decoration: const BoxDecoration(gradient: Seap.degrade));
}

/// Surtitre numéroté « 01 — SECTION ».
class Surtitre extends StatelessWidget {
  const Surtitre(this.numero, this.texte, {super.key});
  final String numero;
  final String texte;
  @override
  Widget build(BuildContext context) => Padding(
        padding: const EdgeInsets.only(bottom: 8),
        child: Row(children: [
          Text(numero,
              style: const TextStyle(fontFamily: Seap.titre, fontWeight: FontWeight.w500, fontSize: 12, color: Seap.encre)),
          const SizedBox(width: 10),
          Flexible(
            child: Text(texte.toUpperCase(),
                overflow: TextOverflow.ellipsis,
                style: const TextStyle(fontSize: 12, letterSpacing: 1.6, color: Seap.encre3)),
          ),
          const SizedBox(width: 10),
          Container(width: 32, height: 1, color: Seap.filetFort),
        ]),
      );
}

/// Pastille de statut, mêmes codes couleur que le portail.
class Pastille extends StatelessWidget {
  const Pastille(this.texte, {super.key, required this.couleur, required this.fond, this.icone});
  final String texte;
  final Color couleur;
  final Color fond;
  final IconData? icone;

  factory Pastille.statut(String statut) {
    switch (statut) {
      case 'VALIDEE':
      case 'FIGEE':
      case 'SYNCHRONISE':
        return Pastille(libelleStatut(statut), couleur: Seap.ok, fond: Seap.okFond);
      case 'SOUMISE':
      case 'VALIDEE_N1':
        return Pastille(libelleStatut(statut), couleur: Seap.verifier, fond: Seap.verifierFond);
      case 'REJETEE':
      case 'A_COMPLETER':
      case 'CONTESTEE':
      case 'ERREUR':
        return Pastille(libelleStatut(statut), couleur: Seap.critique, fond: Seap.critiqueFond);
      case 'EN_ATTENTE':
      case 'BROUILLON_LOCAL':
        return Pastille(libelleStatut(statut), couleur: Seap.vigilance, fond: Seap.vigilanceFond);
      default:
        return Pastille(libelleStatut(statut), couleur: Seap.encre2, fond: Seap.neutreFond);
    }
  }

  @override
  Widget build(BuildContext context) => Container(
        padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 3),
        color: fond,
        child: Row(mainAxisSize: MainAxisSize.min, children: [
          if (icone != null) ...[Icon(icone, size: 13, color: couleur), const SizedBox(width: 4)],
          Text(texte, style: TextStyle(fontSize: 12, fontWeight: FontWeight.w700, color: couleur)),
        ]),
      );
}

String libelleStatut(String s) => const {
      'A_SAISIR': 'À saisir',
      'BROUILLON': 'Brouillon serveur',
      'A_COMPLETER': 'À compléter',
      'SOUMISE': 'Soumise',
      'VALIDEE_N1': 'Validée N1',
      'VALIDEE': 'Validée',
      'REJETEE': 'Rejetée',
      'CONTESTEE': 'Contestée',
      'FIGEE': 'Figée',
      'REMPLACEE': 'Remplacée',
      'BROUILLON_LOCAL': 'Brouillon local',
      'EN_ATTENTE': 'À synchroniser',
      'SYNCHRONISE': 'Synchronisé',
      'ERREUR': 'Erreur de synchro',
    }[s] ??
    s;
