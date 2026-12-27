# Notes de release — Sonic Sphere V0.7.4-alpha01

**Branche / tag :** `v0.7.4-alpha01` (non fusionnée dans `main`) · **versionCode 14** ·
`versionName 0.7.4-alpha01` · paquet `com.sonicsphere` · Android 10–15 (API 29–35).

Cette version répond aux régressions constatées personnellement sur la V0.7.3.1 : son spatial
distant/artificiel, canal qui disparaît, SMART imprévisible, visualiseurs inertes, presets non
gérables, overlay inaccessible, accueil surchargé.

## Moteur audio (priorité)

- **Spatialisation réécrite (`SpatialUnit`)** :
  - pan stéréo à puissance constante **borné** avec lit constant : le centre reste à 1,0 et
    l'oreille opposée garde toujours au moins ~28 % du centre (plus jamais de canal muet) ;
  - signal latéral d'origine conservé à 70–75 % et **non filtré** (image stéréo préservée) ;
  - distance douce : `1/(1+0,5·d)` soit −4,5 dB au maximum (au lieu de −8,6 dB) ; filtre d'air
    18 kHz → 7,5 kHz sur le mid seul (au lieu de 3,2 kHz) ; ombre de tête 18 → 6 kHz ;
  - ITD plafonné à 0,45 ms (au lieu de 0,68 ms) ; lissage par blocs (~35 ms).
- **Modes retunés** : 3D = placement statique fixe (`focus 0,25`, ~2,5 dB L/R, aucun mouvement) ;
  4D = orbite lente 0,11 Hz, rayon 0,70 ; 8D = orbite 0,18 Hz, rayon 1,0, réverbération 10 %
  amortie ; 16D = quatre couches réelles (0,07/0,13/0,21/0,31 Hz ; mix 32/25/18/16 %) ;
  360 = élargissement 3 bandes propre ; BINAURAL = stéréo conservée à 72 % (plus d'écrasement
  ×0,35) ; HORIZON adouci. Sortie **stéréo binaurale** : aucun mode ne prétend produire du
  multicanal physique.
