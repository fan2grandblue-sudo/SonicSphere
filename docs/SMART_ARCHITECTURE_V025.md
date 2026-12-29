# Architecture SMART v0.25 — traitement de la musique elle-même

**Version :** `0.25.0-alpha01` · **Date :** 29 décembre 2026 · **Objet :** comment SMART transforme le signal musical dans les trois modes, sans ajouter de son.

## 1. Vue d'ensemble

```
  ┌─────────────────────────── thread de contrôle (~20 Hz, EngineHub.tick) ───────────────────────────┐
  │  analyse v0.23 (DetectorSnapshot)  +  analyse v0.24 (AnalysisMetrics, MusicalContextV024)          │
  │            │                                  │                                                    │
  │            ▼                                  ▼                                                    │
  │   SmartSpatialSystemV025.update(...)                                                               │
  │     ├─ FocusEngineV025        (élément prioritaire, niveau 1/2, confiance)                        │
  │     ├─ BassIntelligenceV025   (état des basses, verrou « chargées », gain demandé)                │
  │     ├─ AudioQualityGuardianV025.evaluate(télémétrie de l'étage audio)  → veto / drapeaux souples   │
  │     └─ SmartSpatialDirectorV025.update(...) → SpatialDirectiveV025 (immuable, @Volatile)           │
  └──────────────────────────────────────────────────┬─────────────────────────────────────────────────┘
                                                     │  engine.setMusicSpatial(directive)
  ┌──────────────────────── thread audio (EngineCore.render, bloc de 256 éch. max 2048) ─────────────┐
  │  1. étage tonal · 2. étage spatial (couches du preset ; seules tonal/EQ/voix/quick_* sont gardées)│
  │  2b. MusicSpatialStageV025.process(L, R, n, directive)   ← 100 % wet sur la musique, en place     │
  │  3. espace · 4. stéréo · 5. dynamique · 6. gain master · normalisation/volume · 9. limiteur 0,97  │
  └────────────────────────────────────────────────────────────────────────────────────────────────────┘
```

- **Aucun son n'est ajouté** : `EngineHub.legacyAddedSoundBuses = false` ; le bus de sons SMART n'est plus alimenté dans le chemin SMART. La bibliothèque (59 sons / 20 moteurs) et son code restent dans le projet, hors de ce chemin.
- **Un seul étage** : tous les modes passent par `MusicSpatialStageV025` ; seule la **directive** change.
- **Thread audio** : `MusicSpatialStageV025` n'alloue pas (mesuré : voir `docs/measurements/v025/performance_v025.csv`), ne prend aucun verrou, ne fait aucune E/S. Il lit une référence `@Volatile` (`EngineCore.musicSpatialPending`), publiée par `setMusicSpatial`.
- **Thread de contrôle** : l'analyse et le directeur peuvent allouer (instantané de télémétrie 256 éch. × 2 canaux, textes de raison) ; mesuré ~19 Ko/tick à 20 Hz, hors thread audio.

## 2. L'étage audio `MusicSpatialStageV025`

Traitement stéréo → stéréo, échantillon par échantillon, 100 % wet, sans branche parallèle :

1. **Split M/S complémentaire à un pôle** : `b = LP(x)` (180 Hz), `reste = x − LP(x)` ; puis `bas-mid = LP(reste)` (2,5 kHz), `aigu = reste − LP(reste)`. Les trois bandes se somment **exactement** au signal d'entrée (quand les gains valent 1, la reconstruction est l'entrée à l'arrondi flottant près).
2. **Largeur** (side, jamais le mid) : side bas-mid × `1 + 0,35·largeur + 0,25·sphérique`, side aigu × `1 + 0,70·largeur + 0,55·sphérique`, borné 0,30–2,20 ; mid compensé par `1 / (1 + 0,18·(g−1))` pour les bandes amplifiées. La bande < 180 Hz n'est **pas** amplifiée, rétrécie ni déplacée (mid seul pour les basses).
3. **Focus** : panoramique equal-power (×√2) de tout ce qui est **au-dessus de 180 Hz** (niveau 1), ou de la **seule bande > 2,5 kHz** si `focusBand` (niveau 2) ; angle `(focus×0,32 + 1)·π/4` → ±4,55 dB max ; la bande basse reste centrée.
4. **Bass Intelligence** : gain ±1,5 dB max sur la bande < 180 Hz, **mid uniquement** (aucun side de basse créé).
5. **Profondeur / sphérique** : deux réflexions précoces amorties (12,5 ms et 21,3 ms, LP 5,2 kHz, prises sur le mid post-largeur, 24 % × profondeur + 10 % × sphérique, max 0,36), absorption de l'air (LP un pôle de 17 kHz à ~7 kHz selon profondeur/sphérique, sauté si profondeur et sphérique ≈ 0), atténuation de distance −1,5 dB max, réverbération partagée `ReverbUnit` (wet ≤ 0,20 ; pièce 0,56 / 0,66 / 0,74 ; prédélai 18 / 26 / 34 ms selon DIRECTOR / CINEMATIC / DREAMSCAPE).
6. **Garde audio** : lissage des paramètres 150 ms par bloc ; rider RMS lent (τ 0,6 s, gain 0,80–1,25 vers le RMS d'entrée) ; trim de crête (cible 0,985 FS, plafond dur 0,998 FS) ; garde de largeur (side > 38 % de l'énergie → réduction progressive, min 0,25, récupération lente) ; réduction d'effet si la crête brute dépasse 1,25 × la crête d'entrée au-dessus de 0,5 FS ; mesure de la dérive d'équilibre L/R (τ 1,5 s), du ΔRMS **lissé (τ 0,4 s)**, du Δ basses et du Δ reste **mesurés sur les bandes reconstruites** (non applicables — 0 dB — si la bande porte < 2 % de l'énergie d'entrée ou si le bloc est sous −60 dBFS), de la corrélation, de l'énergie latérale → télémétrie.

