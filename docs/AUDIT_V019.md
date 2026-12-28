# Sonic Sphere v0.19.0-alpha01 — Audit et architecture SMART Immersive 2.0

**Date :** 28 décembre 2026 · **Branche :** `v0.19.0-alpha01` · **Commit de code :** `5726e158e7c0fb1039bf2eb8b909de2dacee88c1`
**Version :** versionCode 26, versionName `0.19.0-alpha01` · **Référence préservée :** v0.18.0-alpha01 (correction du biais oreille droite).
**Validation Pixel 6a / Android 16 : NON RÉALISÉE** (appareil absent). Toutes les mesures sont JVM, sur signaux synthétiques.

## 1. Audit de l'existant (v0.18) et diagnostic

| Composant | Rôle réel | État v0.18 | Connecté au moteur ? | Accessible UI ? | Testé ? | Problème résolu en v0.19 |
|---|---|---|---|---|---|---|
| `SMART Immersive` (personnalité) | Directeur artistique continu (couches `ArtisticDirector`) | Actif, séparé du bus d'ambiance | Oui (`AutomationStack.artisticPlan`) | Oui (carte Décision, Direction artistique) | Oui (JVM) | Conservé tel quel ; les styles d'ambiance ne sont plus confondus avec la personnalité. |
| `SMART Balanced` | Profils discrets et fidèles | Inchangé | Oui | Oui | Oui | Inchangé. |
| `Artistic Atmosphere` / `AtmosphereMixer` | Bus stéréo indépendant, 4 textures procédurales, plafonds 10/18/26 %, 3 bruitages communs | Audible depuis v0.18, opt-in | Oui | Carte enfouie en bas de l'écran SMART, boutons minuscules « Director/Cinematic/Dreamscape » | Oui (JVM) | 12 textures + 10 événements, identité et rendu propres à chaque style. |
| `AtmosphereConductor` | Lissage montée/retrait, abstention | Actif | Oui | Non | Oui | Conservé pour compatibilité ; remplacé dans SmartEngine par `SmartImmersiveSystem`. |
| `AtmosphereDirector` (v0.15) | Choix des textures à partir d'un `AtmosphereCue` | Actif | Via conductor | Non | Oui | Conservé (tests historiques) ; nouveau `SoundDirectionEngine` pour la v0.19. |
| `EngineHub` | Contrôle 20 Hz, pousse le plan au moteur | Actif | Oui | — | Oui | Transmet le style, l'événement et son intensité ; pilotage direct des styles ; reset au changement de piste. |
| `EngineCore` | Rendu audio, ducking, limiteur, bus d'ambiance | Actif | Oui | — | Oui | Reçoit le style et l'événement typé ; tête/limiteur inchangés ; sortie `≤ 0,985 FS`. |
| `CLAP2-M` (ONNX int8, 68,6 Mo) | Embedding audio 640-d toutes les 6 s | Actif, hors thread audio | Oui (`SmartEngine` → `ArtisticDirector`) | Oui (carte IA locale) | Oui (JVM + émulateur v0.16) | Toujours utilisé s'il est frais (confiance ≥ 0,25) ; sinon **repli local** au lieu d'un silence. |
| `emotion42` | 40 émotions + arousal + valence | Actif, Kotlin pur | Oui | Oui | Oui | Idem ; source affichée honnêtement (« IA locale » vs « Mode local de secours »). |
| `YAMNet` | Tags acoustiques AudioSet | Actif | Oui (hôte IA) | Oui | Oui | Inchangé. |
| Détection d'événements | `StructureTracker`, `MusicStructureAnalyzer`, `MemorySnapshot` | Mesures génériques, pas d'événements atmosphériques dédiés | Partiel | Non | Oui | Nouveau `LocalMusicAnalyzer` : INTRO, VERSE, CHORUS, BUILD, BREAK, DROP, BRIDGE, OUTRO, TRANSITION, SILENCE, RESUME, PHRASE_END, TRACK_START. |
| Textures / bruitages | 4 textures, 3 événements uniques | Mêmes sons pour les 3 styles | Oui | Non | Oui | 12 textures et 10 événements avec palettes distinctes par style. |
| Spatialisation | `Spatial.kt`, orbites, Ambisonics | Corrigée v0.18 | Oui | Oui | Oui | Inchangée ; le bus d'ambiance reste centré (mouvement onirique symétrique à moyenne nulle). |
| Préférences | `ProfileCodec` (`smart_config`) | Style + activation persistés | Oui | Oui | Oui | Conservé ; les 3 styles sont persistés et testés aller-retour. |

### 1.1 Pourquoi les trois styles n'étaient pas clairement accessibles

