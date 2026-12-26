# Sonic Sphere v0.7.2-alpha01 — Audit produit et rapport de version

Date : 26/12/2026 · base `v0.7.1-alpha01` (commit distant `9db38edb`, arbre `31495d67…`,
identique à la base locale) · branche `v0.7.2-alpha01` · `versionName 0.7.2-alpha01` ·
`versionCode 11` · Android 10–15 (API 29–35) · paquet `com.sonicsphere`.
Statuts : **VERIFIED**, **PARTIALLY VERIFIED**, **NOT VERIFIED**, **BLOCKED**.

## A. État initial vérifié

| Élément | Valeur vérifiée |
|---|---|
| Branche/tag distant `v0.7.1-alpha01` | commit `9db38edb1c44ce09878828b8a5923b15767229ce`, arbre `31495d67bfd22eb56dcaf94eb8102b493c5b181a` |
| `main` | `07668559c45c62a2a926d8b7867594d7bff39ce7` |
| Base locale | branche `v0.7.1-alpha01`, tête `eff143a` (même arbre que le distant), `ops_tmp/` non suivi |
| Release `v0.7.1-alpha01` | existante, pré-release ; assets `SonicSphere.apk` (27 358 209 o, SHA-256 `4ea1bcaa…770d`) et `.sha256` |
| Tests/builds de référence | 296 tests JVM / 34 suites, lint 0 erreur / 14 avertissements, debug 35 311 876 o, release 27 358 209 o, versionCode 10 |
| Documentation | `PRODUCT_AUDIT_V071.md`, `ARCHITECTURE_V071.md`, `DSP_VALIDATION_V071.md`, `SPATIAL_VALIDATION_V071.md`, `AUDIO_DEVICE_COMPATIBILITY_V071.md`, `TEST_REPORT_V071.md` lus |

Défauts constatés à l'audit initial : normalisation absente ; volume logiciel absent ; bouton
Paramètres mort sur les pages HTML autres que l'accueil (bouton `<button>` sans action, gestion
après `if (!S) return;`) ; navigation plate sans retour précédent ; visualisations HTML
synthétiques (4 styles sur 6, boucles `requestAnimationFrame` hors son, gel en bypass) ;
visualiseur Compose avec allocations par image et buffers périmés en pause ; FFT calculée
même écran caché ; aucune lecture ReplayGain/R128.

## B. Normalisation

- **Algorithme** : EBU R128 / ITU-R BS.1770 (K-weighting, blocs 400 ms gated −70 LUFS / −10 LU),
  short-term 3 s pour SMART, true peak estimé 4× (FIR 12 taps), gain cible borné + protection
  crêtes 0,97, lissage par échantillon, limiteur final.
