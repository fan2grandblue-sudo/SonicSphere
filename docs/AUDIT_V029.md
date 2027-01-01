# Audit v0.29 — AUDIO STABILITY, MUSICAL INTELLIGENCE & ARTISTIC DIRECTION

**Date :** 29 décembre 2026 (UTC) · **Point de départ :** `main` `5f2c80f` (v0.28.0-alpha01 publiée) · **Version :** `0.29.0-alpha01` (versionCode 36), branche `v0.29.0-alpha01`.
**Type :** pré-release de test. **Aucune écoute humaine n'a été faite** ; aucun test Pixel 6a / Android 16, aucun émulateur, aucun test instrumenté ; **UI non vue**. Les morceaux commerciaux cités dans la mission (**« Hikaru Nara » (Your Lie in April OP1), « Grand Blue » de Shōnan no Kaze (Grand Blue OP1), « Black Sorrow », « Cyberpunk OST »**) **ne sont pas disponibles** et **n'ont pas été testés** : les mesures portent sur 5 signaux de stress synthétiques et 6 extraits libres (24 kHz suréchantillonnés ×2 à 48 kHz).

## 1. Ce que la mission demandait

1. **Stabilité audio** : trouver les mécanismes exacts des craquements, micro-coupures et alternances voix/basses sur morceaux à basses lourdes (sans accuser les basses à tort) ; corriger sans réduire les basses, sans sacrifier voix ni dynamique, sans oscillation rapide, avec transitions lisses et transitoires préservés.
2. **Reverb Room** : disparition intermittente à corriger ; queue de réverbération naturelle préservée.
3. **Tests ciblés** (coupures, discontinuités de gain, changements brusques, oscillations, conflits de couches, queue coupée, perte de voix, dégradation dynamique) + **WAV avant/après**.
4. **Intelligence musicale** à 3 niveaux : A temps réel (local), B modèles open source hors ligne, C enrichissement Internet optionnel avec règles strictes.
5. **Spatial Score** léger, vérifiable, réutilisable, versionné.
6. **Direction artistique expressive** : gestes (balayages rapides, cercles, mouvements complexes, convergences, divergences, profondeur, orientation) synchronisés à la musique ; DIRECTOR naturel, CINEMATIC ample, DREAMSCAPE libre et organique ; différences audibles, sans rotation mécanique permanente, sans son ajouté.

## 2. Diagnostic de la v0.28 (mécanismes exacts)

L'audit de `MusicSpatialStageV028` / `AudioQualityGuardianV028` / `SmartSpatialDirectorV028` et les mesures du banc v0.29 (colonnes `v028_*` de `docs/measurements/v029/*.csv`) confirment **quatre mécanismes distincts** — les basses n'étaient que le déclencheur :

| # | Mécanisme v0.28 | Effet mesuré (banc v0.29, colonnes `v028_*`) |
|---|---|---|
| A | **Peak trim global `outTrim`** : sur chaque crête du mix (kick + voix), un trim de crête était appliqué à **tout le mix** (basses incluses), avec attaque rapide ; bisection de plafond dur **sautée quand `lowPeak ≥ 0,978`** (masters chauds) → le plafond dur 0,998 pouvait cliper le reste ou le trim s'emballait | `trim_pct` moyen 12–17 % ; sur `heavy_bass`/masters chauds, le trim suit chaque kick → **alternance voix/basses** : `voice_osc_per_min` 122 (hot_bass_voice, 3 styles), `voice_bass_corr` −0,38, `voice_step_max_db` 1,69 dB |
| B | **Gardien = veto → neutre** : un drapeau (largeur, dérive, RMS, basses, coupure) déclenchait 450 ms de **neutre** (dry) et **réverb −60 dB instantanée** ; 3 drapeaux souples → neutre ; `veto_pct` jusqu'à **57,6 %** (`calm_piano`), **53,7–64,9 %** selon le style sur le banc A/B ; `neutral_pct` jusqu'à **40 %** | Scène qui apparaît/disparaît par blocs de 450 ms → **micro-coupures spatiales** perçues comme des craquements ; sur `brickwall_pop` : neutre 13,8 %, veto 12,8 % |
| C | **Vérification de clip absolue** sur la sortie d'étage (≈ échantillons > 1,0) : un master 0 dBFS + couche spatiale déclenchait le gardien même sans faute | `melancholic_nocturne` : neutre 40 %, veto 52,8 % ; `calm_piano` : veto 57,6 % ; `dynamic_orchestra` : 8,8 % |
| D | **Reverb Room coupée** : `ReverbUnit` recevait des paramètres (taille, wet) **pendant la musique** → `reset()` du moteur ; et au neutre le wet tombait à −60 dB en ~150 ms, y compris pendant une pause où la queue devait survivre ; le directeur ne distinguait pas « silence d'entrée » et « réverb demandée » | `rev_dropouts` : 2 dans le panel stabilité (v0.28), 1 + 3 dans le banc A/B ; `rev_min_db` −59,1 / −59,2 / −60,0 dB sur `brickwall_pop`, `dynamic_pop`, `melancholic_nocturne` ; queue après pause : **−50,0 dBFS** à 0,5–0,85 s puis **−240 dBFS** (silence numérique) à 1,1–1,6 s (v0.28) |