1. Les boutons existaient seulement dans une carte située **après** toutes les cartes décision/IA, en bas d'un écran très long ; rien ne les signalait en haut de SMART Immersive.
2. Les libellés étaient « Director / Cinematic / Dreamscape » (casse mixte) et le clic ne faisait que changer le style **sans activer** l'ambiance ni démarrer SMART : le son ne changeait donc pas tant que l'utilisateur n'avait pas trouvé et activé le bon interrupteur plus haut.
3. Le mode affiché ne distinguait pas « sélectionné » de « réellement appliqué par le moteur ».

### 1.2 Pourquoi le rendu cinématographique n'était pas perceptible

1. **Même bibliothèque et mêmes scores pour les 3 styles** : seul le nombre de textures (1/2/3), le plafond (10/18/26 %) et l'autorisation d'événements changeaient. Cinematic n'avait ni cordes, ni cuivres, ni tension, ni montée, ni impact propres.
2. **Événements trop rares et mal reliés à la musique** : `eventPending` dépendait uniquement de `emotion.transition` (changement entre deux fenêtres CLAP2 de 10 s, soit ≥ 6 s), pas des refrains, montées, drops ou ruptures ; tous les styles jouaient le même carillon/nappe/étincelle.
3. **Dépendance au modèle avancé** : sans prédiction CLAP2-M + emotion42 fraîche (confiance ≥ 0,25), le directeur s'abstenait totalement (aucun son). Or l'inférence arrive après 10 s de fenêtre et peut être désactivée ou échouer.
4. **Pas de vrai changement d'espace** : aucun espace stéréo propre à Cinematic/Dreamscape, aucun mouvement Dreamscape, aucun contraste de brillance entre styles.
5. **Changement de style non progressif côté plafond** : `bedCap` était appliqué au bloc suivant.

### 1.3 Ce qui est préservé de v0.18

- Correction du biais oreille droite : `Modes.kt` (`SPATIAL_3D` focus 0, `HORIZON` focus 0), `Spatial.kt` Ambisonics `DECODE_WIDTH = 0.30`, étage `IMMERSIVE` centré — **aucune modification**.
- Gains, ducking et garde-fou du bus (`musique × duck + lit ≤ 0,97 FS`, sortie bornée à 0,985) — logique conservée.
- `ArtisticDirector`, `SmartDirector`, MIX, presets, Moteur DSP principal : inchangés.
- Aucun nouveau modèle, aucune dépendance, aucun asset audio tiers.

## 2. Architecture cible (3 couches séparées et testables)

```
                 ┌──────────────────────────── ANALYSE (niveau 1 + 2) ───────────────────────────┐
Signal PCM ──► SignalAnalyzer (énergie, spectre, transitoires, tempo, densité, largeur…)
                 ├─ LocalMusicAnalyzer : caractéristiques + structure + événements musicaux
                 ├─ MemorySnapshot / StructureTracker
                 └─ [optionnel] CLAP2-M int8 + emotion42 (valence, arousal, 40 émotions, confiance)
                                        │
                                        ▼  ImmersiveAnalysis (source = modèle OU repli local, confiance)
                 ┌──────────────────────── DÉCISION (niveau 3) ─────────────────────────────────┐
                 │ SoundDirectionEngine : score par style, palettes, hystérésis, Voice Anchor,   │
                 │ NO_OP / DO_NOT_ENRICH, cooldown 8–10 s, anti-répétition, événements musique   │
                 │ → DirectionOutcome { TextureDecision[], EventDecision?, justification }        │
                 │ SmartImmersiveSystem : lissage (τ montée/retrait par style), arrêt immédiat    │
                 │ → AtmospherePlanSummary (statut, source, cibles, historique de décision)       │
                 └───────────────────────────────────────────────────────────────────────────────┘
                                        │  EngineHub (20 Hz) : niveaux + style + événement typé
                                        ▼
                 ┌──────────────────────── RENDU DSP (temps réel) ────────────────────────────────┐
                 │ AtmosphereMixer (aucune allocation, aucun verrou) : 12 textures procédurales,  │
                 │ 10 événements, espace court/long, mouvement onirique symétrique, plafond lissé,│
                 │ limiteur doux → EngineCore : ducking + mixage + garde-fou 0,985 FS              │
                 └───────────────────────────────────────────────────────────────────────────────┘
```

### Fichiers créés / modifiés

