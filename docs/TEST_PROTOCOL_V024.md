# Protocole d'écoute et de mesure — Sonic Sphere v0.24.0-alpha01 (Pixel 6a, Android 16)

> **État : aucune étape de ce protocole n'a été exécutée.** Aucune écoute humaine, aucun test sur Pixel 6a, aucun test instrumenté ni sur émulateur n'a été réalisé pour la v0.24.0-alpha01. Les mesures publiées sont des mesures **JVM hors temps réel** (`docs/measurements/v024/`), pas des mesures d'écoute ni de téléphone. La v0.24.0-alpha01 reste une **pré-release de test** tant que ce protocole n'est pas rempli et validé.

---

## 1. Objectif

Vérifier sur l'appareil de référence (**Pixel 6a physique, Android 16**) avec des **écouteurs stéréo** :
1. que la spatialisation v0.24 est **perceptible** (CINÉMATIQUE et DREAMSCAPE, spatialisation activée vs désactivée) ;
2. que les sons sont beaux, adaptés au morceau, et que les cloches / notes mélodiques n'apparaissent plus hors contexte ;
3. que la musique reste intacte (pas de baisse de niveau gênante, pas de déséquilibre, voix intelligible, aucun clic / coupure / grésillement) ;
4. que le rendu temps réel tient sur l'appareil (pas de coupure, CPU / mémoire / échauffement raisonnables).

## 2. Matériel et préparation