**Neutre / passthrough** : directive nulle ou inactive → aucune écriture dans les tampons ; directive active mais tous paramètres à ~0 → reconstruction neutre (compteur `neutralBlocks`). `clear()` remet l'état à zéro (bypass, pause).

## 3. Le directeur `SmartSpatialDirectorV025`

Entrées : `DetectorSnapshot` (v0.23 : événements DROP, BREAK, RESUME, PHRASE_END, CUT, TRANSITION, `rising`, `inBreak`, `silence`, `valid`), `AnalysisMetrics` (v0.24), `MusicalContextV024` (profil, voix, calme, dense, énergie), `section` (INTRO, VERSE, BUILD, CHORUS, CLIMAX, BREAK), `voiceAnchor`, style, télémétrie de l'étage audio, horodatage.

Étapes : focus → basses → gardien → événements (enveloppes exponentielles : DROP τ 2,4 s, BREAK 1,4 s, PHRASE_END 1,6 s, RESUME 1,6 s ; CUT/TRANSITION inversent la direction du rêve et du focus d'impact) → montée (`buildState`, τ 0,9 s, pilotée par `rising` et `risingForMs`) → moment musical (CALM, INTRO, VERSE, BUILD, DROP, CHORUS, BREAK, RESUME, INSTRUMENTAL, PHRASE_END, TRANSITION, UNKNOWN) avec confiance → **porte de prudence** `gate = clamp((confiance − 0,32)/0,28, 0, 1) × rampe d'observation` (observation initiale 1,2 s) → phase organique (DREAMSCAPE : `dreamPhase += dt × 0,055 × (0,70 + 0,60·énergie) × activité × direction`, activité 0 en calme/inconnu) → stratégie du style → plafonds d'identité → protection vocale → basses → gardien → **rampe de sortie** (pas max par tick : 0,025 pour largeur/profondeur/focus/sphérique, 0,006 réverb, 0,08 dB basses ; le neutre, le veto et la protection vocale s'appliquent immédiatement) → directive.

**Protection vocale** (`ctx.voice`, `voiceAnchor` ou `voiceScore ≥ 0,62`) : DIRECTOR largeur ≤ 0,05 et focus 0 ; CINEMATIC/DREAMSCAPE largeur ≤ 0,38, profondeur ≤ 0,26, sphérique ≤ 0,28, réverb ≤ 0,06, focus ×0,25, pas de focus de bande. L'étage audio applique aussi ses propres bornes (`protectVoice`).

**Silence / pause / désactivation / style changé** : `stop()` ou directive neutre explicite avec raison ; le style change → `reset()` du directeur (les phases repartent de zéro).

**Veto du gardien** : traitement neutre (`neutral = true`) pendant le maintien (900 ms après violation dure, 500 ms après 3 ticks souples consécutifs), puis retour progressif (rampe de sortie).

## 4. Intégration

- `SmartEngine(sampleRate, legacyStageV023 = false, enableSpatialV025 = false)` : quand `enableSpatialV025`, `tick()` alimente `spatialSystemV025.update(...)` avec l'instantané du détecteur v0.23, les métriques, le contexte v0.24, la section, le drapeau voix, le style, `engine.musicSpatialTelemetry()` et l'horodatage ; publie `spatialDirective` et `spatialTelemetry`.
- `EngineHub` construit `SmartEngine(SAMPLE_RATE, enableSpatialV025 = true)` et pousse `engine.setMusicSpatial(smart.spatialDirective)` quand SMART Immersive est actif et que les bus de sons historiques sont désactivés ; sinon `setMusicSpatial(null)`. `resetAtmosphereDirection()` réinitialise aussi le système v0.25.
- `EngineCore` : `setMusicSpatial(d)` copie la référence dans `musicSpatialPending` ; `render()` lit la référence une fois par bloc et, hors bypass, appelle `musicStage.process(workL, workR, n, d)` à l'étape 2b ; `silenceStageForBypass` appelle `musicStage.clear()`. API de diagnostic : `musicSpatialActive`, `musicSpatialBlocks()`, `musicSpatialGuardianReductions()`, `musicSpatialNeutralBlocks()`, `musicSpatialTelemetry()`.
- `AutomationStack.stripForV025` : filtrage des couches de l'auto-stack (voir AUDIT §3).
- Diagnostics : `AtmosphereDiagnostics.v025*` (style appliqué, état du bus, phase arrêt / analyse / neutre / traitement, moment + confiance, mouvement, raisons focus / basses / gardien, paramètres demandés et appliqués, largeur latérale, corrélation, dérive, ΔRMS, Δ basses, Δ reste, crête entrée/sortie, true-peak estimé, réductions du gardien, compteurs). Panneau SMART : section « Identités musicales (v0.25) » ; `PlasmaScreen` : clés JSON `smartV025*`.

## 5. Limites de l'architecture

- L'analyse reste celle de v0.23/v0.24 (fenêtres et lissages inchangés) : les moments sont des **estimations** ; la porte de prudence réduit l'effet quand la confiance est faible, elle ne le force pas.
- Pas de séparation de sources (niveau 3 = étude).
- Les bandes sont des splits à un pôle : sélectivité douce (voir AUDIT §5).
- Le gardien de contrôle juge sur un instantané de 256 échantillons toutes les 50 ms (détection d'écrêtage / de true-peak par échantillonnage, pas une garantie sur tous les échantillons).
- Aucune mesure temps réel sur appareil : les chiffres CPU / mémoire sont JVM hors ligne, VM cloud partagée.