| Fichier | Modification |
|---|---|
| `core/atmosphere/AtmosphereModels.kt` | Styles enrichis (plafonds 10/22/27 %, τ, cooldown, descriptions), 12 textures catégorisées et métadonnées, 10 événements, palettes par style. |
| `core/atmosphere/SmartImmersiveSystem.kt` (nouveau) | `MusicalEvent`, `LocalMusicAnalyzer` (niveau 1 + fusion modèle), `SoundDirectionEngine` (niveau 3), `TextureDecision`, `EventDecision`, `DirectionOutcome`, `SmartImmersiveSystem` (lissage + arrêt immédiat). |
| `core/atmosphere/AtmosphereConductor.kt` | `AtmospherePlanSummary` étendu (statut, source, repli, section, BPM, décisions complètes) sans casser l'ancien contrat. |
| `core/atmosphere/AtmosphereEngine.kt` | `AtmosphereMixer` v0.19 : 12 synthèses, 10 événements, espace Cinematic/Dreamscape, mouvement 0,045 Hz à énergie symétrique, plafond lissé, limiteur doux. `AtmosphereDirector` v0.15 conservé. |
| `core/smart/SmartEngine.kt` | Remplace le conductor par `SmartImmersiveSystem` ; repli local autorisé quand SMART Immersive est activé ; `resetAtmosphereDirection()`. |
| `core/engine/EngineCore.kt` | `setAtmosphere(..., style)`, `triggerAtmosphereEvent(kind, gain)`, transmission du style au mixeur. |
| `service/EngineHub.kt` | `selectAtmosphereStyle(style)` (active, démarre SMART si besoin, persiste), transmission style/événement, reset au changement de piste. |
| `ui/SmartScreen.kt` | Carte « SMART Immersive 2.0 — Direction sonore » en haut : 3 boutons DIRECTOR/CINEMATIC/DREAMSCAPE, état actif, descriptions, statuts honnêtes, détail de décision. Ancienne carte de styles supprimée. |
| `app/build.gradle.kts` | versionCode 26, versionName `0.19.0-alpha01`. |
| Tests | `V019SmartImmersiveTest` (15 tests), `V019AbComparisonTest` (1 banc de mesures), `AtmosphereArchitectureTest` adapté à la bibliothèque 12/10. |

## 3. Les trois identités sonores

| | DIRECTOR | CINEMATIC | DREAMSCAPE |
|---|---|---|---|
| Intention | Subtil, élégant, respect du morceau | Narration, tension, impact, profondeur | Onirique, flottant, mystérieux |
| Plafond lit | 10 % FS | 22 % FS | 27 % FS |
| Textures max | 1 | 2 | 3 |
| Palette | `air_sheen`, `sub_drone`, `sub_pulse`, `nocturnal_pad` | `cinema_strings`, `deep_brass`, `tension_riser`, `distant_choir`, `sub_drone`, `nocturnal_pad`, `air_sheen` | `crystal_chimes`, `ethereal_choir`, `organic_breath`, `night_haze`, `distant_choir`, `air_sheen`, `nocturnal_pad` |
| Espace | Aucun (centré, sec) | Espace court 0,21 s (feedback 0,26, mix 0,16) | Espace long 0,43 s (feedback 0,40, mix 0,28) |
| Mouvement | Aucun | Aucun | Dérive stéréo douce ±0,14 à 0,045 Hz, énergie L/R égale sur un cycle |
| Événements | Jamais | `SOFT_IMPACT` (drop), `CINEMATIC_RISER` (montée), `CINEMATIC_SWELL` (refrain/rupture/pont), `CINEMATIC_MARK` (fin de phrase) | `DREAM_SWEEP` (drop/montée/pont), `CRYSTAL_SHOWER` (refrain/fin de phrase), `ORGANIC_BLOOM` (rupture/début) |
| NO_OP | Oui si richesse ≥ 78 % et énergie ≥ 55 % | Non (mais mix dense atténué ×0,72) | Non (mais mix dense atténué ×0,72) |
| Cooldown événements | — | 8 s | 10 s |

Règles de décision : confiance < 0,25 → abstention ; silence/saturation → arrêt immédiat ; Voice Anchor → les textures de la bande voix sont **rétrogradées avant sélection** (×0,05) ; hystérésis 9 s sur l'ensemble actif (sauf DROP/BREAK) ; jamais deux fois le même événement consécutif ; un seul événement à la fois. Aucun événement n'est déclenché par une horloge : il faut un événement musical détecté (`MusicalEvent`).

## 4. Analyse musicale : ce qui est réellement disponible

