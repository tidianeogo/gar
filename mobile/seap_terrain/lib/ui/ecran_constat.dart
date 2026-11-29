import 'dart:io';

import 'package:material_ui/material_ui.dart';
import 'package:geolocator/geolocator.dart';
import 'package:image_picker/image_picker.dart';
import 'package:path/path.dart' as p;
import 'package:uuid/uuid.dart';

import '../app.dart';
import '../data/modeles.dart';
import '../theme.dart';

/// Saisie d'un constat terrain sur une activité, entièrement hors ligne :
/// taux par phase (ou jalons franchis), photos géolocalisées, commentaire.
class EcranConstat extends StatefulWidget {
  const EcranConstat({super.key, required this.noeudId});
  final String noeudId;
  @override
  State<EcranConstat> createState() => _EcranConstatState();
}

class _EcranConstatState extends State<EcranConstat> {
  FicheAvancement? _fiche;
  Constat? _constat;
  List<Photo> _photos = [];
  final _commentaire = TextEditingController();
  bool _modifie = false;
  bool _photoEnCours = false;
  static const _uuid = Uuid();

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    if (_fiche == null) _charger();
  }

  Future<void> _charger() async {
    final base = Services.de(context).base;
    final f = await base.fiche(widget.noeudId);
    if (f == null) return;
    var c = await base.constatOuvert(f.noeudId, f.periodeId);
    c ??= Constat(
      id: _uuid.v4(),
      noeudId: f.noeudId,
      periodeId: f.periodeId,
      libelleNoeud: f.noeud,
      // point de départ : la déclaration du serveur (ou la précédente retenue)
      taux: {for (final ph in f.phases.where((x) => !x.parJalons)) ph.phaseId: ph.taux},
      jalons: {for (final ph in f.phases) ...ph.jalons.where((j) => j.franchi || j.franchiAvant).map((j) => j.id)},
      commentaire: f.commentaire ?? '',
      soumettre: true,
      etat: EtatConstat.brouillon,
      creeLe: DateTime.now(),
      modifieLe: DateTime.now(),
    );
    final photos = await base.photos(c.id);
    if (!mounted) return;
    setState(() {
      _fiche = f;
      _constat = c;
      _photos = photos;
      _commentaire.text = c!.commentaire;
    });
  }

  bool get _editable =>
      _fiche != null && _fiche!.modifiable && _constat != null && _constat!.etat != EtatConstat.synchronise;

  void _changer(Constat c) => setState(() {
        _constat = c;
        _modifie = true;
      });

  Future<void> _enregistrer({required bool envoyer}) async {
    final etat = Services.de(context);
    final f = _fiche!;
    var c = _constat!.copie(
      commentaire: _commentaire.text.trim(),
      etat: envoyer ? EtatConstat.enAttente : EtatConstat.brouillon,
      effacerErreur: true,
      modifieLe: DateTime.now(),
    );
    if (envoyer && c.soumettre) {
      // Même contrôle que le serveur : un jalon nouvellement franchi qui exige une preuve.
      final exige = f.phases
          .expand((ph) => ph.jalons)
          .any((j) => j.preuveRequise && !j.franchiAvant && c.jalons.contains(j.id));
      if (exige && _photos.isEmpty) {
        await showDialog<void>(
          context: context,
          builder: (d) => AlertDialog(
            shape: const RoundedRectangleBorder(),
            title: const Text('Preuve requise'),
            content: const Text(
                'Un jalon coché exige une preuve. Prenez au moins une photo avant d\'envoyer la déclaration pour validation.'),
            actions: [FilledButton(onPressed: () => Navigator.pop(d), child: const Text('Compris'))],
          ),
        );
        return;
      }
    }
    await etat.base.enregistrerConstat(c);
    _modifie = false;
    if (!mounted) return;
    setState(() => _constat = c);
    final messenger = ScaffoldMessenger.of(context);
    Navigator.of(context).pop();
    if (envoyer) {
      messenger.showSnackBar(SnackBar(
          content: Text(etat.enLigne
              ? 'Constat en file d\'envoi : synchronisation en cours.'
              : 'Constat enregistré. Il partira automatiquement au retour du réseau.')));
      etat.synchroAuto();
    } else {
      messenger.showSnackBar(const SnackBar(content: Text('Brouillon enregistré sur le téléphone.')));
    }
  }

  Future<void> _prendrePhoto() async {
    final etat = Services.de(context);
    setState(() => _photoEnCours = true);
    try {
      // La position est demandée en parallèle de la prise de vue : le GPS fonctionne sans réseau.
      final position = _position();
      final img = await ImagePicker().pickImage(source: ImageSource.camera, maxWidth: 2048, imageQuality: 78);
      if (img == null) return;
      final id = _uuid.v4();
      final dest = p.join(etat.dossierPhotos, '$id.jpg');
      await File(img.path).copy(dest);
      try {
        await File(img.path).delete();
      } catch (_) {}
      final pos = await position;
      // Le constat doit exister en base avant ses photos.
      var c = _constat!;
      if (await etat.base.constat(c.id) == null) {
        c = c.copie(commentaire: _commentaire.text.trim(), modifieLe: DateTime.now());
        await etat.base.enregistrerConstat(c);
      }
      final ph = Photo(
        id: id,
        constatId: c.id,
        chemin: dest,
        latitude: pos?.latitude,
        longitude: pos?.longitude,
        precision: pos?.accuracy,
        priseLe: DateTime.now(),
      );
      await etat.base.ajouterPhoto(ph);
      if (!mounted) return;
      setState(() {
        _constat = c.copie(latitude: c.latitude ?? pos?.latitude, longitude: c.longitude ?? pos?.longitude);
        _photos = [..._photos, ph];
        _modifie = true;
      });
      if (pos == null && mounted) {
        ScaffoldMessenger.of(context).showSnackBar(const SnackBar(
            content: Text('Photo enregistrée sans position GPS (localisation désactivée ou refusée).')));
      }
    } finally {
      if (mounted) setState(() => _photoEnCours = false);
    }
  }

  Future<Position?> _position() async {
    try {
      if (!await Geolocator.isLocationServiceEnabled()) return null;
      var perm = await Geolocator.checkPermission();
      if (perm == LocationPermission.denied) perm = await Geolocator.requestPermission();
      if (perm == LocationPermission.denied || perm == LocationPermission.deniedForever) return null;
      try {
        return await Geolocator.getCurrentPosition(
          locationSettings: const LocationSettings(accuracy: LocationAccuracy.high, timeLimit: Duration(seconds: 25)),
        );
      } catch (_) {
        return await Geolocator.getLastKnownPosition();
      }
    } catch (_) {
      return null;
    }
  }

  Future<void> _supprimerPhoto(Photo ph) async {
    final base = Services.de(context).base;
    await base.supprimerPhoto(ph.id);
    try {
      await File(ph.chemin).delete();
    } catch (_) {}
    setState(() {
      _photos = _photos.where((x) => x.id != ph.id).toList();
      _modifie = true;
    });
  }

  Future<bool> _quitter() async {
    if (!_modifie || !_editable) return true;
    final r = await showDialog<String>(
      context: context,
      builder: (d) => AlertDialog(
        shape: const RoundedRectangleBorder(),
        title: const Text('Quitter sans enregistrer ?'),
        content: const Text('Vos modifications de taux, jalons ou commentaire seront perdues. Les photos restent attachées.'),
        actions: [
          TextButton(onPressed: () => Navigator.pop(d, 'rester'), child: const Text('Rester')),
          TextButton(onPressed: () => Navigator.pop(d, 'quitter'), child: const Text('Quitter')),
          FilledButton(onPressed: () => Navigator.pop(d, 'brouillon'), child: const Text('Enregistrer')),
        ],
      ),
    );
    if (r == 'brouillon') {
      await _enregistrer(envoyer: false);
      return false; // _enregistrer ferme déjà l'écran
    }
    return r == 'quitter';
  }

  @override
  Widget build(BuildContext context) {
    final f = _fiche;
    final c = _constat;
    final tt = Theme.of(context).textTheme;
    if (f == null || c == null) {
      return Scaffold(appBar: AppBar(), body: const Center(child: CircularProgressIndicator()));
    }
    final app = c.appEstime(f);
    return PopScope(
      canPop: false,
      onPopInvokedWithResult: (pop, _) async {
        if (pop) return;
        final nav = Navigator.of(context);
        if (await _quitter() && mounted) nav.pop();
      },
      child: Scaffold(
        appBar: AppBar(
          title: Text(f.noeud.split(' · ').first),
          bottom: const PreferredSize(preferredSize: Size.fromHeight(3), child: FiletDegrade()),
        ),
        body: ListView(
          padding: const EdgeInsets.fromLTRB(20, 20, 20, 140),
          children: [
            Text(f.noeud.contains(' · ') ? f.noeud.split(' · ').skip(1).join(' · ') : f.noeud, style: tt.headlineSmall),
            const SizedBox(height: 6),
            Wrap(spacing: 6, runSpacing: 6, crossAxisAlignment: WrapCrossAlignment.center, children: [
              Text('Période ${f.periode}', style: tt.bodySmall),
              Pastille.statut(f.statut),
              Pastille.statut(c.etat),
            ]),
            if (c.etat == EtatConstat.erreur && c.erreur != null) ...[
              const SizedBox(height: 14),
              Container(
                padding: const EdgeInsets.all(12),
                color: Seap.critiqueFond,
                child: Row(crossAxisAlignment: CrossAxisAlignment.start, children: [
                  const Icon(Icons.error_outline, color: Seap.critique, size: 20),
                  const SizedBox(width: 8),
                  Expanded(child: Text('Refusé par le serveur : ${c.erreur}', style: const TextStyle(color: Seap.critique))),
                ]),
              ),
            ],
            if (!f.modifiable) ...[
              const SizedBox(height: 14),
              Container(
                padding: const EdgeInsets.all(12),
                color: Seap.verifierFond,
                child: Text(
                  'Déclaration ${libelleStatut(f.statut).toLowerCase()} : elle n\'est plus modifiable pour cette période '
                  '(lecture seule, selon le dernier téléchargement).',
                  style: const TextStyle(color: Seap.verifier),
                ),
              ),
            ],
            const SizedBox(height: 20),
            _BlocApp(app: app, precedent: f.appPrecedent),
            const SizedBox(height: 28),
            const Surtitre('01', 'Avancement par phase'),
            ...f.phases.map((ph) => _Phase(
                  phase: ph,
                  constat: c,
                  editable: _editable,
                  onChange: _changer,
                )),
            const SizedBox(height: 28),
            const Surtitre('02', 'Photos géolocalisées'),
            Text('Preuves visuelles du constat, avec la position GPS du téléphone au moment de la prise de vue.',
                style: tt.bodySmall),
            const SizedBox(height: 12),
            _Photos(photos: _photos, editable: _editable, onSupprimer: _supprimerPhoto),
            if (_editable) ...[
              const SizedBox(height: 12),
              OutlinedButton.icon(
                onPressed: _photoEnCours ? null : _prendrePhoto,
                icon: _photoEnCours
                    ? const SizedBox(width: 18, height: 18, child: CircularProgressIndicator(strokeWidth: 2))
                    : const Icon(Icons.photo_camera_outlined),
                label: Text(_photoEnCours ? 'Localisation…' : 'Prendre une photo'),
              ),
            ],
            const SizedBox(height: 28),
            const Surtitre('03', 'Commentaire'),
            TextField(
              controller: _commentaire,
              enabled: _editable,
              minLines: 3,
              maxLines: 8,
              onChanged: (_) => _modifie = true,
              decoration: const InputDecoration(hintText: 'Constat sur place, difficultés, écarts au planning…'),
            ),
            const SizedBox(height: 20),
            if (_editable)
              Container(
                color: Seap.surface,
                child: SwitchListTile(
                  value: c.soumettre,
                  onChanged: (v) => _changer(c.copie(soumettre: v)),
                  activeThumbColor: Seap.encre,
                  title: const Text('Soumettre au validateur à l\'envoi'),
                  subtitle: const Text('Sinon, la déclaration reste en brouillon dans SEAP.'),
                ),
              ),
          ],
        ),
        bottomNavigationBar: _editable
            ? SafeArea(
                child: Container(
                  decoration: const BoxDecoration(color: Seap.fond, border: Border(top: BorderSide(color: Seap.filet))),
                  padding: const EdgeInsets.fromLTRB(16, 12, 16, 12),
                  child: Row(children: [
                    Expanded(
                      child: OutlinedButton(
                        onPressed: () => _enregistrer(envoyer: false),
                        child: const Text('Brouillon'),
                      ),
                    ),
                    const SizedBox(width: 12),
                    Expanded(
                      flex: 2,
                      child: FilledButton.icon(
                        onPressed: () => _enregistrer(envoyer: true),
                        icon: const Icon(Icons.send_outlined, size: 18),
                        label: const Text('Enregistrer et envoyer'),
                      ),
                    ),
                  ]),
                ),
              )
            : null,
      ),
    );
  }
}

