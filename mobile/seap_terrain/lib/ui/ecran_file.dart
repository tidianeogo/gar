import 'package:material_ui/material_ui.dart';

import '../app.dart';
import '../data/modeles.dart';
import '../theme.dart';
import 'ecran_constat.dart';

/// File d'envoi : tous les constats du téléphone et leur état de synchronisation.
class EcranFile extends StatefulWidget {
  const EcranFile({super.key});
  @override
  State<EcranFile> createState() => _EcranFileState();
}

class _EcranFileState extends State<EcranFile> {
  List<(Constat, int, int)>? _constats; // constat, nb photos, nb photos envoyées

  EtatApp? _etat;

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    final e = Services.de(context);
    if (_etat != e) {
      _etat?.synchro.removeListener(_charger);
      _etat = e;
      e.synchro.addListener(_charger); // recharge à chaque étape de synchronisation
      _charger();
    }
  }

  @override
  void dispose() {
    _etat?.synchro.removeListener(_charger);
    super.dispose();
  }

  Future<void> _charger() async {
    final base = Services.de(context).base;
    final l = <(Constat, int, int)>[];
    for (final c in await base.constats()) {
      final ph = await base.photos(c.id);
      l.add((c, ph.length, ph.where((x) => x.envoyee).length));
    }
    if (mounted) setState(() => _constats = l);
  }

  Future<void> _supprimer(Constat c) async {
    final etat = Services.de(context);
    final ok = await showDialog<bool>(
      context: context,
      builder: (d) => AlertDialog(
        shape: const RoundedRectangleBorder(),
        title: const Text('Supprimer ce constat ?'),
        content: const Text('Il sera effacé du téléphone avec ses photos. Rien n\'est supprimé dans SEAP.'),
        actions: [
          TextButton(onPressed: () => Navigator.pop(d, false), child: const Text('Annuler')),
          FilledButton(onPressed: () => Navigator.pop(d, true), child: const Text('Supprimer')),
        ],
      ),
    );
    if (ok != true) return;
    await etat.base.supprimerConstat(c.id);
    _charger();
  }

  @override
  Widget build(BuildContext context) {
    final etat = Services.de(context);
    final tt = Theme.of(context).textTheme;
    return Scaffold(
      appBar: AppBar(
        title: const Text('File d\'envoi'),
        bottom: const PreferredSize(preferredSize: Size.fromHeight(3), child: FiletDegrade()),
      ),
      body: ListenableBuilder(
        listenable: etat.synchro,
        builder: (context, _) {
          final l = _constats;
          if (l == null) return const Center(child: CircularProgressIndicator());
          if (l.isEmpty) {
            return const Center(
              child: Padding(padding: EdgeInsets.all(32), child: Text('Aucun constat sur ce téléphone.')),
            );
          }
          return RefreshIndicator(
            onRefresh: () async {
              await etat.synchro.synchroniser();
              await _charger();
            },
            child: ListView.separated(
              padding: const EdgeInsets.symmetric(vertical: 8),
              itemCount: l.length,
              separatorBuilder: (_, _) => const Divider(),
              itemBuilder: (context, i) {
                final (c, nb, envoyees) = l[i];
                return ListTile(
                  contentPadding: const EdgeInsets.symmetric(horizontal: 20, vertical: 6),
                  title: Text(c.libelleNoeud, style: tt.titleSmall),
                  subtitle: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                    const SizedBox(height: 6),
                    Wrap(spacing: 6, runSpacing: 4, children: [
                      Pastille.statut(c.etat),
                      if (c.soumettre) const Pastille('Soumission', couleur: Seap.encre2, fond: Seap.neutreFond),
                    ]),
                    const SizedBox(height: 4),
                    Text(
                      [
                        c.etat == EtatConstat.synchronise && c.synchroLe != null
                            ? 'Envoyé le ${dateCourte(c.synchroLe!)}'
                            : 'Modifié le ${dateCourte(c.modifieLe)}',
                        '$nb photo${nb > 1 ? 's' : ''}${nb > 0 && envoyees < nb ? ' ($envoyees envoyée${envoyees > 1 ? 's' : ''})' : ''}',
                      ].join(' · '),
                      style: tt.bodySmall,
                    ),
                    if (c.erreur != null)
                      Padding(
                        padding: const EdgeInsets.only(top: 4),
                        child: Text(c.erreur!, style: const TextStyle(color: Seap.critique, fontSize: 13)),
                      ),
                  ]),
                  trailing: c.etat == EtatConstat.synchronise
                      ? null
                      : IconButton(
                          tooltip: 'Supprimer du téléphone',
                          icon: const Icon(Icons.delete_outline),
                          onPressed: () => _supprimer(c),
                        ),
                  onTap: c.etat == EtatConstat.synchronise
                      ? null
                      : () => Navigator.of(context)
                          .push(MaterialPageRoute(builder: (_) => EcranConstat(noeudId: c.noeudId)))
                          .then((_) => _charger()),
                );
              },
            ),
          );
        },
      ),
    );
  }
}
