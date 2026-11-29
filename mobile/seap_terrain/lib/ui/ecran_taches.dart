import 'package:material_ui/material_ui.dart';

import '../app.dart';
import '../data/modeles.dart';
import '../theme.dart';
import 'ecran_connexion.dart';
import 'ecran_constat.dart';
import 'ecran_file.dart';

/// Activités à déclarer (téléchargées), avec l'état serveur et l'état local de chaque constat.
class EcranTaches extends StatefulWidget {
  const EcranTaches({super.key});
  @override
  State<EcranTaches> createState() => _EcranTachesState();
}

class _Ligne {
  _Ligne(this.tache, this.constat, this.fiche);
  final Tache tache;
  final Constat? constat;
  final FicheAvancement? fiche;
}

class _EcranTachesState extends State<EcranTaches> {
  List<_Ligne>? _lignes;
  int _attente = 0;
  int _erreurs = 0;
  EtatApp? _etat;

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    final e = Services.de(context);
    if (_etat != e) {
      _etat?.synchro.removeListener(_charger);
      _etat = e;
      e.synchro.addListener(_charger);
      _charger();
    }
  }

  @override
  void dispose() {
    _etat?.synchro.removeListener(_charger);
    super.dispose();
  }

  Future<void> _charger() async {
    final base = _etat!.base;
    final taches = await base.taches();
    final lignes = <_Ligne>[];
    for (final t in taches) {
      final f = await base.fiche(t.noeudId);
      final c = f == null ? null : await base.constatOuvert(t.noeudId, f.periodeId);
      lignes.add(_Ligne(t, c, f));
    }
    final file = await base.constats(etats: [EtatConstat.enAttente, EtatConstat.erreur]);
    if (!mounted) return;
    setState(() {
      _lignes = lignes;
      _attente = file.where((c) => c.etat == EtatConstat.enAttente).length;
      _erreurs = file.where((c) => c.etat == EtatConstat.erreur).length;
    });
  }

  Future<void> _synchroniser() async {
    final etat = Services.de(context);
    if (!etat.auth.aUneSession) return _reconnecter();
    final b = await etat.synchro.synchroniser();
    if (!mounted) return;
    ScaffoldMessenger.of(context).showSnackBar(SnackBar(
      content: Text(b.message ?? b.resume),
      action: b.reconnexion ? SnackBarAction(label: 'Se reconnecter', onPressed: _reconnecter) : null,
    ));
  }

  Future<void> _reconnecter() async {
    final ok = await Navigator.of(context)
        .push<bool>(MaterialPageRoute(builder: (_) => const EcranConnexion(reconnexion: true)));
    if (ok == true && mounted) _charger();
  }

  Future<void> _menu(String choix) async {
    final etat = Services.de(context);
    switch (choix) {
      case 'deconnexion':
        await etat.auth.deconnecter();
        if (mounted) setState(() {});
      case 'organisation':
        final enCours = await etat.base.constats(etats: [EtatConstat.enAttente, EtatConstat.brouillon, EtatConstat.erreur]);
        if (!mounted) return;
        final ok = await showDialog<bool>(
          context: context,
          builder: (c) => AlertDialog(
            shape: const RoundedRectangleBorder(),
            title: const Text('Changer d\'organisation ?'),
            content: Text(enCours.isEmpty
                ? 'Vous devrez vous reconnecter.'
                : '${enCours.length} constat(s) non envoyé(s) resteront sur le téléphone mais ne pourront partir '
                    'qu\'après reconnexion à cette organisation.'),
            actions: [
              TextButton(onPressed: () => Navigator.pop(c, false), child: const Text('Annuler')),
              FilledButton(onPressed: () => Navigator.pop(c, true), child: const Text('Changer')),
            ],
          ),
        );
        if (ok == true) await etat.auth.oublierTout();
    }
  }

  @override
  Widget build(BuildContext context) {
    final etat = Services.de(context);
    final tt = Theme.of(context).textTheme;
    return Scaffold(
      appBar: AppBar(
        title: const Row(children: [
          Text('SEAP', style: TextStyle(fontWeight: FontWeight.w500)),
          SizedBox(width: 6),
          Text('Terrain', style: TextStyle(fontWeight: FontWeight.w300)),
        ]),
        actions: [
          IconButton(
            tooltip: 'File d\'envoi',
            onPressed: () => Navigator.of(context)
                .push(MaterialPageRoute(builder: (_) => const EcranFile()))
                .then((_) => _charger()),
            icon: Badge(
              isLabelVisible: _attente + _erreurs > 0,
              backgroundColor: _erreurs > 0 ? Seap.critique : Seap.vigilance,
              label: Text('${_attente + _erreurs}'),
              child: const Icon(Icons.outbox_outlined),
            ),
          ),
          PopupMenuButton<String>(
            onSelected: _menu,
            itemBuilder: (_) => const [
              PopupMenuItem(value: 'deconnexion', child: Text('Se déconnecter')),
              PopupMenuItem(value: 'organisation', child: Text('Changer d\'organisation')),
            ],
          ),
        ],
        bottom: const PreferredSize(preferredSize: Size.fromHeight(3), child: FiletDegrade()),
      ),
      body: ListenableBuilder(
        listenable: Listenable.merge([etat, etat.synchro, etat.auth]),
        builder: (context, _) => RefreshIndicator(
          onRefresh: _synchroniser,
          color: Seap.encre,
          child: ListView(
            padding: const EdgeInsets.only(bottom: 96),
            children: [
              _Bandeau(
                enLigne: etat.enLigne,
                enCours: etat.synchro.enCours,
                session: etat.auth.aUneSession,
                derniere: etat.synchro.derniereSynchro,
                attente: _attente,
                erreurs: _erreurs,
                onReconnecter: _reconnecter,
              ),
              Padding(
                padding: const EdgeInsets.fromLTRB(20, 20, 20, 8),
                child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                  Surtitre('01', etat.auth.config?.organisationNom ?? 'Organisation'),
                  Text('Mes activités', style: tt.headlineSmall),
                  if (etat.auth.nomAgent != null)
                    Padding(
                      padding: const EdgeInsets.only(top: 4),
                      child: Text(etat.auth.nomAgent!, style: tt.bodySmall),
                    ),
                ]),
              ),
              if (_lignes == null)
                const Padding(padding: EdgeInsets.all(40), child: Center(child: CircularProgressIndicator()))
              else if (_lignes!.isEmpty)
                _Vide(jamais: etat.synchro.derniereSynchro == null, onSync: _synchroniser)
              else
                ..._lignes!.map((l) => _CarteTache(
                      ligne: l,
                      onTap: l.fiche == null
                          ? null
                          : () => Navigator.of(context)
                              .push(MaterialPageRoute(builder: (_) => EcranConstat(noeudId: l.tache.noeudId)))
                              .then((_) => _charger()),
                    )),
            ],
          ),
        ),
      ),
      floatingActionButton: ListenableBuilder(
        listenable: etat.synchro,
        builder: (context, _) => FloatingActionButton.extended(
          onPressed: etat.synchro.enCours ? null : _synchroniser,
          backgroundColor: Seap.encre,
          foregroundColor: Colors.white,
          shape: const RoundedRectangleBorder(),
          elevation: 0,
          highlightElevation: 0,
          icon: etat.synchro.enCours
              ? const SizedBox(width: 18, height: 18, child: CircularProgressIndicator(strokeWidth: 2, color: Colors.white))
              : const Icon(Icons.sync),
          label: Text(etat.synchro.enCours ? 'Synchronisation…' : 'Synchroniser'),
        ),
      ),
    );
  }
}

