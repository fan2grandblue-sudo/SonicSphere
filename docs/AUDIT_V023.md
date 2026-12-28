# Audit — Sonic Sphere v0.23.0-alpha01 « SMART Cinematic Director »

**Date :** 28 décembre 2026 · **Branche :** `v0.23.0-alpha01` · **Commit de code :** `5aabbfe1eb2d26139a7b38051e379e838ab59a86` · **Merge sur `main` (tag `v0.23.0-alpha01`) :** `528fb5eb61ac21c8fe8c0e6cada69051bdcbda73`
**Méthode :** revue du code et des documents, exécution des tests JVM et du banc A/B, vérifications de l'APK Release publié (SHA-256, digest GitHub, `apksigner`, `aapt2`), contrôle automatique du README. **Aucune écoute réelle, aucun test sur appareil (Pixel 6a / Android 16), aucun test instrumenté, aucun émulateur.**

## 1. Verdict

La mission est livrée dans le périmètre vérifiable hors appareil : la mise en scène est dirigée par les événements musicaux (aucune minuterie), le moteur spatial existant est réutilisé (pas de lit continu, silence numérique exact au repos), les trois identités sont distinctes (DIRECTOR = référence v0.22 intacte), le banc A/B est reproductible (WAV + CSV dans le dépôt), les 12 documents + le README des mesures existent, l'APK Release signé est publié en pré-release avec des assets identiques, et le README est synchronisé (contrôle automatique vert).

**Ce qui reste ouvert et n'est pas masqué** : aucune validation à l'écoute ni sur appareil ; faux positifs du détecteur sur l'extrait réel très doux `calm_piano` ; cuts DREAMSCAPE 5/7 ; 20 sons et 20 mouvements sur 39 / 41 seulement exercés par le banc ; pas de PR GitHub possible avec le jeton disponible (merge `--no-ff` direct sur `main`, voir §5).

## 2. Conformité à la mission