- **Modes** : OFF, TRACK, SMART. **Pas de mode ALBUM** (pas de gain album fiable sans
  pré-décodage SAF de tout l'album).
- **Cible** : −16 LUFS par défaut (−24…−12), intensité 0…100 %, transition 100…5000 ms
  (défaut 1000), boost max 12 dB, cut max 18 dB, protection crêtes activée.
- **Sources** : tags ReplayGain/R128 du fichier → cache local → mesure progressive (2 s). Données
  absentes/invalides ignorées.
- **Mesures JVM** : 20 dB d'écart → ~20 LU ; gating silence validé ; true peak > peak
  échantillon ; seed −20 → +4 dB ; cible −16 → +6 dB lissé sans clic ; sortie ≤ 0,975.
- **Limites** : PCM Sonic Sphere seulement (pas les apps externes, BLOCKED) ; true peak estimé
  non certifié ; pas d'écoute réelle (NOT VERIFIED). Détails : `LOUDNESS_NORMALIZATION_V072.md`.

## C. Volume

- **Architecture** : gain flottant dans `EngineCore`, après master gain/normalisation, avant
  limiteur ; indépendant des effets, de la spatialisation, MIX, SMART, EQ et du volume Android.
- **Plage** : 0…150 % en amplitude linéaire (100 % = 0 dB, 150 % = +3,52 dB), pas de 5 % aux
  boutons, curseur 0…150, mute.
- **Protection** : lissage 30 ms (sans clic), limiteur final après gain (boost 150 % sur peak
  0,9 → sortie ≤ 0,98), alerte UI si le limiteur agit, verrou de latence en bypass.
- **Persistance** : `sonicsphere.output-state` v1 dans `sonic_sphere_prefs` ; restauration au
  démarrage sans lecture automatique ; reset → 100 %/off.
- **Synchronisation** : accueil HTML + Paramètres HTML + Home Compose + Settings Compose lisent
  `HubState`. Widget/overlay natifs non surchargés (inchangés). Détails : `VOLUME_CONTROL_V072.md`.

## D. Paramètres

- **Cause** : `bridge.js` ne traitait `header button[aria-label="Settings"]` qu'après
  `if (!S) return;` et les pages autres que l'accueil utilisaient un `<button>` sans action ;
  la page Settings ne distinguait pas retour précédent/accueil ; navigation plate.
- **Correction** : liens réels `<a href="settings.html">` sur toutes les pages (dont widget) ;
  gestion du clic avant le garde ; `SonicBridge.back()` + `NavigationHistory` (sans doublon,
  retour réel, Retour Android, sauvegarde d'état) en HTML et en Compose ; bouton Paramètres
  dans la barre supérieure Compose ; flèche Settings → écran précédent.
- **Écrans validés (JVM)** : les 7 pages HTML et les 12 écrans Compose par les tests de pile et
  d'assets. **Rendu tactile réel : NOT VERIFIED**. Détails : `NAVIGATION_VALIDATION_V072.md`.

## E. Visualisations

- **Inventaire** : Sonic Core, Waveform, Spectrum, Particles, Orbital, Neural (6 styles).
- **Réparées** : scripts synthétiques supprimés des 4 pages ; `bridge.js` seul dessinateur ;
  réaction au flux réel même en bypass ; Waveform + Neural ajoutés au HTML ; waveform PCM
  envoyée par `PlasmaScreen` ; pause → buffers vidés et horloge gelée ; allocations Neural/
  Orbital supprimées ; FFT sautée quand aucun écran de visualisation n'est visible ; sélection
  Compose synchronisée avec le défaut ; états vides « En veille / En attente du flux audio ».
- **Encore défectueuses** : aucune défaillance connue côté données ; rendu visuel, FPS et fuites
  mémoire **non vérifiés sur appareil** (NOT VERIFIED). Détails : `VISUALIZATIONS_V072.md`.

## F. DSP

- **Optimisations** : FFT/waveform conditionnées à `visualizerActive` ; tampons neuronaux
  préalloués ; chaîne neutre historique conservée bit-exacte ; ajout de l'étage de sortie
  (loudness+volume+limiteur) sans toucher aux coefficients des effets.
- **Performances** : aucune mesure CPU réelle sur appareil ; tests JVM existants inchangés
  (0,03–0,15 ms/bloc, 0,6–2,9 % temps réel). Aucune régression mesurée sur le bypass bit-exact
  et les tests DSP v0.7.1 (296 tests toujours verts).
- **Régressions éventuelles** : deux régressions détectées et corrigées pendant le développement
  (saut de latence au retour du bypass, clic au basculement bypass) ; validées par
  `EngineCoreTest` et `V051RegressionTest`. Stabilité 48 kHz, NaN/Inf, crêtes : vérifiées JVM.

## G. Tests

- **Nouveaux** : 50 tests / 6 suites (`LoudnessNormalizationTest` 14, `VolumeControlTest` 9,
  `NavigationHistoryTest` 9, `ReplayGainTest` 6, `VisualizationDataTest` 6, `NavigationAssetsTest` 6).
- **Total** : **346 tests JVM, 40 suites, 0 échec, 0 erreur, 0 ignoré** ; lint 0 erreur,
  14 avertissements. Aucun test supprimé ni affaibli.
- **Tests physiques** : aucun appareil, aucune écoute réelle, aucun test instrumenté
  (`androidTest` absent) ; Musicolet/externe BLOCKED. Rapport : `TEST_REPORT_V072.md`,
  protocole : `PIXEL6A_VALIDATION_CHECKLIST.md`.

## H. GitHub

- Branche dédiée `v0.7.2-alpha01` créée depuis `v0.7.1-alpha01` (jamais fusionnée dans `main`).
- Commits cohérents (moteur/DSP, musique/ReplayGain, UI/navigation/visuels, tests, docs/version).
- CI : workflow `Android CI` déclenché sur la branche après publication ; `Android Release` ne
  reconstruit pas l'APK (4 secrets de signature absents, limite déjà connue en v0.7.1).
- Release `v0.7.2-alpha01` préliminaire (`prerelease=true`, pas « latest ») avec
  `SonicSphere.apk` signé v2 et `SonicSphere.apk.sha256` ; provenance : build Release local des
  mêmes sources applicatives que la branche/tag, vérifié par arbre Git. Aucun APK non signé.
- Valeurs finales (commit, run CI, release id, SHA-256) consignées dans
  `docs/releases/v0.7.2-alpha01.md` et le rapport de conversation.

## I. Problèmes restants

1. Validation physique Pixel 6a, écoute réelle, latence/CPU/mémoire/batterie réels : NOT VERIFIED.
2. Audio externe (Musicolet, streaming) non normalisable sans API privilégiée : BLOCKED.
3. Mode ALBUM absent (choix documenté).
4. True peak estimé, pas un mètre certifié EBU.
5. Widget/overlay sans contrôle de volume dédié (choix de non-surcharge).
6. Signature CI `Android Release` toujours non configurée (APK publié construit localement).
7. Aucun test instrumenté/émulateur dans cette session.

## J. Évaluation sur 5 (honnête, avant validation appareil)

| Domaine | Note | Justification |
|---|---|---|
| Normalisation | 4,0 | Vraie mesure EBU R128 + true peak + tags + cache + modes, testée JVM ; pas d'écoute ni de validation Pixel. |
| Volume | 4,2 | Gain indépendant, 0–150 %, lissage, limiteur, persistance, UI synchronisée ; rendu UI non vu. |
| DSP | 4,3 | Graphe préservé bit-exact en neutre, protections vérifiées, optimisation FFT ; pas de mesure CPU appareil. |
| Spatialisation | 4,2 | Inchangée, tests v0.7.1 toujours verts ; validée JVM seulement. |
| MIX | 4,2 | Inchangé, persistance/autonomie v0.7.1 conservées ; validé JVM seulement. |
| SMART | 4,1 | Inchangé + normalisation SMART distincte testée ; pas de test subjectif. |
| Visualisations | 3,8 | 6 styles réels, plus de boucles fakes, données réelles et états vides ; rendu WebView/Compose non observé. |
| Navigation | 4,0 | Liens réels, pile sans doublon, Retour Android, tests ; tactile réel non testé. |
| Performances | 3,8 | FFT conditionnée et allocations réduites ; aucun profiling appareil. |
| Stabilité | 4,2 | 346 tests verts, 2 régressions corrigées, 0 NaN/clip en JVM ; pas de test longue durée. |
| **Maturité globale** | **3,9** | Alpha fonctionnelle et cohérente, bien testée JVM, mais validation physique/écoute encore requise. |

## Comparaison V0.7.1 → V0.7.2

| Axe | V0.7.1 | V0.7.2 |
|---|---|---|
| Fonctions audio | 22 blocs DSP, MIX, SMART, 6 visualiseurs, lecteur local | + normalisation EBU R128 (OFF/TRACK/SMART), + volume logiciel 0–150 %, tags ReplayGain/R128, cache loudness |
| DSP | chemin unique, limiteur avant bypass | chemin neutre bit-exact conservé + étage de sortie (normalisation → volume → limiteur) indépendant des effets et du bypass |
| Paramètres | accessible seulement depuis l'accueil HTML ; bouton mort ailleurs ; retour Accueil | lien réel sur les 7 pages + barre Compose ; pile `NavigationHistory` ; retour écran précédent et Retour Android |
| Visualisations | 4 styles HTML, animations synthétiques, gel en bypass, allocations | 6 styles HTML+Compose, PCM réel, réaction en bypass, états vides, pause propre, FFT sautée hors écran |
| Tests | 296 tests / 34 suites | **346 tests / 40 suites** (+50), 0 échec |
| Docs | 6 documents v0.7.1 | +8 documents v0.7.2 (`PRODUCT_AUDIT`, `ARCHITECTURE`, `LOUDNESS_NORMALIZATION`, `VOLUME_CONTROL`, `VISUALIZATIONS`, `NAVIGATION_VALIDATION`, `TEST_REPORT`, `PIXEL6A_VALIDATION_CHECKLIST`) |
| APK | 27 358 209 o, SHA-256 `4ea1bcaa…770d`, versionCode 10 | 27 438 809 o, SHA-256 `f5529122547effef54a0abecce18ddbe4d8f57e571727920e6eefc195ae89320`, versionCode 11 |
| Validation physique | non réalisée (checklist) | toujours non réalisée (checklist Pixel 6a actualisée) |