class _Bandeau extends StatelessWidget {
  const _Bandeau({
    required this.enLigne,
    required this.enCours,
    required this.session,
    required this.derniere,
    required this.attente,
    required this.erreurs,
    required this.onReconnecter,
  });
  final bool enLigne, enCours, session;
  final DateTime? derniere;
  final int attente, erreurs;
  final VoidCallback onReconnecter;

  @override
  Widget build(BuildContext context) {
    final couleur = !session ? Seap.vigilance : (enLigne ? Seap.ok : Seap.encre2);
    final fond = !session ? Seap.vigilanceFond : (enLigne ? Seap.okFond : Seap.neutreFond);
    final titre = !session
        ? 'Session expirée'
        : enCours
            ? 'Synchronisation en cours'
            : (enLigne ? 'En ligne' : 'Hors ligne');
    final details = <String>[
      derniere == null ? 'Jamais synchronisé' : 'Dernière synchro ${depuis(derniere!)}',
      if (attente > 0) '$attente à envoyer',
      if (erreurs > 0) '$erreurs refusé${erreurs > 1 ? 's' : ''}',
    ];
    return Container(
      color: fond,
      padding: const EdgeInsets.fromLTRB(20, 12, 12, 12),
      child: Row(children: [
        Icon(!session ? Icons.lock_clock : (enLigne ? Icons.cloud_done_outlined : Icons.cloud_off_outlined), color: couleur),
        const SizedBox(width: 12),
        Expanded(
          child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
            Text(titre, style: TextStyle(fontWeight: FontWeight.w700, color: couleur)),
            Text(details.join(' · '), style: const TextStyle(fontSize: 13, color: Seap.encre2)),
          ]),
        ),
        if (!session) TextButton(onPressed: onReconnecter, child: const Text('Se reconnecter')),
      ]),
    );
  }
}

