# Sonic Sphere v0.18.0-alpha01 — Audit audio, corrections et restauration

Base : `v0.17.0-alpha01` (`b6ed48d8324ae887da22fae1d24afe8305dbba6`), branche `v0.18.0-alpha01`.
Version : versionCode 25, versionName `0.18.0-alpha01`.
Aucune release officielle publiée. Validation Pixel 6a / Android 16 **non réalisée** (appareil absent).

## A. Diagnostic

### A.1. Chaîne audio réelle (v0.17)

1. Décodage / lecture : `service/EngineHub.kt`, `core/music/PcmDspStage.kt` → buffers stéréo `inL/inR`.
2. Moteur : `core/engine/EngineCore.kt` `render(inL, inR, outL, outR, n)`.
   - copie dry, couches tonales (EQ, clarté), étage spatial parallèle (`spatial/` : `SpatialUnit`,
     `OrbitTrajectory`, `ImmersiveUnit`, `AmbisonicsUnit`), espace (`dsp/Space.kt` : reverb,
     widener, crossfeed, bass, Haas), dynamique (`dsp/Dynamics.kt`), normalisation loudness,
     gain maître, limiteur final.
   - `EngineCore.compile(plan)` transforme les `LayerConfig` en plans (`SpatialPlan`, etc.).
3. Planificateur : `AutomationStack` construit les couches depuis `Modes` (statique), MIX, ou
   `SmartEngine` + `ArtisticDirector` (SMART).
4. Bus atmosphérique : `EngineCore.setAtmosphere()` → `AtmosphereMixer.render()` ajouté **après**
   le limiteur, puis sortie audio.

### A.2. Cause du retour vers l'oreille droite

Mesures JVM (bruit blanc large bande identique L = R, RMS L/R par fenêtre, positif = droite) :

| Cas (avant correction) | Biais moyen | Fenêtres |
|---|---|---|
| Bypass (sans DSP) | 0,00 dB | 0,00 |
| Préréglage **3D Spatial** | **+5,57 dB** | +5,55 à +5,59 (permanent) |
| Couche `SPATIAL_3D` avec `focus = 0,25` | **+5,57 dB** | permanent (sine mono : +3,35 dB) |
| Préréglage **Horizon** (`focus = 0,1`) | **+3,57 dB** | permanent |
| Préréglage **Ambisonics FOA** | +2,99 dB sur 30 s | **−16,5 à +16,4 dB** (pan dur, ~10 s à droite par demi-tour) |
| 4D / 8D / 16D (orbites) | ≈ 0 sur un cycle complet | ±12 à ±13 dB (mouvement voulu, symétrique) |
| 360, Binaural, Focus, Concert, Cinéma, Ambient… | ≤ 0,2 dB | ≈ 0 |

Causes réelles identifiées, toutes dans le composant commun :

1. **`Modes.kt` — préréglage 3D Spatial : `"focus" to 0.25f`.**
   `EngineCore.computePose()` transforme `focus` en azimut fixe (`focus × π/2`), donc
   `SpatialUnit` applique un pan statique à droite (ITD + ombre de tête + gain) à chaque bloc.
   C'était le **seul indice spatial audible** de ce préréglage (les paramètres `width`/`hrtf` ne
   produisent rien sans `focus`). Le préréglage 3D est le mode par défaut ; `SmartEngine`
   démarre aussi sur `SPATIAL_3D` (`profile = lockedProfile ?: ModeId.SPATIAL_3D`, l. 842) et
   le profil verrouillé par défaut est `SPATIAL_3D` : SMART héritait donc du même biais tant
   qu'il restait sur ce profil.
2. **`Modes.kt` — préréglage Horizon : `focus 0.1f`** sur la couche `BINAURAL` → +3,6 dB à droite.
3. **`Spatial.kt` — `AmbisonicsUnit` : gain W doublé (`k * w` au décodage) et terme latéral
   surdimensionné.** Le champ tournait jusqu'à ±16–18 dB (pan dur à une oreille), avec une
   rotation lente (0,05 Hz) qui laissait le son à droite pendant ~10 s.
4. Les orbites 4D/8D/16D ne présentaient pas de biais moyen (symétriques sur un cycle) : leur
   excursion ±12 dB est le mouvement demandé. Aucun autre étage (reverb, widener, crossfeed,
   Haas, compresseur, limiteur, EQ) n'introduit de biais (tous ≤ 0,1 dB sur le signal centre).

Le signal original sans DSP est bit-à-bit identique à l'entrée et équilibré (0,00 dB).

### A.3. Pourquoi l'atmosphère était inaudible

1. **Silence par manque de marge** : `AtmosphereMixer.render()` calculait
   `room = min(max(0, 0.97 − musicPeak), 0.35)`. Or la musique sort du limiteur à ~0,9–0,97 FS :
   `room` valait 0 à 0,07 → le lit était coupé ou quasi inaudible sur toute musique normale.
2. **Bruitages jamais rendus** : `AtmosphereDirector` calculait `eventPending` (transitions,
   styles Cinematic/Dreamscape), mais `AtmosphereMixer` ne synthétisait aucun événement.
