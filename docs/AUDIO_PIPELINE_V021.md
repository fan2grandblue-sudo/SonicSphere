# Pipeline audio — Sonic Sphere v0.21.0-alpha01

**Périmètre :** bus d'ambiance « SMART Immersive 2.0 » (intelligence musicale légère, mise en scène, repos artistique, bibliothèque sonore contextuelle, propagation sphérique) et son intégration au moteur de lecture. 100 % Kotlin procédural original, **aucune nouvelle dépendance audio**, aucun échantillon dans l'application.

## 1. Vue d'ensemble du chemin du signal

```
source stéréo (lecture locale / capture / démo)
   │
   ├─► caractère source (applySourceCharacter) — fondu 120 ms / 100 ms
   │      DIRECTOR  : aucun traitement (bit-exact)
   │      CINEMATIC : mid inchangé, side × (1 + 0,05)  → largeur +5 % max
   │      DREAMSCAPE: mid inchangé, side × (1 + 0,04·sin(2π·0,045·t))  → respiration ±4 %, sans biais L/R
   │
   ├─► musique ──► ducking borné (0,8 / 1,2 / 1,5 dB ; attaque 12 ms, retour 220 ms)
   │                    │
   ├─► AtmosphereMixer ─┴─► bus d'ambiance (plafond de crête 0,10 / 0,22 / 0,27 FS)
   │      ├─ 12 textures non tonales (filtres v0.21, normalisation RMS 0,82)
   │      ├─ 10 événements one-shot centrés (1,8–3,8 s), jamais en DIRECTOR
   │      ├─ 4 blooms de propagation sphérique (7–10 s), 1 par scène au plus
   │      ├─ mouvement DREAMSCAPE du lit : allpass du canal side (g = 0,65·sin θ), strictement sans biais
   │      └─ réverbération : 2 banques FDN symétriques 4 lignes (wet 0,16 / 0,26 ; 0 en DIRECTOR)
   │
   ├─► gain « musique prioritaire » (RMS lit ≤ 0,35 / 0,45 / 0,50 × RMS musique ; lissage 250 ms)
   │      + headroom pré-limiteur 0,955 : seul le lit est réduit si besoin
   │
   └─► somme musique + lit + événement + bloom ──► LIMITEUR de protection 0,97 ──► sortie
```

**Deux chemins de rendu vérifiés :** le mixage du bus se fait dans `EngineCore.mixAtmosphereBeforeLimiter()` pour le chemin DSP principal (lecture locale Media3 → `PcmDspStage` → `EngineCore`) **et** pour le chemin direct/capture (générateur, WAV, capture externe → `EngineCore`) ; dans les deux cas le lit est sommé **avant** le limiteur, jamais après. Le mode A/B « source » (bypass) n'appelle pas le bus et rend la source telle quelle.

**Point clé v0.21 :** DIRECTOR est strictement inchangé (golden v0.20 : 126 ticks identiques, `V021DirectorRegressionTest`). CINEMATIC et DREAMSCAPE passent par le directeur de scènes (`decideScene`).

## 2. Intelligence musicale légère (heuristiques explicites)

- **Contexte musical** (`MusicalContext`) estimé localement à partir des mesures DSP et de la mémoire temporelle (1 s / 8 s / 30 s) : `CALM`, `MELANCHOLIC`, `EPIC`, `INTENSE`, `BUILD`, `BREAK`, `TRANSITION`, `NEUTRAL`. Chaque estimation porte une confiance et une raison lisible ; aucun modèle d'émotion n'est revendiqué.
- **Règles d'incertitude :** confiance < 0,40 → aucune propagation sphérique ; contexte `NEUTRAL` au premier contact → **observation silencieuse** de 10 à 14,5 s (NO_OP) puis, si l'incertitude persiste, scène discrète à **1 couche** (facteur 0,42 CINEMATIC / 0,50 DREAMSCAPE). Une texture dont la famille ou le contexte est évité est pénalisée (−0,36) et les textures incompatibles entre elles ne sont jamais associées.
- **Nouveautés v0.21 :** `atmosphereCharacter`, `atmosphereCharacterConfidence`, `atmosphereCharacterReason` dans le plan et les diagnostics.

## 3. Mise en scène et repos artistique