| Exigence | Réalisation | Preuve / statut |
|---|---|---|
| « La musique dicte la mise en scène », pas de minuterie | Détecteur + directeur événementiels : chaque cue porte l'événement, la confiance et la latence d'origine ; scènes et budgets par fenêtre de 20 s ; aucun planificateur périodique | `ab_events.csv` (198 cues), `V023StageTest`, `V023AbComparisonTest` ; **vérifié JVM** |
| Événements : BUILD/RISE, BREAK/RESUME, CUTS alternés L→R / R→L, DROP/climax, PHRASE_END | `MusicEventDetectorV023` + `CinematicDirectorV023` ; whoosh alternés strictement (`cutSide` n'avance que si le whoosh est émis), 1 cut sur 4 en `reverse_impact` | `build_drop` 2/2, `break_resume` 2/2, `cuts` 6/7 (CINEMATIC) ; balances du bus solo +4,84 → −1,54 dB, −4,95 → +1,47 dB, … |
| Hystérésis, seuils adaptatifs, confiance, latence mesurée | Fenêtres courtes / moyennes / base / historique, warm-up par événement, blocages et cooldowns, confirmation BREAK 650 ms stabilisée, `eventAtMs` vs `now`, `eventConfidence`, `eventReason` | [MUSIC_EVENT_DETECTION_V023.md](MUSIC_EVENT_DETECTION_V023.md) ; latences 64–1 024 ms selon l'événement |
| NO_OP en incertitude | ACCENT et PHRASE_END seulement en contexte actif (EPIC / INTENSE / BUILD / TRANSITION) ; CINEMATIC n'ajoute rien en calme / mélancolique / neutre / break | `calm` / CINEMATIC : **0 cue**, NO_OP 100 %, bus à −240 dBFS |
| Latence de mise en scène mesurée (pas de mouvement plusieurs secondes après un cut) | File de cues **triée par `atMs`** (`EngineHub` + banc) ; délai de file mesuré **0–62 ms** (≤ 1 tick de 64 ms) ; assertion du banc ≤ 70 ms ; abaissement de la latence détecteur→cue : 64–1 024 ms | `ab_events.csv` (`scheduled_abs_ms` vs `triggered_ms_from_start`), 198 cues |
| Bibliothèque : 39 sons, 41 mouvements | `StageSound` (39), `StageMovement` (41), `VoiceSynth` (13 moteurs, 0 échantillon), `MovementLibrary` (trajectoires déterministes bornées) | Tests `soundLibraryIsRichDistinctAndBounded`, `everyMovementIsARealDistinctTrajectory` ; banc : 20 sons / 20 mouvements exercés (limite nommée) |
| 3 identités : DIRECTOR intact / CINEMATIC / DREAMSCAPE | DIRECTOR = `AtmosphereMixer` v0.22, 0 cue ; CINEMATIC = gestes événementiels ; DREAMSCAPE = scènes évolutives + repos | Cues DROP disjoints entre CINEMATIC et DREAMSCAPE ; `build_drop` 5 vs 10 cues ; `calm` 0 cue vs scène + repos 21,5 % |
| Diagnostic UI, onglet SMART conservé | Panneau Compose + pont JS : voie active, analyse, événement, scène / repos / NO_OP, texture, mouvement choisis, **effet réellement rendu** (télémétrie audio), état du bus, cues ; aucun « spatialisation active » sans mouvement rendu | `V021UiContractTest` 7/7 (contrat v0.21 mis à jour v0.23) ; **UI non observée à l'écran** (pas d'émulateur / appareil) |
| Banc A/B reproductible obligatoire | 6 configurations (original, DIRECTOR, CINEMATIC, DREAMSCAPE, presets spatiaux seuls, SMART combiné) + bus isolés ; PCM réf/traité, RMS, crête, true-peak estimé, énergie/balance, énergie et activité du bus, événements et début/fin des mouvements | [AB_COMPARISONS_V023.md](AB_COMPARISONS_V023.md), [docs/measurements/v023/README.md](measurements/v023/README.md) : 72 lignes, 198 cues, 38 WAV de 4 s (14 Mo) + 84 WAV complets régénérés (non versionnés) |
| Protocole d'écoute Pixel 6a / Android 16 | Protocole complet à exécuter (matériel, ordre d'écoute 1→6 puis bus isolés, grille, seuils d'échec, tableau de relevé vierge, vérifications UI) | [TEST_PROTOCOL_V023.md](TEST_PROTOCOL_V023.md) — **non exécuté** |
| Ne jamais présenter une mesure JVM comme validation physique | Tous les documents répètent : JVM hors temps réel, 24 kHz, true-peak estimé, pas d'écoute, pas de Pixel 6a | [RELEASE_NOTES_V023.md](RELEASE_NOTES_V023.md), [TEST_REPORT_V023.md](TEST_REPORT_V023.md), [AB_COMPARISONS_V023.md](AB_COMPARISONS_V023.md) |

## 3. Interdits audio — réponse et preuve