3. **Niveau réel très inférieur au niveau demandé** : les textures procédurales ont un facteur
   de crête élevé (pic mesuré ≈ 0,45 × niveau cible) ; même sans le bug de marge, le lit
   Director (cible 0,06) ne dépassait pas ~0,027 de pic.
4. **Dépendance au modèle** : le directeur ne propose rien sans prédiction IA fraîche
   (CLAP2-M + emotion42, présent dans `assets/models/`). C'est le comportement voulu
   (« ne jamais deviner ») ; il faut que SMART tourne, que l'IA locale soit activée et que sa
   confiance dépasse 0,25.
5. **Désactivation incomplète** : `setAtmosphere(false, null)` ne faisait que remettre les cibles
   à zéro ; le mixeur restait actif indéfiniment (traitement inutile).

### A.4. Les trois modes SMART Immersive

Il n'existe pas trois `ModeId` distincts : l'historique (v0.15–v0.17, `ARTISTIC_ATMOSPHERE_V015.md`,
`SmartScreen.kt`) définit **trois styles du bus Artistic Atmosphere** :

| Mode | Plafond du lit | Textures max | Bruitages |
|---|---|---|---|
| **Director** | 10 % FS | 1 | non |
| **Cinematic** | 18 % FS | 2 | oui (transitions, ≥ 8 s d'écart) |
| **Dreamscape** | 26 % FS | 3 | oui |

Ils étaient « indisponibles » en pratique car : opt-in désactivé par défaut, conditionnés à
SMART, et surtout **inaudibles** (marge nulle) et sans bruitages. L'interface ne les présentait
pas comme trois modes (simple ligne « Style »).

## B. Corrections

| Fichier | Modification |
|---|---|
| `core/modes/Modes.kt` | `SPATIAL_3D` : `focus 0.25 → 0`. Ajout d'un étage symétrique centré : `IMMERSIVE` (mix 0,65 ; largeur 0,65 ; air 0,5 ; réflexions 0,5) + `REVERB` courte (10 %). Somme des couches spatiales = 0,6 + 0,65 = 1,25 (pas d'avertissement `SPATIAL_STACK`). `HORIZON` : `focus 0.1 → 0`. Textes `howItWorks` mis à jour. |
| `core/spatial/Spatial.kt` | `AmbisonicsUnit` : décodage FOA correct (`w` sans double gain) et poids d'enceintes virtuelles `DECODE_WIDTH = 0.30` ; rotation douce, centrée en moyenne. |
| `core/atmosphere/AtmosphereEngine.kt` | `AtmosphereMixer` : le lit est rendu à son propre niveau (plus de `room` dépendant du pic musique) ; calibration `BED_GAIN = 2.2` ; plafond de style `setBedCap()` (10/18/26 %, max 35 %) ; **événements** : `triggerEvent()`, 3 bruitages procéduraux (carillon D5/A5/D6, nappe A3/E4/A4, étincelle E6/A6/E7), 2,6 s, enveloppe attaque/relâche, pic 0,16 FS, identiques L/R (centrés) ; arrêt automatique propre après fondu ou fin d'événement ; `setEnabled(false)` immédiat. |
| `core/engine/EngineCore.kt` | `setAtmosphere(enabled, levels, bedCap)` ; `triggerAtmosphereEvent()` ; mixage du bus avec **ducking de la musique** (attaque 10 ms, relâchement 140 ms) calculé pour que `musique × duck + lit ≤ 0,97 FS` (garde-fou 0,985) ; remise à zéro de l'état au reset/bypass ; le bus se réveille pour un événement même sans texture active. |
| `service/EngineHub.kt` | Passe `plan.maxBedLevel` comme plafond ; déclenche `engine.triggerAtmosphereEvent()` quand `plan.appliedToAudio && plan.eventPending` (Cinematic/Dreamscape uniquement). |
| `ui/SmartScreen.kt` | Carte renommée « SMART Immersive — Artistic Atmosphere (3 modes) », description des trois modes et de leur comportement, textes mis à jour. |
| `app/build.gradle.kts` | versionCode 25, versionName `0.18.0-alpha01`. |

États DSP : aucun état persistant de panoramique n'est conservé entre préréglages (les couches
sont compilées par `setParams` et les plans sortants sont fondus ; vérifié par le test de
transition 8D → 3D : biais résiduel −0,00 dB). Les filtres/délais gardent leur continuité
(pas de clic) ; le bus d'ambiance est vidé au bypass et à l'arrêt.

Transitions : le changement de préréglage utilise le fondu existant ; le panoramique revient au
centre en ≤ 1 s (mesuré −0,00 dB). Les événements d'ambiance ont une attaque de 120 ms.

## C. SMART Immersive — trois modes restaurés

- **Director** : 1 texture, plafond 10 %, aucun bruitage.
- **Cinematic** : 2 textures, plafond 18 %, bruitages doux sur transitions.
- **Dreamscape** : 3 textures, plafond 26 %, bruitages doux sur transitions.