| Domaine | Niveau 1 local (toujours actif, hors ligne) | Niveau 2 (CLAP2-M + emotion42) | Limite honnête |
|---|---|---|---|
| Structure | Intro, couplet, refrain, pont, break, montée, climax/drop, outro, transition, silence, reprise, fin de phrase, début de piste | — | Heuristique par sections/énergie/novelité ; pas de segmentation supervisée. |
| Rythme | BPM + confiance, transitoires, flux, densité d'onsets, stabilité rythmique | — | BPM heuristique, pas de battue par mesure. |
| Harmonie | Indice de tension (tendance d'énergie, flux, nouveauté) | — | **Aucune détection d'accords ni de tonalité** : aucun modèle léger fiable n'est embarqué, donc aucune prétention. |
| Instruments / timbre | Ratios bas/médium/aigu, air, brillance, percussion, élément dominant | 40 émotions (pas d'instruments) | Pas de reconnaissance d'instruments ni de voix réelle (Voice Anchor = heuristique). |
| Dynamique | Énergie, densité, richesse, dynamique, crête, silences, saturation | Arousal (énergie suit l'arousal) | Énergie locale ≠ énergie prédite. |
| Spatialisation | Largeur/corrélation stéréo, ratio side/mid, brillance | — | Pas de mesure de réverbération source. |
| Émotion | **Estimations locales de secours** (valence/arousal heuristiques, explicitement non émotionnelles) | Valence, arousal, humeur dominante, 40 émotions, confiance | Confiance non calibrée ; le fallback n'est pas une reconnaissance d'émotion. |

**Absence de prédiction IA** : si aucun résultat modèle frais n'existe (modèle désactivé, fenêtre de 10 s en cours, erreur, confiance < 0,25), `LocalMusicAnalyzer` fournit une analyse DSP locale avec une confiance bornée 0,24–0,66 ; le système l'utilise dès que SMART Immersive est activé, affiche « Mode local de secours utilisé » et continue de fonctionner hors ligne. Sans activation, le plan reste une prévisualisation modèle uniquement (contrat v0.16 conservé).

## 5. Interface et persistance

- Carte **« SMART Immersive 2.0 — Direction sonore »** placée juste après le bouton Démarrer/Arrêter SMART.
- Trois boutons pleine largeur : **DIRECTOR**, **CINEMATIC**, **DREAMSCAPE** ; le style sélectionné est rempli en violet, les autres en gris ; badges « Sélection : … » et « ACTIF dans le moteur » / « Actif — aucun ajout » / « Non appliqué ».
- Un clic sur un style : active SMART Immersive, sélectionne le style, démarre SMART s'il était arrêté, mémorise le choix (`smart_config`) et l'applique progressivement.
- Retours d'état : « Analyse en cours… », « Direction sonore appliquée — … », « Mode local de secours utilisé — … », « Aucun enrichissement nécessaire — … ». Jamais « appliqué » si `appliedToAudio` est faux.
- Détail : style moteur + plafond, section estimée + confiance, source d'analyse + confiance, tempo estimé, textures actives et niveau FS, événement synchronisé, justification.
- Descriptions courtes sous les boutons et rappel du comportement de chaque style. L'ancienne carte « Artistic Atmosphere (3 modes) » en bas de page est supprimée pour éviter tout doublon.

## 6. Limites restantes et validations non faites

1. **Aucune écoute réelle** : toutes les validations sont JVM/synthétiques. La beauté, la pertinence musicale, le confort et la distinction perçue des trois styles restent à valider sur Pixel 6a / Android 16 (protocole `docs/TEST_PROTOCOL_V019.md`).
2. **Aucune mesure CPU, RAM, batterie, température ni latence sur appareil** ; aucun test instrumenté Android v0.19. Le mixeur n'alloue pas dans le thread audio ; le coût théorique augmente avec le nombre de couches actives (max 3) et deux lignes de délai de 2 s (~0,77 Mo).
3. **Analyse harmonique/instruments** non implémentée faute de modèle léger au cadre de licence compatible ; ne pas attendre d'accords, de tonalité ou de reconnaissance d'instruments.
4. **Sections et événements heuristiques** : un drop peut être manqué ou confondu avec un refrain ; les cooldowns limitent les accents (8–10 s).
5. **Repli local** : valence/arousal locaux heuristiques, non émotionnels ; la qualité des choix en l'absence de modèle devra être jugée à l'écoute.
6. **APK** : pas de rebuild instrumenté ni de test sur Android 16 ; compatibilité pages 16 Ko non revérifiée (inchangée depuis v0.16/v0.18).
7. **Projets open source** : voir `docs/OPEN_SOURCE_V019.md` ; aucun code, modèle ou son tiers n'a été ajouté.

## 7. Références

- `docs/AUDIT_V018.md`, `docs/AUDIT_V016.md`, `docs/AI_MUSIC_V016.md`, `docs/ARTISTIC_ATMOSPHERE_V015.md`, `docs/ARTISTIC_ATMOSPHERE_V016.md`
- `docs/SOUND_LIBRARY_V019.md`, `docs/OPEN_SOURCE_V019.md`, `docs/AB_COMPARISONS_V019.md`, `docs/TEST_REPORT_V019.md`, `docs/TEST_PROTOCOL_V019.md`