- **Immersive 360** : réflexions précoces découplées gauche 12,5 ms / droite 21,3 ms, amorties
  séparément, **sans copie anti-phase du centre** (supprime l'effet « phaser »).
- **Bypass** : chemin bit-exact inchangé ; plafond limiteur 0,97 conservé.
- Les modes 8D/16D restent des profils créatifs : le traitement s'applique au mix stéréo entier
  (pas de séparation d'instruments).

## SMART

- Hystérésis renforcée : maintien candidat 1,5 s, intervalle minimal entre changements 6 s
  (+ maintien supplémentaire si ≥ 3 changements en 60 s), confiance minimale inchangée.
- **Le silence ne change plus le profil** : profil courant maintenu, mouvement gelé
  (`freezeMotion`), intensité réduite par pas de 0,06 jusqu'à 0,35, aucun événement de switch.
- Intensité lissée dans le même profil : pas maximal 0,08 par tick (20 Hz) avec bande morte
  0,015 — plus de saut brutal.
- Observabilité : `stableForMs` (durée de stabilité du candidat en attente) et `recentSwitches`
  (changements sur 60 s) exposés dans `SmartDecision` en plus des métriques, raison, confiance.
- Voice Anchor reste une **heuristique** de présence vocale estimée (jamais un séparateur de
  sources). MIX (enchaînement de scènes) et SMART (adaptation) restent distincts et séparés
  dans l'interface.

## Interface

- **Accueil épuré** : header, mini-lecteur, titre du mode + orbe ON/OFF, carte PRESET, carte
  **Contrôle du son** (Studio), et un panneau volume compact. Suppression du panneau SPATIAL
  MATRIX, des jauges factices BASS/CLARITY/SPACE et des libellés statiques de l'orbe
  (+7.2 dB / 6 WAVES). Normalisation, limiteur et protection crêtes restent dans Paramètres.
- **Page Modes** : catalogue complet des **30 modes réels** groupé par catégorie, avec nom,
  description, fonctionnement et limites ; chaque carte active le mode réel (`modeId`). Panneau
  Automatisation distinct SMART / MIX avec état (NONE/SMART/MIX) et curseur d'intensité
  globale 0–150 %.
- **Page Presets** : création nommée (« + NEW PRESET » ouvre un champ), renommage inline,
  duplication, suppression avec confirmation ; persistance après fermeture ; rechargement
  complet des paramètres ; presets système (`ap_*`) listés séparément comme **protégés**
  (chargement/duplication seulement). Le profil actif est correctement mis à jour après
  renommage ou suppression.
- **Studio** : panneau « CONTRÔLE DU SON » cohérent (volume 0–150 %, basses 0–12 dB, clarté,
  spatialisation/espace, intensité globale) en plus de l'EQ 10 bandes et du bouton A/B existants.
- **Visualiseurs** : les clés envoyées par `bridge.js` (`sonic_core`, `spectrum`, `orbital`) sont
  désormais acceptées : **Harmonic Plasma, Radial Spectrum et Sonar Rings** répondent au clic
  comme Particle Sphere, Waveform et Neural (données PCM/FFT réelles, aucun script synthétique).

## Overlay Android

- `OverlayService` devient un **service de premier plan** (`foregroundServiceType="specialUse"`,
  permission `FOREGROUND_SERVICE_SPECIAL_USE`, sous-type déclaré, notification basse priorité,
  `stopForeground` propre). Il reste actif au-dessus des autres applications sans dépendre du
  service audio.
- Avant activation, l'application vérifie `Settings.canDrawOverlays` ; si la permission manque,
  elle ouvre la page système « Afficher par-dessus les autres applications » et explique quoi
  faire. Carte **Overlay flottant** ajoutée dans Paramètres (autoriser / activer / désactiver).
- Limites documentées : les applications qui masquent volontairement les surcouches (banque,
  paiement, certains lecteurs) ne peuvent pas afficher l'overlay ; restrictions constructeurs
  possibles ; non testé ici sur appareil réel.

## Capture audio externe

- Audit : lecture stéréo par paires, ring 2 s, zéro-remplissage des manques — aucun bug de
  canal trouvé ; `read()` et le chemin de lecture sont sains.
- Limites inchangées et documentées : consentement `MediaProjection` + `RECORD_AUDIO`, capture
  limitée aux apps qui l'autorisent, silence sur les apps non capturables, pas d'annulation
  d'écho (le son capturé est réinjecté dans la sortie), résultat variable selon l'app source.

## Documentation et recherche open source

- `docs/AUDIT_V074.md` : matrice Problème / Cause / Preuve / Correction, état Git, historique
  des commits (les défauts spatiaux datent du commit initial `1af2510`, pas de v0.7.3).
- `docs/OPEN_SOURCE_RESEARCH_V074.md` : 13 projets évalués (licences, activité, Android) ;
  libmysofa et Steam Audio retenus pour une future HRTF mesurée, Resonance Audio rejeté
  (archivé), Essentia/aubio/TarsosDSP rejetés (AGPL/GPL), OpenAL Soft/libspatialaudio/SoundTouch
  écartés pour l'instant (LGPL), Oboe/SpeexDSP/Media3 recommandés pour plus tard. **Aucune
  nouvelle dépendance intégrée dans cette alpha.**
- `docs/TEST_REPORT_V074.md` : rapport complet avec statuts honnêtes.

## Limites connues (non vérifiées)

- Aucun test sur appareil réel ni écoute : tout le DSP est validé par tests JVM et mesures
  numériques uniquement (pas une validation audio réelle).
- Overlay, capture externe, rendu WebView réel et latence/CPU ne sont pas testés sur appareil.
- Le son spatial reste une approximation binaurale stéréo (HRTF-lite paramétrique), pas une
  HRTF mesurée ni du multicanal.
- La mission fournie était tronquée après la section 10 ; la publication suit le format des
  versions précédentes.