| Interdit | Réponse v0.23 | Preuve mesurée (JVM) |
|---|---|---|
| Grésillement permanent, bruit blanc en pseudo-ambiance, oscillateur continu | Aucun lit dans le bus de scène : voix one-shot uniquement, `VoiceSynth` sans bruit continu ; `calm` CINEMATIC : bus exactement à 0 | Bus à −240 dBFS sur `calm` / CINEMATIC ; test unitaire « no permanent bed » ; drain gate → `reverb.reset()` |
| Basse gonflée | `SUB_DROP` réservé à CINEMATIC DROP, DREAMSCAPE sans sub ; pas d'EQ ni de boost basse | Δ RMS musique ≤ +0,44 dB (scénarios) ; `sub_drop` absent des cues DREAMSCAPE |
| Voix métalliques | Aucun traitement de voix ; voice anchor : pads sensibles à la voix atténués (× 0,55) | Test `directorRespectsVoiceAnchorBudgetAndDirectorLegacy` ; **non jugé à l'oreille** |
| Saturation / clipping | Plafond de scène à genou (0,34 / 0,32), mixage avant limiteur, limiteur de sécurité unique | Crête de sortie ≤ −1,12 dBFS sur les scénarios ; true-peak estimé ≤ −0,96 dBTP ; 0,00 dB de GR sur tous les scénarios |
| Panoramique permanent, déséquilibre L/R | Chaque cue suit une trajectoire finie (pose sur la durée du son) puis s'arrête ; whoosh alternés ; séparation gauche/droite bornée | \|Δ balance\| ≤ 0,21 dB (scénarios), ≤ 0,49 dB (8 extraits réels CINEMATIC), ≤ 0,18 dB (DREAMSCAPE) |
| Masquage de la musique | Mixage avant limiteur sous plafond RMS relatif à la musique (0,42 / 0,38), AGC 35 / 250 ms, duck borné (1,0 / 1,2 dB), la musique n'est jamais atténuée pour faire de la place | Δ RMS musique ≤ +0,44 dB (scénarios) ; duck mesuré 0,00 dB partout ; énergie du bus 6,3–8,9 % (scénarios), 0,7–22,2 % (extraits CINEMATIC / DREAMSCAPE) |
| Réverb excessive | Une seule `ReverbUnit` partagée, sends de la scène uniquement, `wetReturn` 0,85, drain gate sous −90 dBFS | Queue mesurée dans le bus solo (chaque cue reste > −70 dBFS, crête ≤ −8,5 dBFS) ; **non jugé à l'oreille** |
| Effets par minuterie | Aucun timer d'effet ; seuls les événements déclenchent des cues ; budgets 12 / 14 cues par 20 s | `V023StageTest` (budget), `ab_events.csv` (événement d'origine par cue) |
| Bus d'effets séparé ; limiteur non utilisé pour compenser | Bus `SpatialStageV023` séparé, mixé avant le limiteur ; solo (`setStageSolo`) ; limiteur jamais sollicité par la scène | GR 0,00 dB (scénarios) ; sur extraits, GR ≤ GR de la source seule (0,26 dB sur `electronic_dense`, source à 0,00 dBFS) |
| « Le silence est une décision artistique valide » | Repos explicites après chaque scène (10–13 s), repos d'ouverture ≥ 3 s avant toute scène d'ambiance DREAMSCAPE, pas de scène pendant une montée, NO_OP CINEMATIC en calme | `calm` / DREAMSCAPE : 21,5 % des ticks en repos, bus actif 63,5 % ; `calm` / CINEMATIC : 0 cue |

## 4. Points d'attention et limites connues

1. **Faux positifs sur musique douce réelle** : `calm_piano` (Nocturne de Chopin) déclenche RISE, DROP, CUT, TRANSITION ; CINEMATIC programme 6 cues (22,2 % de l'énergie de sortie, bus actif 67,3 %), DREAMSCAPE 7 cues (21,6 %, 67,1 %), DIRECTOR 0 cue. La règle « contexte actif » ne suffit pas : le contexte estimé n'est pas CALM sur cet extrait. À écouter / affiner.
2. **Détecteur heuristique** : pas de vérité structurelle ; confiance et raison sont des estimations. Les 3 premières coupes du scénario `cuts` (1,5–4,5 s) ne sont pas toutes suivies d'un cue (warm-up 1,2 s, observation et scène d'ambiance DREAMSCAPE) → CINEMATIC 6/7, DREAMSCAPE 5/7.
3. **Couverture du banc** : 20 sons / 39 et 20 mouvements / 41 exercés par les scénarios et extraits ; le reste est couvert par les tests unitaires de la bibliothèque.
4. **Mesures JVM hors temps réel** : 24 kHz (application : 48 kHz), tick du banc 64 ms (boucle `EngineHub` : 50 ms), true-peak estimé Hermite 4×, extraits de 12 s en un seul passage.
5. **Aucune validation perceptive ni matérielle** : pas d'écoute, pas de Pixel 6a / Android 16, pas de test instrumenté, pas d'émulateur ; UI non vue à l'écran ; pas de mesure de CPU, chauffe, autonomie, latence audio réelle, Bluetooth, écran verrouillé.
6. **Taille du dépôt** : +14 Mo pour les 38 WAV de 4 s versés dans `docs/measurements/v023/wav/` ; les WAV complets restent hors dépôt (`app/build/`).

## 5. Publication et intégrité