Les basses n'étaient **pas** boostées en v0.28 (`max_bass_req` 0,000) : elles étaient **le déclencheur** du trim global (A) et du veto (C), et la voix était la victime (elle vit dans le « reste »). La correction ne devait donc pas « baisser les basses » mais **séparer les mécanismes** : plus de trim global, plus de veto-neutre, reverb indépendante.

## 3. Corrections v0.29 (ce qui a été fait)

### 3.1 Étage `MusicSpatialStageV029` (nouveau, 0 allocation, stéréo en place)

- **Supprimé** : plafond dur interne, bisection, `outTrim` global, `guardScale`. La sortie d'étage est en **flottant propre** (crêtes jusqu'à ~1,8 FS sur masters chauds) et passe dans le **limiteur look-ahead obligatoire d'`EngineCore`** (plafond 0,97 inchangé) — un seul étage dynamique, après la scène.
- **Rider RMS** du « reste » (scène + orbite + largeur + réverb + side, **jamais les basses**) : 0,80–1,30, τ 0,40 s.
- **Auto-level `restMakeup`** 0,3–3,0, τ 0,12 s (niveau du reste au RMS de la scène).
- **Nouveau `restTrim`** : trim de crête **de la couche spatiale uniquement**, appliqué **après** l'auto-level RMS (`scaledPeak = restPeak·restMakeup`, `needTrim = (1,12 / scaledPeak).coerceIn(0,40 ; 1)`), plafond 1,12, attaque τ 10 ms, relâche τ 400 ms ; il multiplie le reste (sec + orbite + largeur + réverb + side), **jamais les basses**. C'est l'anti-clip doux qui remplace le trim global : la voix n'est plus attaquée par le kick, seules les crêtes du reste sont lissées.
- **Jamais de retour au neutre** tant qu'une directive est active (plus de « trous » de 450 ms).
- **Réverbération stable** :
  - `silentInput = inRms < SILENCE_SEND_RMS` ; `revRequested = tgtRev > REVERB_MIN_DB + 0,5` ;
  - si `silentInput && !revRequested && revWetGain ≥ REV_TAIL_FLOOR` → **la réverbération tient son gain** (décroissance naturelle de la queue, aucune coupure) ;
  - sinon montée τ 150 ms / descente τ 1,0 s ;
  - **paramètres de réverbération appliqués uniquement depuis le silence** (plus de reset en pleine musique) ;
  - reset du wet à −120 dB **seulement** quand `!revRequested && tailRms < REV_RESET_RMS` (queue réellement éteinte) ;
  - passthrough bit-exact uniquement si directive nulle/inactive.
- **`SpatialUnit` / `ImmersiveUnit` / side boost conservés** (identité v0.28), alimentés par la scène (stéréo).

### 3.2 Gardien `AudioQualityGuardianV029`