class _BlocApp extends StatelessWidget {
  const _BlocApp({required this.app, required this.precedent});
  final double app;
  final double precedent;
  @override
  Widget build(BuildContext context) {
    final delta = app - precedent;
    return Container(
      padding: const EdgeInsets.all(16),
      color: Seap.encre,
      child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
        const Text('AVANCEMENT PHYSIQUE PONDÉRÉ (APP)',
            style: TextStyle(color: Colors.white70, fontSize: 11, letterSpacing: 1.4)),
        const SizedBox(height: 6),
        Row(crossAxisAlignment: CrossAxisAlignment.end, children: [
          Text(pct(app),
              style: const TextStyle(fontFamily: Seap.titre, fontSize: 40, fontWeight: FontWeight.w300, color: Colors.white)),
          const SizedBox(width: 12),
          Padding(
            padding: const EdgeInsets.only(bottom: 8),
            child: Text(
              '${delta >= 0 ? '+' : '−'}${pct(delta.abs())} depuis ${pct(precedent)}',
              style: const TextStyle(color: Seap.cyan, fontSize: 13),
            ),
          ),
        ]),
        const SizedBox(height: 10),
        Stack(children: [
          Container(height: 4, color: Colors.white24),
          FractionallySizedBox(
            widthFactor: (app / 100).clamp(0, 1),
            child: Container(height: 4, decoration: const BoxDecoration(gradient: Seap.degrade)),
          ),
        ]),
        const SizedBox(height: 8),
        const Text('Estimation locale (somme poids × taux). Le serveur recalcule à la réception.',
            style: TextStyle(color: Colors.white60, fontSize: 12)),
      ]),
    );
  }
}