| Élément | Exigence |
|---|---|
| Téléphone | **Pixel 6a** physique, Android 16 (ou version la plus récente disponible), batterie > 60 %, mode avion ou notifications coupées, volume média à 50–60 %. |
| Écouteurs | **Écouteurs filaires stéréo** (référence, pas de traitement spatial du casque). Option : comparer avec des écouteurs Bluetooth (noter la différence ; l'audio Bluetooth peut être retraité par le casque). |
| Pièce | Calme, position d'écoute stable, même volume pour toutes les paires A/B. |
| Poste | `adb` (Android Platform Tools), le dépôt cloné (WAV et script), l'APK de la pré-release. |
| Durée | ~2 h d'écoute attentive (peut être fractionnée) + 3 sessions de stabilité de 15–20 min. |

### 2.1 Installation et copie des WAV

```bash
# APK de la pré-release v0.24.0-alpha01 (voir README, section Installer sur Android)
adb install -r SonicSphere.apk

# WAV de démonstration (paires spatial on/off, scénarios, extraits, sons isolés)
adb push docs/measurements/v024/wav/. /sdcard/Music/SonicSphere_v024/
```

Vérifier la version installée : `adb shell dumpsys package com.sonicsphere | grep -E "versionName|versionCode"` → `0.24.0-alpha01` / `31`.

### 2.2 Outil de mesure appareil

```bash
# Relevés toutes les 5 s pendant 15 min (batterie, température, mémoire, CPU, underruns)
scripts/measure_android_v024.sh ~/mesures_v024_pixel6a 900
```

Le script (fourni dans `scripts/measure_android_v024.sh`, non exécuté ici) écrit : `device_info.txt`, `device_metrics.csv`, `logcat_audio.txt`, `audio_flinger.txt`. Il ne remplace pas la grille d'écoute.

## 3. Partie A — écoute A/B des WAV (sans l'application)

Ouvrir les fichiers dans l'ordre indiqué avec un lecteur respectant le format (WAV PCM 16 bits ; les WAV spatiaux sont à 48 kHz, les scénarios/effets seuls à 24 kHz). **Ne pas normaliser le volume entre les fichiers** : les niveaux relatifs font partie du test. Pour chaque paire, écouter 2 fois : « off » puis « on », puis l'inverse.

### 3.1 Paires spatialisation désactivée / activée (48 kHz, `wav/spatial_*.wav`)

| Paire | Fichiers | Question principale |
|---|---|---|
| Traversée gauche → droite | `spatial_left_to_right_off.wav` / `spatial_left_to_right_on.wav` | Le son traverse-t-il réellement d'une oreille à l'autre ? |
| Pierre dans l'eau calme | `spatial_stone_in_water_off.wav` / `spatial_stone_in_water_on.wav` | Centre → expansion → propagation autour → éloignement ? |
| Propagation circulaire | `spatial_circular_propagation_off.wav` / `spatial_circular_propagation_on.wav` | Sensation de rotation autour de la tête ? |
| Sphère avant → arrière | `spatial_sphere_front_to_back_on.wav` | Impression de passage « derrière » (indice simulé) ? |
| Convergence en spirale | `spatial_convergence_spiral_on.wav` | Sensation de rapprochement / convergence ? |

### 3.2 Scènes complètes (24 kHz, `wav/scenario_*.wav`)

Pour chacune des 7 scènes — `build_drop`, `break_resume`, `cuts`, `calm`, `electronic_voice_bass`, `rock`, `orchestral_build` — écouter :
`scenario_<nom>_cinematic_spatial_off.wav`, `scenario_<nom>_cinematic_spatial_on.wav`, `scenario_<nom>_dreamscape_spatial_off.wav`, `scenario_<nom>_dreamscape_spatial_on.wav`.
Sources de référence : `scenario_<nom>_original.wav` et `scenario_<nom>_director.wav` (chemins v0.22 inchangés).

### 3.3 Extraits réels (24 kHz, `wav/real_excerpt_*.wav`)

| Extrait | Fichiers fournis | Écoute attendue |
|---|---|---|
| `calm_piano` | original, director, cinematic_spatial_on, dreamscape_spatial_on | CINÉMATIQUE : aucun ajout. DREAMSCAPE : scène calme « Pierre dans l'eau calme », puis repos, pas de succession. |
| `electronic_dense` | original, cinematic_spatial_on, dreamscape_spatial_on | Aucune cloche, aucun son électronique systématique, basses non ajoutées, bus présent malgré la musique forte. |
| `voice_choir` | cinematic_spatial_on, dreamscape_spatial_on | Voix intacte, pas de masquage, pas de note mélodique sous la voix. |
| `melancholic_nocturne` | dreamscape_spatial_on | Textures douces, pas d'impact. |
| `epic_orchestra` | cinematic_spatial_on | Cordes / nappes cohérentes. |

### 3.4 Sons isolés (`wav/sounds/qc_<id>.wav`)

26 fichiers : 20 nouveaux sons + 6 sons retravaillés (mono 24 kHz, normalisés à −1,9 dBFS). Écouter chaque fichier et noter : naturel (0–4), identité reconnaissable (0–4), agressivité / stridence (0 = aucune, 4 = forte), artefacts (clic, souffle permanent, boucle).

### 3.5 Grille A/B (à remplir)

Échelle 0–4 : 0 = aucune différence perceptible, 1 = à peine, 2 = nette, 3 = évidente, 4 = très évidente. Pour chaque paire « off / on » :

| Paire | Différence perçue (0–4) | Direction / mouvement identifiable ? (G/D, proche/loin, autour, avant/arrière) | Naturel (0–4) | Musique perturbée ? (0–4) | Clic / coupure ? (O/N) | Commentaire |
|---|---|---|---|---|---|---|
| left_to_right | | | | | | |
| stone_in_water | | | | | | |
| circular_propagation | | | | | | |
| sphere_front_to_back | | | | | | |
| convergence_spiral | | | | | | |
| build_drop (CINE) | | | | | | |
| break_resume (CINE) | | | | | | |
| cuts (CINE) | | | | | | |
| calm (DREAM) | | | | | | |
| electronic_voice_bass (CINE) | | | | | | |
| electronic_voice_bass (DREAM) | | | | | | |
| rock (CINE) | | | | | | |
| rock (DREAM) | | | | | | |
| orchestral_build (CINE) | | | | | | |
| calm_piano (DREAM) | | | | | | |
| electronic_dense (CINE) | | | | | | |
| voice_choir (DREAM) | | | | | | |

## 4. Partie B — écoute dans l'application

Utiliser **trois morceaux locaux** (idéalement : un morceau électronique avec voix et basses — p. ex. « I Really Want to Stay at Your House » si vous en possédez une copie légale —, un morceau rock, un morceau calme au piano), plus au choix les extraits de `docs/measurements/v024/wav` copiés sur le téléphone. Pour chaque morceau, écouter 2–3 minutes par mode dans cet ordre : **DIRECTOR** (référence v0.22), **CINÉMATIQUE**, **DREAMSCAPE**. Activer SMART Immersive dans l'onglet SMART ; ouvrir le panneau de diagnostics avancés (section « Mise en scène contextuelle et spatialisation (v0.24) »).

| Critère | DIRECTOR (référence) | CINÉMATIQUE | DREAMSCAPE |
|---|---|---|---|
| Musique fidèle à l'original (0–4) | | | |
| Déplacement des sons autour de la tête (0–4) | | | |
| Mouvement identifiable (direction, distance, sphère) (0–4) | | | |
| Sons cohérents avec le morceau (0–4) | | | |
| Cloches / notes cristallines incongrues (O/N ; lesquelles) | | | |
| Voix intelligible (0–4) | | | |
| Basses inchangées (0–4) | | | |
| Aucun clic / coupure / grésillement (O/N) | | | |
| Respect des silences / pas de surcharge (0–4) | | | |
| Fatigue auditive après 3 min (0 = aucune, 4 = forte) | | | |
| Préférence globale (0–4) | | | |

### 4.1 Diagnostics à relever (pendant l'écoute, au moins 3 scènes par mode)

Relever dans le panneau SMART / le JSON `smartStage*` de `PlasmaScreen` :

| Champ | Valeur observée |
|---|---|
| Profil musical détecté + confiance | |
| Contexte musical (voix, basses, dense, brillant, calme) | |
| Événement détecté | |
| Son sélectionné + raison du choix + compatibilité | |
| Mouvement sélectionné | |
| Gain spatial demandé / **gain spatial réellement appliqué** | |
| Énergie spatiale mesurée (%) / ILD max (dB) | |
| Équilibre L/R (dB) / niveau de sortie (dB) | |
| État du moteur spatial / état du bus (RMS, crête) | |
| Raison du NO_OP ou du refus d'un son | |

Critère de cohérence des diagnostics : le **gain spatial appliqué** doit être > 0 pendant un cue audible (CINÉMATIQUE / DREAMSCAPE) ; quand spatialisation est désactivée ou qu'aucun cue n'est joué, il doit être 0 avec une raison lisible. Si le gain appliqué est nul alors qu'un cue est audible, noter le cas (régression).

## 5. Partie C — stabilité, CPU, mémoire, échauffement (Pixel 6a)

1. Lancer `scripts/measure_android_v024.sh ~/mesures_v024_pixel6a 900` (relevé toutes les 5 s).
2. Session 1 : 15 min CINÉMATIQUE sur un morceau dense, écran allumé, volume 50 %.
3. Session 2 : 15 min DREAMSCAPE sur un morceau calme puis dense.
4. Session témoin : 15 min sans SMART (SMART Immersive désactivé), même morceau, même volume.
5. Relever dans `device_metrics.csv` : niveau et température batterie (début / fin), PSS mémoire, CPU du processus, underruns ; dans `logcat_audio.txt` : `underrun`, `AudioTrack error`, crash, ANR.

Seuils indicatifs (à confirmer sur l'appareil) : aucun crash / ANR ; aucun underrun supplémentaire pendant les sessions SMART par rapport au témoin ; pas de coupure audible ; hausse de température batterie ≤ 8 °C ; autonomie des sessions SMART à ±20 % du témoin ; mémoire stable (pas de croissance continue) ; interface fluide.

## 6. Critères de réussite de la v0.24

- [ ] Pour au moins **4 des 5 paires spatiales** (3.1) : différence perçue ≥ 2, avec mouvement identifiable.
- [ ] Sur les scènes `build_drop`, `cuts`, `electronic_voice_bass`, `calm` : la version « on » est perçue différente de « off » (≥ 2) et la musique reste fidèle (perturbation ≤ 1).
- [ ] Aucune cloche ni note cristalline inappropriée sur les morceaux électroniques / rock (parties A et B).
- [ ] Voix intelligible (≥ 3) sur `voice_choir`, `electronic_voice_bass` et le morceau électronique avec voix.
- [ ] Aucun clic, coupure ou grésillement permanent signalé.
- [ ] DIRECTOR reste la référence : musique fidèle, aucun ajout gênant.
- [ ] Diagnostics : gain spatial appliqué > 0 pendant les cues, 0 sinon avec raison lisible.
- [ ] Sessions de stabilité : aucun crash / ANR / coupure, underruns inchangés.

**Si une paire spatiale n'est pas perçue différente (score ≤ 1) : la spatialisation v0.24 n'est pas validée perceptivement pour ce mouvement.** Le noter tel quel, joindre les mesures, et ne pas considérer la v0.24 comme stable.

## 7. Ce que ce protocole peut valider — et ce qu'il ne peut pas

- **Peut valider** : la perception réelle des mouvements avec des écouteurs, le naturel et la cohérence des sons, l'intelligibilité de la voix, la stabilité temps réel, le CPU / la mémoire / l'échauffement / les underruns sur Pixel 6a Android 16, le rendu du moteur audio Android (AudioTrack, sortie filaire / Bluetooth).
- **Ne peut pas valider** : une HRTF complète (le panneur v0.24 reste un HRTF-lite à indices simulés), la perception sur d'autres appareils / écouteurs, l'usage en haut-parleur (non prévu), ni la qualité artistique universelle.
- **Limite des tests JVM** : `V024StageTest`, `V024BenchQcTest` et `V024AbComparisonTest` démontrent que les échantillons de sortie diffèrent, que les mouvements sont mesurables sur le bus de scène et que les règles de refus s'appliquent. Ils **ne démontrent pas** que la spatialisation s'entend, ni que les sons plaisent.

## 8. Restitution

Joindre : la grille 3.5 et 4 remplies, le tableau 4.1 (3 scènes par mode), le dossier `mesures_v024_pixel6a/` (CSV + journaux), les captures d'écran des diagnostics, et une phrase de conclusion par critère de la section 6.