- **Plus de veto → neutre.** Chaque drapeau (largeur dure/souple, dérive, RMS fort/drapeau, corps, basses, coupure) produit un **`trimTarget` borné 0,45–1,0** (multiplicateurs .74/.88, .76/.90, .74/.86, .74/.86, .92, .86) qui **baisse progressivement** la scène (lissage) au lieu de la couper.
- **Seule urgence** : sortie non finie ou `outPeak > 2,5 FS` (limite `OUT_RANGE_LIMIT` = 2,5 ; les crêtes normales d'un master chaud avant limiteur, 1,2–1,8 FS, ne déclenchent plus rien ; seuil initial 1,35 testé → déclenchait 4,3 % du temps sur `brickwall_pop`, porté à 2,5) → neutre 450 ms **lissé**, réverbération tenue.
- Vérification de clip absolue supprimée ; seuils de drapeaux inchangés ; drapeaux exposés (`WIDTH=1, DRIFT=2, DYNAMICS=4, BODY=8, BASS=16, CUT=32, EMERGENCY=64`).

### 3.3 Intelligence `MusicIntelligenceV029` et directeur `SmartSpatialDirectorV029`

- Classifieur heuristique temps réel (énergie, densité, voix, tension, tendance) avec softmax T = 0,18, hystérésis 1,2 s (DROP 0,25 s, BREAK 0,3 s), maintien de transition 0,7 s, silence seulement sous −68 dBFS pendant 600 ms ; scores réglés (INTRO décroît sur 14 s, VERSE ≈ 0,55, BREAK, BUILD sous condition de niveau, CLIMAX seulement au-dessus du RMS long, RELEASE sur tendance négative) ; BUILD_UP exige `buildScore > 0,50 && eTrend > 1,2 && trendRise > 0,25`.
- **Gestes** : HOLD, SWEEP_LR, SWEEP_RL, ARC, CONVERGE, DIVERGE, DEPTH, ORIENTATION, SPIRAL, FIGURE8 ; durées 6–11 s (DIRECTOR, amplitude 0,78), 3,5–7 s (CINEMATIC, 1,0), 4–9 s sous-ensemble calme (DREAMSCAPE) ; gestes prioritaires sur transitions avec cooldown 1,8 s **et** `nowMs − gStartMs ≥ 1200 ms` (jamais de coupe d'un geste frais) ; fondu 350 ms ; plancher de porte ; `obsRamp` 0,55→1 une fois par morceau ; réverb DIRECTOR bornée `min(revDb, −11)` ; `stop()` actif + neutre ; récupération rapide de la réverb après silence.
- **Spatial Score** : format texte `SSSCORE 1` + checksum FNV-1a 64 ; analyseur hors ligne ; exemple écrit par les tests. **Non branché** sur le lecteur média de l'application (voir limites).
- **Connaissance externe** : politique seule (`ExternalKnowledgePolicyV029`), **aucun accès réseau**, non activée.

## 4. Résultats mesurés (avant → après)

| Indicateur (panel stabilité 11 matériaux, 48 kHz) | v0.28 | v0.29 |
|---|---|---|
| Échantillons en écrêtage dur (sortie) | 0 | **0** |
| Ticks neutres, max par matériau | 40,0 % | **0,8 %** |
| Ticks de veto gardien, max | 57,6 % | **0,0 %** |
| Coupures de réverbération (`rev_dropouts`) | 2 | **0** |
| Intelligence exploitable (`usable_pct` min) | — (non instrumenté) | **99,2 %** |
| Queue après pause 0,5–0,85 s / 1,1–1,6 s | −50,0 / −240 dBFS | **−41,6 / −54,9 dBFS** (−79,7 à 2,5–3,0 s) |
| Panneau basses lourdes : pas max du gain voix (moy.) | 1,69 dB | **1,20 dB** |
| Panneau basses lourdes : oscillations voix/min (moy.) | 121,7 | **55,0** |
| Panneau basses lourdes : Δ dynamique (moy.) | −0,87 dB | **−0,67 dB** |
| Panneau basses lourdes : voix p05 (moy.) | +0,20 dB | **+0,18 dB** |
| Panneau basses lourdes : Δ sub (moy.) | −0,77 dB | **−0,89 dB** |
| Tous matériaux : Δ dynamique moyen | −0,63 dB | −0,75 dB |
| Tous matériaux : réduction limiteur max | 0,14 dB | 1,52 dB (max 5,23 sur `electronic_dense`) |
| Performance (JVM desktop, 10 matériaux × 148 s) | 35,5–38,1× temps réel | **34,6–37,3×** |

Détails, par matériau et par mode : [AUDIO_STABILITY_V029.md](AUDIO_STABILITY_V029.md), [AB_COMPARISONS_V029.md](AB_COMPARISONS_V029.md), [docs/measurements/v029/README.md](measurements/v029/README.md).

## 5. Décisions et architecture retenue

- **Nouveaux fichiers V029 uniquement** (`MusicSpatialStageV029.kt`, `AudioQualityGuardianV029.kt`, `MusicIntelligenceV029.kt`, `SmartSpatialDirectorV029.kt`) ; **V025–V028 intacts** ; intégration par `EngineCore.setMusicSpatialV029` / `musicSpatialTelemetryV029()` (priorité d29 → d28 → d27 → d26), `SmartEngine(enableSpatialV029 = true)`, `EngineHub` (directive + télémétrie + drapeaux de diagnostic).
- **Niveau A temps réel** = heuristiques `MusicIntelligenceV029` (retenu, embarqué). **Niveau B open source** = audit seul, **aucun modèle embarqué** (licences, taille, maintenance ; voir [OPEN_SOURCE_MUSIC_AI_V029.md](OPEN_SOURCE_MUSIC_AI_V029.md)). **Niveau C Internet** = politique de règles + tests, **aucune activation réseau** ([MUSIC_INTELLIGENCE_V029.md](MUSIC_INTELLIGENCE_V029.md), [SPATIAL_SCORE_V029.md](SPATIAL_SCORE_V029.md)).
- **Pas de nouvelle version stable**, pré-release seulement.

## 6. Limites et points non vérifiés

1. **Aucune écoute humaine** : les craquements décrits par l'utilisateur ne sont pas « entendus » ici ; les mécanismes A–D sont identifiés par le code et les mesures, pas par une écoute A/B. Les critères d'acceptation perceptifs restent **non validés**.
2. **Morceaux commerciaux non testés** (non disponibles) ; les substituts sont des signaux de synthèse et des extraits libres.
3. **Dynamique** : le Δ dynamique moyen est **légèrement plus négatif** en v0.29 (−0,75 vs −0,63 dB) sur l'ensemble, car le limiteur travaille davantage (jusqu'à 5,2 dB de réduction sur `electronic_dense`) ; sur le panneau basses lourdes il est **meilleur** (−0,67 vs −0,87 dB).
4. **Voix/basses** : la corrélation voix/basses est un peu plus négative sur le panneau chaud (−0,47 vs −0,38) — couplage résiduel dû au limiteur sur crêtes coïncidentes kick+voix ; la voix n'est pas écrasée (p05 +0,12…+0,22 dB) et les pas/oscillations diminuent.
5. **Trim du gardien** : jusqu'à 94 % sur `calm_piano` (morceau calme) → scène réduite mais jamais coupée ; c'est le prix du « plus de neutre ». La scène reste audible.
6. **Intelligence** : heuristique, pas un modèle appris ; sur le morceau synthétique à structure connue, intro/refrain/break sont reconnus, mais les libellés verse/build sont approximatifs et certaines transitions arrivent en retard (~2 s).
7. **Spatial Score** : analyseur hors ligne non branché au flux de l'application ; pas d'export UI.
8. **Niveau B/C non activés** : aucun modèle open source intégré, aucune requête réseau.
9. **Performance** : mesurée sur JVM de bureau (VM partagée), pas sur Pixel 6a ; la v0.29 est ≈ 3–9 % plus lente que la v0.28.
10. **APK** : build Release local signé, non reconstruit par GitHub Actions (secrets de signature absents).