class _CarteTache extends StatelessWidget {
  const _CarteTache({required this.ligne, this.onTap});
  final _Ligne ligne;
  final VoidCallback? onTap;

  @override
  Widget build(BuildContext context) {
    final t = ligne.tache;
    final c = ligne.constat;
    final f = ligne.fiche;
    final tt = Theme.of(context).textTheme;
    final app = c != null && f != null ? c.appEstime(f) : (f?.appDeclare ?? f?.appPrecedent);
    return Padding(
      padding: const EdgeInsets.fromLTRB(16, 6, 16, 6),
      child: Material(
        color: Seap.fond,
        shape: const RoundedRectangleBorder(side: BorderSide(color: Seap.filet)),
        child: InkWell(
          onTap: onTap,
          child: Padding(
            padding: const EdgeInsets.all(16),
            child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
              if (t.chemin != null && t.chemin!.isNotEmpty)
                Text(t.chemin!, maxLines: 1, overflow: TextOverflow.ellipsis, style: tt.bodySmall?.copyWith(fontSize: 12)),
              const SizedBox(height: 4),
              Row(crossAxisAlignment: CrossAxisAlignment.start, children: [
                Text(t.code, style: const TextStyle(fontFamily: Seap.titre, fontSize: 16, fontWeight: FontWeight.w600)),
                const SizedBox(width: 8),
                Expanded(child: Text(t.libelle, style: tt.titleMedium?.copyWith(fontWeight: FontWeight.w400))),
              ]),
              const SizedBox(height: 12),
              Row(children: [
                Expanded(
                  child: Wrap(spacing: 6, runSpacing: 6, children: [
                    Pastille.statut(f?.statut ?? t.statut),
                    if (c != null) Pastille.statut(c.etat),
                  ]),
                ),
                Column(crossAxisAlignment: CrossAxisAlignment.end, children: [
                  Text(pct(app), style: const TextStyle(fontFamily: Seap.titre, fontSize: 20, fontWeight: FontWeight.w400)),
                  Text(c != null ? 'APP estimé' : 'APP', style: tt.bodySmall?.copyWith(fontSize: 11)),
                ]),
              ]),
              if (app != null) ...[
                const SizedBox(height: 10),
                LinearProgressIndicator(value: (app / 100).clamp(0, 1), minHeight: 4),
              ],
              if (f == null) ...[
                const SizedBox(height: 8),
                Text('Fiche non téléchargée : synchronisez avec du réseau.', style: tt.bodySmall),
              ],
            ]),
          ),
        ),
      ),
    );
  }
}

class _Vide extends StatelessWidget {
  const _Vide({required this.jamais, required this.onSync});
  final bool jamais;
  final VoidCallback onSync;
  @override
  Widget build(BuildContext context) => Padding(
        padding: const EdgeInsets.all(24),
        child: Column(children: [
          const Icon(Icons.assignment_outlined, size: 48, color: Seap.encre4),
          const SizedBox(height: 12),
          Text(
            jamais
                ? 'Aucune activité téléchargée. Synchronisez une première fois avec du réseau pour travailler hors ligne.'
                : 'Aucune activité d\'avancement physique ne vous est affectée sur la période en cours.',
            textAlign: TextAlign.center,
          ),
          const SizedBox(height: 16),
          OutlinedButton.icon(onPressed: onSync, icon: const Icon(Icons.sync), label: const Text('Télécharger')),
        ]),
      );
}