Vérifié par `V018SmartImmersiveStylesTest` : budgets 1/2/3, plafonds respectés au mixeur
(pic ≤ 0,10 / 0,18 / 0,26 FS et > 0,01), lits audiblement distincts (écart > 0,5 dB entre modes ;
mesures : Director ≈ −34,5 dBFS RMS, Cinematic ≈ −24,4, Dreamscape ≈ −17,3 en différence de
sortie, musique à 0,95 FS), événements émis uniquement par Cinematic et Dreamscape, rendu réel
d'un événement vérifié dans le moteur pour ces deux modes.

## D. Artistic Atmosphere — bruitages et ambiances

- Le lit est désormais mixé à son niveau, borné par le plafond du style, et la musique est duckée
  pour rester sous 0,97 FS : audible même sur musique forte, sans saturation.
- Les bruitages (événements) sont synthétisés et mixés : identiques L/R (biais < 0,5 dB), pic
  0,16 FS, durée 2,6 s, retour au silence vérifié après 3 s.
- Après désactivation : fondu de ~0,8 s puis arrêt automatique du mixeur (plus de CPU inutile).
- Preuves : `V018AtmosphereAudibleTest` (4 tests) et `V018SmartImmersiveStylesTest` (2 tests) ;
  `AtmosphereArchitectureTest` mis à jour au nouveau contrat de marge.

## E. Résultats

| Élément | Statut | Détail |
|---|---|---|
| Compilation debug | Réussi | `assembleDebug` OK |
| Compilation release | Réussi | `assembleRelease` OK — `app-release.apk`, versionCode 25, `0.18.0-alpha01`, SHA-256 `727ae6168082474e85e95cc1ac994dd6f35afa74467d0b567ff0fb449ae0b04a` |
| Tests unitaires / intégration JVM | Réussi | **500 tests, 0 échec** (`testDebugUnitTest`) |
| Tests audio (mesures L/R, transitions) | Réussi (JVM) | `V018StereoBalanceTest` : 7 tests |
| Stabilité SMART | Réussi (JVM) | tests v0.10–v0.16 inchangés et verts, aucun changement du moteur SMART |
| Équilibre stéréo | Réussi (mesuré JVM) | 3D/Horizon/états statiques ≤ 0,03 dB ; Ambisonics −2,2…+2,2 dB ; orbites symétriques |
| Trois modes SMART Immersive | Réussi (JVM) | `V018SmartImmersiveStylesTest` 2/2 |
| Bruitages et ambiances | Réussi (JVM) | `V018AtmosphereAudibleTest` 4/4 |
| Validation Pixel 6a / Android 16 | **Non testé** | appareil indisponible ; écoute réelle à faire |

### Mesures après correction (bruit blanc centre, 1 s, sauf mention)

| Cas | Biais moyen | Fenêtres |
|---|---|---|
| Bypass | 0,00 dB (bit-à-bit) | — |
| 3D Spatial | −0,00 dB | −0,00…+0,00 |
| Horizon | +0,01 dB | −0,01…+0,03 |
| Tous préréglages statiques testés | ≤ 0,03 dB | ≤ ±0,08 dB |
| Ambisonics (22 s) | +0,04 dB | −2,20…+2,20 |
| 4D / 8D / 16D (20/18/30 s) | +0,37 / +0,32 / −0,08 dB | ±12…±13 dB (orbite) |
| Transition 8D → 3D | −0,00 dB | −0,00 |

## F. GitHub

- Branche : `v0.18.0-alpha01` (créée depuis `b6ed48d`), poussée sur `origin`.
- Commit : voir `git log -1` / l'API GitHub (`fan2grandblue-sudo/SonicSphere`, branche `v0.18.0-alpha01`).
- Aucune release officielle, aucun tag, aucune modification de `main` ni des branches historiques,
  aucun force-push. README non modifié (pas de release publiée).

## G. Problèmes restants et validations nécessaires

1. **Écoute réelle sur Pixel 6a / Android 16** non effectuée (appareil absent) :
   - comparer Bypass A/B (signal original) et chaque préréglage, même morceau, même casque ;
   - vérifier 3D, Horizon, 360, Ambisonics, 4D/8D/16D, SMART Balanced et SMART Immersive ;
   - activer Artistic Atmosphere, tester les 3 modes et attendre une transition (bruitage) ;
   - vérifier l'absence de craquements/coupures et la stabilité SMART.
2. **IA locale** : l'atmosphère exige une prédiction fraîche CLAP2-M/emotion42 (confiance ≥ 0,25).
   Si l'IA est désactivée, ou avant la première inférence (fenêtre de 10 s), le directeur
   s'abstient volontairement (aucun son). Latence/CPU de l'inférence sur appareil non mesurés.
3. **Orbites 4D/8D/16D** : excursion ±12…13 dB voulue par le mouvement ; à valider à l'écoute
   (confort) — ce n'est pas un biais (moyenne ≈ 0 sur un cycle).
4. **Ambisonics** : rotation résiduelle ±2,2 dB (période 20 s) ; valider le caractère agréable.
5. `SPATIAL_3D` inclut maintenant un étage `IMMERSIVE` + `REVERB` 10 % pour rester audible sans
   biais ; à valider à l'écoute.
6. Aucune mesure CPU/latence sur appareil ; aucun test instrumenté Android.