| Étape | État |
|---|---|
| Branche `v0.23.0-alpha01` | poussée sur `origin` (commit de code `5aabbfe1eb2d26139a7b38051e379e838ab59a86`) |
| PR → `main` | **Impossible avec le jeton disponible** : `POST /pulls` → HTTP 403 « Resource not accessible by personal access token » (`x-accepted-github-permissions: pull_requests=write`). Aucun force-push. |
| Merge sur `main` | commit de merge `--no-ff` `528fb5eb61ac21c8fe8c0e6cada69051bdcbda73` (« Merge branch 'v0.23.0-alpha01' : SMART Cinematic Director (v0.23.0-alpha01) ») poussé sur `main` (équivalent du merge de PR, sans la PR) ; `main` était vert : 570 tests JVM, 0 échec avant merge |
| Tag `v0.23.0-alpha01` | tag annoté sur `528fb5eb61ac21c8fe8c0e6cada69051bdcbda73`, poussé |
| APK Release signé | `./gradlew --no-daemon --offline assembleRelease` → BUILD SUCCESSFUL ; `SonicSphere.apk` 144 426 973 octets, SHA-256 `2cdf306c924153ccc28f11ad5b91af9353d78d1a1e8c9d293b4acca6d2184408` ; `apksigner verify` : v2 true, 1 signataire RSA 4096 (CN=Sonic Sphere), empreinte certificat SHA-256 `0d06d943ca9a2075a5752382d4e36594ead65d6f583974f380d643f30d4a0df7` ; `aapt2` : `com.sonicsphere`, versionCode 30, versionName `0.23.0-alpha01`, minSdk 29, targetSdk 35, `arm64-v8a`, non debuggable |
| Pré-release GitHub | `v0.23.0-alpha01`, pré-release (id 501259736) : https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/v0.23.0-alpha01 ; assets `SonicSphere.apk` (144 426 973 octets, digest GitHub `sha256:2cdf306c…4408` identique au SHA-256 local) et `SonicSphere.apk.sha256` (82 octets) |
| Documentation de release | commit de documentation sur `main` : `docs/releases/v0.23.0-alpha01.md`, `docs/AUDIT_V023.md`, `docs/TEST_REPORT_V023.md`, `docs/RELEASE_NOTES_V023.md`, les 8 autres documents v0.23, `docs/measurements/v023/`, README synchronisé (bloc courant, badge, lien de téléchargement, section « Installer sur Android », section « Nouveautés v0.23.0-alpha01 », liens historiques conservés) |
| Contrôle README ↔ release | `GITHUB_TOKEN=… python3 scripts/check_readme_release.py --apk-file app/build/outputs/apk/release/app-release.apk` → **OK — README, liens APK, SHA-256 et notes de version sont synchronisés avec la release publiée v0.23.0-alpha01** (versionCode 30, date 2026-12-28, taille 144 426 973 octets, SHA-256 identique au fichier local et à l'asset `.sha256`, 216 liens relatifs du README vérifiés) ; liens relatifs des 13 documents v0.23 vérifiés (0 cassé) |

## 6. Documents livrés (12 + README des mesures)

[SMART_CINEMATIC_DIRECTOR_V023.md](SMART_CINEMATIC_DIRECTOR_V023.md) · [SPATIAL_ENGINE_INTEGRATION_V023.md](SPATIAL_ENGINE_INTEGRATION_V023.md) · [MUSIC_EVENT_DETECTION_V023.md](MUSIC_EVENT_DETECTION_V023.md) · [SOUND_LIBRARY_V023.md](SOUND_LIBRARY_V023.md) · [AUDIO_PIPELINE_V023.md](AUDIO_PIPELINE_V023.md) · [AB_COMPARISONS_V023.md](AB_COMPARISONS_V023.md) · [TEST_REPORT_V023.md](TEST_REPORT_V023.md) · [TEST_PROTOCOL_V023.md](TEST_PROTOCOL_V023.md) · [OPEN_SOURCE_V023.md](OPEN_SOURCE_V023.md) · [RELEASE_NOTES_V023.md](RELEASE_NOTES_V023.md) · [AUDIT_V023.md](AUDIT_V023.md) (ce document) · [releases/v0.23.0-alpha01.md](releases/v0.23.0-alpha01.md) · [docs/measurements/v023/README.md](measurements/v023/README.md)