class _Phase extends StatelessWidget {
  const _Phase({required this.phase, required this.constat, required this.editable, required this.onChange});
  final PhaseSaisie phase;
  final Constat constat;
  final bool editable;
  final ValueChanged<Constat> onChange;

  @override
  Widget build(BuildContext context) {
    final tt = Theme.of(context).textTheme;
    final ph = phase;
    double taux;
    if (ph.parJalons) {
      taux = ph.jalons.where((j) => constat.jalons.contains(j.id)).fold(0.0, (s, j) => s + j.poidsDansPhase).clamp(0, 100);
    } else {
      taux = constat.taux[ph.phaseId] ?? 0;
    }
    return Container(
      margin: const EdgeInsets.only(bottom: 12),
      decoration: const BoxDecoration(border: Border(left: BorderSide(color: Seap.encre, width: 3))),
      padding: const EdgeInsets.fromLTRB(14, 4, 0, 4),
      child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
        Row(children: [
          Expanded(
            child: Text('${ph.code} · ${ph.libelle}', style: tt.titleMedium),
          ),
          Text(pct(taux, decimales: 0), style: const TextStyle(fontFamily: Seap.titre, fontSize: 18)),
        ]),
        Text(
          'Poids ${pct(ph.poids, decimales: 0)} · précédent ${pct(ph.tauxPrecedent, decimales: 0)} · '
          '${ph.parJalons ? 'mesure par jalons' : 'taux estimé'}',
          style: tt.bodySmall,
        ),
        if (!ph.parJalons)
          Slider(
            value: taux.clamp(0, 100),
            min: 0,
            max: 100,
            divisions: 20,
            label: pct(taux, decimales: 0),
            onChanged: editable
                ? (v) => onChange(constat.copie(taux: {...constat.taux, ph.phaseId: v.roundToDouble()}))
                : null,
          )
        else
          ...ph.jalons.map((j) {
            final coche = constat.jalons.contains(j.id);
            return CheckboxListTile(
              contentPadding: EdgeInsets.zero,
              dense: true,
              controlAffinity: ListTileControlAffinity.leading,
              value: coche,
              // un jalon retenu à une période antérieure reste acquis
              onChanged: (!editable || j.franchiAvant)
                  ? null
                  : (v) {
                      final s = {...constat.jalons};
                      v == true ? s.add(j.id) : s.remove(j.id);
                      onChange(constat.copie(jalons: s));
                    },
              title: Text(j.libelle),
              subtitle: Text([
                '${pct(j.poidsDansPhase, decimales: 0)} de la phase',
                if (j.datePrevue != null) 'prévu le ${j.datePrevue!.split('-').reversed.join('/')}',
                if (j.franchiAvant) 'acquis',
                if (j.preuveRequise) 'preuve requise',
              ].join(' · ')),
              secondary: j.preuveRequise ? const Icon(Icons.verified_outlined, color: Seap.bleu, size: 20) : null,
            );
          }),
      ]),
    );
  }
}

