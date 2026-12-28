# Notes de version — Sonic Sphere v0.23.0-alpha01 « SMART Cinematic Director »

Pré-release de test du nouveau moteur de mise en scène musicale de SMART.
**Aucune écoute réelle ni validation sur appareil (Pixel 6a / Android 16) n'a été faite** : toutes les mesures sont JVM hors temps réel (24 kHz). Le protocole d'écoute est fourni.

## Changements

### Mise en scène dirigée par la musique (CINEMATIC / DREAMSCAPE)
- **La musique dicte la mise en scène, aucune minuterie** : `MusicEventDetectorV023` détecte RISE, DROP, BREAK, RESUME, CUT, PHRASE_END, ACCENT, TRANSITION, VOICE_IN / VOICE_OUT, WIDTH_CHANGE, SILENCE avec hystérésis, seuils adaptatifs, confiance, latence mesurée et raison lisible ; `CinematicDirectorV023` traduit chaque événement en scène, texture (son) et mouvement spatial.
- **Trois identités distinctes** : **DIRECTOR** = chemin v0.22 intact (`AtmosphereMixer`, aucun cue) ; **CINEMATIC** = gestes événementiels (montée → voile + riser, drop → impact + sub-drop + expansion, break → dispersion radiale, reprise → convergence, cut → whoosh alterné L→R / R→L, 1 cut sur 4 en `reverse_impact`) ; **DREAMSCAPE** = scènes évolutives (« Pierre dans l'eau calme », « Œil du cyclone », « Montée intérieure », « Drop : pierre dans l'eau », « Dispersion onirique », « Retour de l'eau ») séparées par des **repos explicites** (aucune scène d'ambiance avant 3 s d'observation valide, pas de scène pendant une montée, repos de 10–13 s après scène).
- **NO_OP en incertitude** : ACCENT et PHRASE_END ne sont émis qu'en contexte actif (EPIC / INTENSE / BUILD / TRANSITION) ; en calme / mélancolique / neutre / break, CINEMATIC n'ajoute rien (scénario `calm` : 0 cue, bus à −240 dBFS, silence numérique exact). Budgets : 12 cues / 20 s (CINEMATIC), 14 (DREAMSCAPE).

### Moteur spatial réutilisé, pas de lit continu
- **`SpatialStageV023`** : 8 voix one-shot, chaque cue synthétisé par `VoiceSynth` (39 sons procéduraux, aucun échantillon, aucun oscillateur continu) et placé par les primitives existantes (`SpatialUnit` : pan equal-power, ITD, ombre de tête, atténuation distance, absorption air ; 41 mouvements déterministes), une **seule** `ReverbUnit` partagée alimentée par les sends de la scène (jamais la musique, `wetReturn` 0,85, `roomSize` 0,80 CINEMATIC / 0,88 DREAMSCAPE).
- **Drain gate** : quand plus rien n'est envoyé et que la queue de réverbe passe sous −90 dBFS, la réverbe est remise à zéro → silence numérique exact. Aucun grésillement, aucune nappe, aucune basse gonflée : la musique reste prioritaire.
- **Mixage avant le limiteur** (`EngineCore.mixStageBeforeLimiter`) : plafond RMS du bus relatif à la musique (0,42 CINEMATIC / 0,38 DREAMSCAPE / 0,35 sinon), AGC attaque 35 ms / relâchement 250 ms, duck borné (1,0 dB CINEMATIC / 1,2 dB DREAMSCAPE), **limiteur de sécurité non utilisé pour compenser** (0,00 dB GR sur tous les scénarios). Mode `setStageSolo(true)` pour écouter le bus isolé (musique coupée dans tous les blocs).
- **File de cues triée** (`EngineHub.stageCueQueue`, `PriorityQueue` par `atMs`) : une cue n'attend plus derrière les cues futures d'une scène ; délai de file mesuré 0–62 ms (≤ 1 tick de 64 ms).

### Diagnostic et onglet SMART
- L'onglet **SMART** est conservé ; le panneau Compose et le pont JS affichent : mode sélectionné vs voie de rendu active, analyse musicale, événement détecté (confiance, latence), scène choisie / repos / NO_OP, texture choisie, mouvement spatial choisi, **effet réellement rendu** (télémétrie du thread audio : son, mouvement, voix, âge), état du bus (activé / silence, RMS, crête), cues jouées / terminées / refusées, ainsi que les trois identités. Aucun libellé « spatialisation active » n'est affiché sans mouvement réellement rendu.

### Banc A/B reproductible
- `V023AbComparisonTest` : 4 scénarios synthétiques à vérité terrain + 8 extraits réels libres × 6 configurations (original, DIRECTOR, CINEMATIC, DREAMSCAPE, presets spatiaux seuls, SMART combiné) + bus isolés ; sortie WAV + CSV dans [`docs/measurements/v023/`](measurements/v023/README.md) (38 WAV de 4 s, 72 lignes de synthèse, 198 cues horodatés). Mesures : RMS, crête, true-peak estimé (Hermite 4×), balance L/R, corrélation, énergie et activité du bus, duck, limiteur, latences.
- Points mesurés : scénarios CINEMATIC / DREAMSCAPE — 0 cue perdu, énergie bus 6,3–8,9 %, bus actif 63,5–88,3 %, Δ RMS musique ≤ +0,44 dB, limiteur 0,00 dB, |Δ balance| ≤ 0,21 dB ; extraits réels — |Δ balance| ≤ 0,49 dB (CINEMATIC) / 0,18 dB (DREAMSCAPE), Δ RMS −0,36 à +1,09 dB, limiteur jamais au-delà de celui de la source seule.
- Limite connue : sur l'extrait réel très doux `calm_piano`, le détecteur heuristique déclenche des événements et CINEMATIC programme 6 cues (22,2 % de l'énergie du bus) — à écouter.

### Version
- `versionCode` 30, `versionName` `0.23.0-alpha01` ; onglet SMART conservé ; tests V0.18–V0.21 verts (contrat UI v0.21 mis à jour v0.23).

## Validation

- Tests JVM : **`./gradlew --no-daemon --offline testDebugUnitTest` → BUILD SUCCESSFUL**, 0 échec (dont `V023StageTest` 10 tests et `V023AbComparisonTest`).
- Banc A/B régénéré : `docs/measurements/v023/ab_summary.csv` (72 lignes), `ab_events.csv` (198 cues), 38 WAV de 4 s.
- **Non fait** : aucune écoute réelle, aucun test Pixel 6a / Android 16, aucun test instrumenté, aucun émulateur, aucune mesure temps réel sur appareil.

## Documents

[SMART_CINEMATIC_DIRECTOR_V023.md](SMART_CINEMATIC_DIRECTOR_V023.md) · [MUSIC_EVENT_DETECTION_V023.md](MUSIC_EVENT_DETECTION_V023.md) · [SPATIAL_ENGINE_INTEGRATION_V023.md](SPATIAL_ENGINE_INTEGRATION_V023.md) · [SOUND_LIBRARY_V023.md](SOUND_LIBRARY_V023.md) · [AUDIO_PIPELINE_V023.md](AUDIO_PIPELINE_V023.md) · [AB_COMPARISONS_V023.md](AB_COMPARISONS_V023.md) · [TEST_REPORT_V023.md](TEST_REPORT_V023.md) · [TEST_PROTOCOL_V023.md](TEST_PROTOCOL_V023.md) · [OPEN_SOURCE_V023.md](OPEN_SOURCE_V023.md) · [AUDIT_V023.md](AUDIT_V023.md) · [fiche de release](releases/v0.23.0-alpha01.md) · [mesures](measurements/v023/README.md)
