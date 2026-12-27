# Normalisation de loudness — v0.7.2-alpha01

## 1. Standards et choix

- **ITU-R BS.1770 / EBU R128** : mesure K-weighting (high-shelf + high-pass RLB), blocs de
  400 ms (moyenne de 4 sous-blocs de 100 ms), gating absolu −70 LUFS puis relatif −10 LU,
  offset −0,691. Implémentation Kotlin maison, sans dépendance.
- **True peak** : estimation par suréchantillonnage 4× (3 phases interpolées, FIR sinc
  fenêtré 12 taps) en plus du peak échantillon.
- **ReplayGain / R128** : lecture des tags existants ; ReplayGain 2 (référence −18 LUFS) et
  `R128_TRACK_GAIN` Q7.8 (référence −23 LUFS).
- **Pas de bibliothèque ajoutée** : les implémentations Android open source examinees lors de
  l'audit (p. ex. wrappers libebur128) ajoutent un ABI natif/une licence pour un besoin couvert
  par ~450 lignes Kotlin testées ici ; aucune n'a été intégrée.

## 2. Modes

| Mode | Comportement |
|---|---|
| **OFF** | Aucun traitement ; chemin DSP historique conservé. |
| **TRACK** | Corrige chaque morceau vers la cible. Utilise d'abord le seed (tag ReplayGain/R128 ou cache local), puis la mesure intégrée gated dès 5 blocs. Le gain est lissé par échantillon selon le temps de transition ; le lissage s'applique aussi au changement de mode et de seed en cours de lecture (aucun saut). |
| **SMART** | Adaptatif : suit le short-term 3 s (≥ 1 s d'analyse) et ajuste progressivement le gain ; bande morte de 0,15 dB, lissage sur `transitionMs` ; conserve le gain courant au changement de piste et s'adapte. |

**ALBUM : non proposé.** Les fichiers sont accédés par URI SAF, sans gain album fiable dans
les tags de tous les formats ; pré-scanner l'album entier exigerait de décoder chaque piste
avant lecture. Ce choix est explicite dans l'UI et les réglages.

## 3. Calcul du gain

```
reference = mesure (intégrée ou short-term) si disponible, sinon seedLufs
desired = (targetLufs − reference) × intensité      (borné −maxCutDb .. +maxBoostDb)
si desired > 0 et protection crêtes :
    peak = max(samplePeak, seedPeak, truePeak)
    desired ≤ 20·log10(0,97 / peak)
arrondi 0,01 dB ; bande morte 0,15 dB en SMART
```

- Cible par défaut **−16 LUFS**, réglable −24…−12 LUFS (pas de 1).
- Intensité 0…1 (0 % = aucun gain, 100 % = correction complète).
- Transition 100…5000 ms, défaut **1000 ms** ; appliquée par lissage exponentiel par
  échantillon (pas de saut, pas de clic).
- Boost max 12 dB (limite 18), cut max 18 dB (limite 24).
- Protection crêtes : plafond 0,97 de peak estimé pour les boosts seulement ; les coupes ne
  sont pas limitées par les crêtes.
- Le limiteur de sécurité reste actif après la normalisation et le volume.

## 4. Seeds, cache, métadonnées

1. À l'import, `MusicMetadataReader` lit ≤ 512 Kio du fichier et extrait `REPLAYGAIN_TRACK_GAIN`,
   `REPLAYGAIN_TRACK_PEAK` et `R128_TRACK_GAIN` (ID3v2 TXXX, Vorbis/FLAC). Champs stockés dans
   `Track`, persistés dans la bibliothèque JSON (rétro-compatible).
2. Au changement de piste, `EngineHub` envoie le seed : tag → LUFS estimé (`référence − gain`),
   sinon cache local de mesure (`sonic_sphere_loudness`), sinon aucun seed.
3. Mesure réelle : le cache est mis à jour toutes les 10 s après ≥ 5 blocs si la valeur diffère
   de ≥ 0,2 dB. Source affichée : `metadata`, `cache`, `measured` ou `—`.
4. Données absentes/invalides (NaN, gain absurde, LUFS hors −60…0) : ignorées, gain 0 tant que
   la mesure n'est pas disponible. Aucun crash, aucune valeur inventée.

## 5. Portée et limites

- Normalise **uniquement le flux PCM traité par Sonic Sphere** (musique locale, démo, tonalité,
  WAV ; dans EngineCore, donc aussi le cas bypass avec étage de sortie). **N'affecte pas** les
  applications externes (Musicolet, streaming) : la capture externe reste beta et limitée
  (BLOCKED sans API privilégiée).
- Le true peak est une **estimation** 4×, pas un mètre certifié ; elle protège le boost du
  normaliseur, le limiteur final reste le garde-fou.
- La mesure est effectuée sur le PCM pré-DSP (avant EQ/compression spatiale) ; un morceau très
  compressé par les effets peut donc rester plus fort après traitement — comportement voulu
  (la normalisation ne compense pas les réglages utilisateur).
- Analyse non allocation-free côté UI, mais **allocation-free sur le thread audio** (ring
  buffers préalloués dans `LoudnessNormalizer`).
- Aucune écoute réelle ni validation Pixel 6a : voir `PIXEL6A_VALIDATION_CHECKLIST.md`.

## 6. Mesures JVM (VERIFIED, `LoudnessNormalizationTest` 14 tests)

- Différence de niveau 20 dB entre deux sinusoïdes 1 kHz → ~20 LU d'écart mesuré (tolérance 1 LU).
- Gating : 4 s de silence + 4 s de ton → loudness intégrée égale au ton seul (± 0,8 dB).
- True peak : sinusoïde fs/4 phase 45°, peak échantillon ≈ 0,566 → true peak estimé > 0,62 et ≤ 0,95.
- Seed −20 LUFS, cible −16 → +4 dB appliqué avant mesure ; passé 2 s, source `measured`.
- Boost protégé : gain plafonné par 20·log10(0,97/peak).
- Engine : seed −22 LUFS cible −16 → +6 dB lissé, pas de clic (pas maximal < 0,05), sortie
  plafonnée ≤ 0,975, aucun NaN ; source finale `measured`.
- **Transitions** : `engineModeToggleAndSeedChangeAreSmoothedMidPlayback` active TRACK avec un
  seed +6 dB en cours de lecture (premier bloc < 1 dB, pas de saut > 0,6 dB par bloc, cible
  atteinte), puis change le seed vers −4 dB (même garantie, convergence). `reset()` et les
  changements de mode/seed ne forcent plus `smoothNormGain` ; l'étage de sortie reste actif tant
  que le gain n'est pas revenu à l'unité.
- Codec : aller-retour exact, valeurs hors bornes assainies, JSON inconnu/version future/corrompu
  → `null`.