| Style | Durée de scène | Couches max | Facteur d'intensité | Repos artistique | Événements | Blooms |
|---|---|---|---|---|---|---|
| **DIRECTOR** | continu (inchangé) | 1 | — | aucun | aucun | aucun |
| **CINEMATIC** | 14–28 s (base 14–22 s + 0–6 s) | 2 | 0,42–0,92 | 20–36 s | oui (contexte + cooldown) | oui |
| **DREAMSCAPE** | 16–28 s (base 16–22 s + 0–6 s) | 3 | 0,50–0,98 | 18–34 s | oui | oui |

- **Palettes par contexte** (`scenePlan`) : 8 contextes × 2 styles, chacune strictement incluse dans l'identité du style (ex. « Ouverture cinématographique » EPIC → `cinema_strings`, `deep_brass`, `distant_choir`, `nocturnal_pad`, `sub_drone` ; « Éloignement intime » MELANCHOLIC DREAMSCAPE → `organic_breath`, `ethereal_choir`, `nocturnal_pad`, `air_sheen`, `night_haze`). 5 candidats classés par affinité contextuelle, mémoire d'usage récente décroissante (`recentSceneUse × 0,60` par scène), cooldown par texture (36–52 s), anti-répétition et jitter déterministe.
- **Déroulement :** scène → **repos artistique** de 18–36 s (aucune cible, aucun événement, aucun bloom ; le mode reste maître de sa durée) → nouvelle scène. Pendant le repos, `releaseTau = min(style.releaseTauSec, 1,8 s)` : les couches s'éteignent en ~8–10 s puis le bus est **silencieux** (auto-désactivation du mixer quand la queue est < 1e-4).
- **Interruption par la musique :** un DROP ou un BUILD de confiance ≥ 0,45 met fin à un repos (jamais à l'observation initiale) : la musique reste prioritaire.
- **Voice Anchor :** si une voix est estimée, les textures `masksVoice` sont multipliées par 0,05 et les couches vocales sont évitées.
- **NO_OP :** un plan sans cible (`noOp = true`) laisse le bus muet ; l'UI affiche « Aucun enrichissement nécessaire » sans revendiquer d'ajout.

## 4. Propagation sphérique (couche séparée, jamais un panoramique permanent)

- **4 blooms** (`SpatialBloomKind`) : `CALM_BLOOM` « Onde calme » 7,0 s / crête 0,095 / brillance 0,35 ; `DEEP_BLOOM` « Propagation profonde » 9,5 s / 0,105 / 0,55 ; `EPIC_BLOOM` « Ouverture sphérique » 10,0 s / 0,115 / 0,90 ; `SHIFT_BLOOM` « Dérive spatiale » 8,0 s / 0,085 / 0,65. Ce sont des événements sonores non tonaux distincts des 10 événements atmosphériques (IDs et palettes `DIRECTOR_IDS`/`CINEMATIC_IDS`/`DREAMSCAPE_IDS` inchangés).
- **Enveloppe perçue :** naissance centrée (attaque 6 % de la durée) → déploiement (expansion 4–42 %) → éloignement (passe-bas progressif `cutoff = 0,012 + 0,25·brillance·(1−dist)²`) → diffusion (réflexions croisées symétriques 9,3 ms / 17,1 ms) → disparition (fondu 80–100 %, sortie exactement nulle).
- **Centrage :** bruit commun + deux bruits latéraux indépendants filtrés identiquement, réflexions croisées symétriques, gain central 1−0,55·expansion, gain latéral 0,95·expansion·(1−0,45·dist) → balance L/R nulle sur chaque bloom (test JVM : ≤ 0,6 dB, mesuré < 0,1 dB), corrélation stéréo > −0,35 (jamais en opposition de phase).
- **Sélection :** au plus **1 bloom par scène**, contexte justifié (EPIC → `EPIC_BLOOM`, INTENSE/BUILD → `DEEP_BLOOM`, CALM/MELANCHOLIC → `CALM_BLOOM`, BREAK/TRANSITION → `SHIFT_BLOOM`, NEUTRAL → aucun), naissance au début de la scène ou juste après un événement fort (≤ 1,2 s), cooldown par type, ~2 scènes sur 3 (rotation), jamais deux fois de suite le même quand la rotation le permet, jamais en DIRECTOR.
- **File d'attente :** un bloom demandé pendant qu'un autre joue est **mis en file** (jamais coupé, jamais perdu) et démarre au premier bloc suivant la fin du précédent ; `disableImmediate()` vide la file et toutes les mémoires de délai (silence au bloc suivant).
- **Télémétrie :** sélection (`spherePending`, `sphereKind`, `sphereIntensity`) ≠ rendu réel (`atmosphereActiveSphereKind`, `atmosphereSpheresPlayed`, `atmosphereSpheresCompleted`, `atmosphereLastSphereKind`) ; `EngineHub` ne déclenche le bloom que si `appliedToAudio && spherePending && sphereKind ≥ 0`.

## 5. Correction du biais oreille droite (DREAMSCAPE) et stéréo

**Constat mesuré sur les 8 extraits réels (avant correction) :** DREAMSCAPE décalait la balance vers la droite sur **les 8 extraits**, de −0,27 à **−1,75 dB** (orchestre dynamique) ; CINEMATIC restait ≤ 0,36 dB. Causes identifiées :

1. **Rotation L/R de la musique** (v0.20 : `L' = cL − sR`, `R' = sL + cR`, θ = ±0,18 rad à 0,045 Hz). Pour un morceau corrélé (ρ ≈ 0,5–0,8), l'énergie passe de L à R d'environ `2·θ·ρ` (jusqu'à ~−3 dB) pendant la première demi-période (11,1 s) : biais durable à chaque début de scène.
2. **Panoramique d'amplitude du lit** (`l × √(1−pan)`, `r × √(1+pan)`, pan = 0,07·sin θ) : +0,6 dB sur l'oreille droite pendant la première demi-période (mesuré −0,38 dB en moyenne sur 12 s, lit seul).

**Corrections v0.21 :**

- **Musique DREAMSCAPE :** plus aucune rotation L/R. Seul le canal **side** respire : `side' = side × (1 + 0,04·sin(2π·0,045·t))`, mid inchangé → `E_L' − E_R' = (1+w)(E_L − E_R)`. La balance suit la source dans les deux sens, une source centrée reste exactement centrée, la moyenne sur un cycle est nulle. Énergie totale : variation ≤ 0,1 % sur un cycle complet (test V020 : ratio 1,0005 ± 0,001).
- **Lit DREAMSCAPE :** plus de panoramique d'amplitude. Le canal side passe par un **allpass du premier ordre modulé lentement** (`y[n] = −g·x[n] + x[n−1] + g·y[n−1]`, `g = 0,65·sin θ`) : |S'| = |S| (énergie exacte) et, les bruits mid/side du lit étant indépendants par construction, `E[M·S'] = 0` → balance centrée à chaque instant. Le mouvement spatial est conservé (tournoiement lent du side, période 22,2 s).
- **Résultat mesuré après correction (8 extraits réels, 12 s) :** écart de balance DREAMSCAPE **≤ 0,51 dB** (moyenne 0,23 dB), CINEMATIC ≤ 0,36 dB, DIRECTOR ≤ 0,17 dB ; bloom et événements centrés ; monophonique reste centré à 0,000 dB sur le caractère source (tests `V021DreamscapeBiasTest`).
- **Réverbération :** deux banques FDN identiques (retards 29,7 / 37,1 / 41,1 / 43,7 ms, amortissement 0,42, retour 0,70), wet 0,16 CINEMATIC / 0,26 DREAMSCAPE / 0 DIRECTOR, alimentées par `mid ± 0,25·side`. La réverbération dérive du morceau lui-même : sa balance reflète celle de la source, sans basculement propre.
- Seuils de non-régression v0.18/v0.19/v0.20 conservés : événements strictement centrés (L = R à 1e-4), 12 textures / 10 événements, corrélation L/R ≥ 0,25, CINEMATIC side ≤ +5 %, rotation d'énergie conservée sur cycle complet (V020), DIRECTOR golden.

## 6. Textures et événements : qualité audio

- **Filtres v0.21 (`configureStaticFilters`) :** bandes basses/médiums douces ; le bruit permanent 3–7 kHz de v0.20 (perçu comme souffle/vagues) est supprimé. Les cristaux (`crystal_chimes`) sont des **grains rares** à fenêtre de Hann en 2,3–6 kHz (espacement irrégulier 0,15–0,47 s), jamais un bruit continu. Les modulations lentes sont des **marches aléatoires interpolées** par bloc (périodes 6–12 s), plus aucun LFO périodique de vague (seul `tension_riser` garde un cycle de 32 s réservé aux montées).
- **Normalisation :** chaque texture est ramenée à `TARGET_TEX_RMS = 0,82` par gain automatique lissé (attaque 0,06 / retrait 0,45 par bloc), avant le plafond du style.
- **Événements :** 10 types non tonaux (voir `SOUND_LIBRARY_V021.md`), durée 1,8–3,8 s, attaque/relâche douces, centrés, cooldown 8–10 s, jamais en repos/observation ni en DIRECTOR.
- **Anti-clic :** toutes les enveloppes partent et finissent à zéro ; les fins de bloom sont exactement nulles ; les transitions de style restent continues (test de saut maximal < 0,8 × crête sur 10 s, le bruit filtré ayant par nature une pente élevée) ; `disableImmediate()` produit un silence numérique au bloc suivant.

## 7. Priorité musique, ducking et limiteur (inchangés v0.20)

1. Ducking borné 0,8 / 1,2 / 1,5 dB (attaque 12 ms, retour 220 ms), seulement si le lit est réellement demandé.
2. Plafond RMS relatif : lit ≤ 0,35 / 0,45 / 0,50 × RMS musique (lissage 250 ms).
3. Headroom pré-limiteur 0,955 : seul le lit est réduit ; la musique n'est jamais coupée.
4. Limiteur 0,97 en protection finale (comptage des blocs actifs).
5. Repli des appelants historiques (sans style) : plafond RMS dérivé du plafond de lit, ducking générique 1,2 dB, pas de réverbération (tests v0.18 conservés).

## 8. Diagnostics hors temps réel

`AtmosphereDiagnostics` (instantané immuable, thread de contrôle) expose en plus en v0.21 : `character`, `characterConfidence`, `characterReason`, `scene`, `sceneRemainingSec`, `rest`, `restRemainingSec`, `sphereSelected`, `sphereRendered`, `spheresPlayed`, `spheresCompleted`. `PlasmaScreen` publie les clés JSON `smartAtmoCharacter*`, `smartAtmoScene*`, `smartAtmoRest*`, `smartAtmoSphere*`, `smartAtmoSpheres*` ; `EngineHub` suit `diagLastSpherePlayed`, `diagLastRenderedSphere`, `diagLastRenderedSphereAtMs`. L'onglet SMART affiche ces valeurs hors temps réel et précise que l'état « rendu » vient du moteur audio, pas de la sélection.

## 9. Budgets et performances (mesurés en JVM uniquement)

Banc A/B `V021AbComparisonTest` (JVM locale, 24 kHz, blocs de 256 échantillons, 8 extraits × 3 styles, 46 ticks de 256 ms par extrait) :

| Style | Analyse µs/bloc | Rendu µs/bloc | Facteur temps réel (moyen) | Blocs limiteur actifs (max GR) |
|---|---|---|---|---|
| DIRECTOR | 37,0 | 93,0 | ≈ 102× | 0,26 dB max |
| CINEMATIC | 35,1 | 137,2 | ≈ 70× | 0,35 dB max |
| DREAMSCAPE | 31,8 | 155,7 | ≈ 72× | 0,31 dB max* |

\* le run final mesure 0,31 dB de réduction maximale du limiteur sur DREAMSCAPE et 1,14 dB sur l'extrait électronique dense avant le dernier réglage ; voir `docs/AB_COMPARISONS_V021.md` pour les valeurs exactes du CSV.

**Honnêteté :** ces chiffres sont des mesures **hors temps réel sur JVM**, pas sur Pixel 6a. Aucune mesure CPU/RAM/batterie/chauffe sur appareil physique n'a été faite. Aucune allocation dans la boucle audio : tampons préalloués (12 textures × filtres, 2×4 lignes FDN, 2 tampons de bloom 4 096 échantillons, 3 générateurs de bruit par texture + 3 pour le bloom, 1 événement actif, 1 bloom actif + 1 en file).