class _Photos extends StatelessWidget {
  const _Photos({required this.photos, required this.editable, required this.onSupprimer});
  final List<Photo> photos;
  final bool editable;
  final ValueChanged<Photo> onSupprimer;

  @override
  Widget build(BuildContext context) {
    if (photos.isEmpty) {
      return Container(
        height: 80,
        color: Seap.surface,
        alignment: Alignment.center,
        child: const Text('Aucune photo', style: TextStyle(color: Seap.encre3)),
      );
    }
    return GridView.count(
      crossAxisCount: 3,
      shrinkWrap: true,
      physics: const NeverScrollableScrollPhysics(),
      mainAxisSpacing: 6,
      crossAxisSpacing: 6,
      children: photos
          .map((ph) => GestureDetector(
                onLongPress: editable && !ph.envoyee
                    ? () async {
                        final ok = await showDialog<bool>(
                          context: context,
                          builder: (d) => AlertDialog(
                            shape: const RoundedRectangleBorder(),
                            title: const Text('Supprimer cette photo ?'),
                            actions: [
                              TextButton(onPressed: () => Navigator.pop(d, false), child: const Text('Annuler')),
                              FilledButton(onPressed: () => Navigator.pop(d, true), child: const Text('Supprimer')),
                            ],
                          ),
                        );
                        if (ok == true) onSupprimer(ph);
                      }
                    : null,
                child: Stack(fit: StackFit.expand, children: [
                  Image.file(File(ph.chemin), fit: BoxFit.cover, cacheWidth: 360,
                      errorBuilder: (_, _, _) => Container(color: Seap.surface2, child: const Icon(Icons.broken_image))),
                  Positioned(
                    left: 0,
                    right: 0,
                    bottom: 0,
                    child: Container(
                      color: Colors.black54,
                      padding: const EdgeInsets.symmetric(horizontal: 4, vertical: 2),
                      child: Row(children: [
                        Icon(ph.latitude != null ? Icons.place : Icons.location_off, size: 12, color: Colors.white),
                        const SizedBox(width: 2),
                        Expanded(
                          child: Text(
                            ph.latitude != null
                                ? '${ph.latitude!.toStringAsFixed(4)}, ${ph.longitude!.toStringAsFixed(4)}'
                                : 'sans GPS',
                            overflow: TextOverflow.ellipsis,
                            style: const TextStyle(color: Colors.white, fontSize: 9),
                          ),
                        ),
                        if (ph.envoyee) const Icon(Icons.cloud_done, size: 12, color: Seap.cyan),
                      ]),
                    ),
                  ),
                ]),
              ))
          .toList(),
    );
  }
}
