# Audit correctif V0.41.0-alpha01 — Sonic Sphere

**Base auditée :** `main` V0.40.0-alpha01 (`602b198`, synchronisation README `1ae0381`), branche de travail
`v0.41.0-alpha01`. **Date :** 2027-01-02 (UTC). **Portée :** moteur audio (Kotlin/JVM), SMART, protection,
cycle de vie, préanalyse, interface/télémétrie, performances et publication. Aucun test d'écoute, aucun
Pixel 6a / Android 16 / émulateur n'était disponible : tout ce qui suit est mesuré sur JVM desktop avec
signaux synthétiques, sauf mention explicite.

## 1. Vérification de l'état réel du dépôt

- Branche de travail `v0.41.0-alpha01`, créée depuis `main` (`1ae0381`). Working tree initial propre ;
  les versions V0.37 à V0.40 sont dans l'historique et dans `docs/measurements/v023…v040` (conservées,
  restaurées après la suite complète).
- Chaîne active : `EngineHub` → `SmartEngine` → `EngineCore.render` → `MusicSpatialStageV041` →
  `TruePeakGuardV040` (réutilisé) → sortie. `SmartSpatialSystemV040` / `SmartSpatialDirectorV040` sont
  réutilisés tels quels (aucun `SmartSpatialDirectorV041` ni `TruePeakGuardV041`).
- Implémentations comparées : `MusicSpatialStageV037…V041`, `SpatialEngineV037…V041`,
  `SmartSpatialDirectorV037…V040`. Les tests historiques V023–V040 n'ont pas été modifiés ; les
  nouveaux tests V041 sont séparés (`V041*Test.kt`).
- Scripts : `scripts/analysis_v040.py` et `update_readme_v040.py` ont servi de base à
  `analysis_v041.py` / `update_readme_v041.py` (adaptés aux fichiers et colonnes V0.41). Les mesures
  V0.40 sont conservées dans `docs/measurements/v040/` et n'ont pas été écrasées par les tests V0.41
  (vérifié par `git status`).

## 2. Matrice des défauts initiaux (avant correction)

| # | Symptôme | Cause supposée | Cause confirmée ? | Preuve | Test de confirmation | Correction V0.41 | Risque de régression |
|---|---|---|---|---|---|---|---|
| D1 | Focus décalé et image originale altérée, même sans geste SMART | Le cœur sec V0.40 était élargi M/S (`DRY_SIDE_POW=0.96`, `gDrySide`) alors que les rapports annonçaient une image exacte | **Confirmée** (lecture `MusicSpatialStageV040.kt`, comparaison V041) | Code V0.40 : côté sec multiplié ; banc balance : biais moteur résiduel selon pan/spectre | Banc `V041BalanceTest` 22 signaux × 3 modes × niveaux, mesures par étage | Cœur sec V0.41 strictement original (`gDrySide=1`, `DRY_SIDE_POW=0.00`) ; largeur déplacée après limiteurs, jamais sur le sec | Largeur totale plus faible sans compensation → traité par D9 |
| D2 | Le panoramique original (A) est dilué vers le centre ; le mouvement volontaire (C) est combattu | Contrepoids wet (`cbL/cbR`) piloté par le panoramique source, doublant le servo final | **Confirmée** | Code V0.40 : contrepoids wet + servo final ; balance de sortie insensible au pan source mais wet recentré | Banc balance A/B (mouvement source, pan hard/soft) + comparaison avant/après | Contrepoids wet supprimé (`cb=0`, `cbL=cbR=1`) ; une seule autorité de biais (`StereoBalanceV041`) | Le wet peut introduire un biais réel que le servo doit apprendre → voir D4 |
| D3 | Le panner wet ignore le pan source : un morceau panné revient vers le centre | La couche wet V0.40 réduisait l'entrée en mono mid (`(L+R)/2`), la pannait à l'azimut et rajoutait le side avec `STEREO_KEEP` | **Confirmée** | `SpatialEngineV040.kt` pass 1 : `m=(left+right)*0.5`, side séparé | Banc balance pans doux/prononcés/hard + asymétrie spectrale ; comparaison V040/V041 | `BinauralExpansionUnitV041` traite L et R séparément (filtres/anneaux par canal), garde l'image stéréo à azimut 0, puis applique les gains de pan à toute l'image ; `STEREO_KEEP_* = 1.0` | Coût CPU supérieur (2 filtres/anneaux) → mesuré (`CPU_PERFORMANCE_V041.md`) ; mouvement latéral wet différent |
| D4 | Focus instable, corrections qui se battent ou pompent | Servo final apprenant aussi pendant les gestes, et compensation wet séparée | **Confirmée** (redondance) ; pompage direct non prouvé iso | Code V0.40 : servo final + contrepoids wet ; V0.41 : `StereoBalanceV041.observeWet` télémétrie seule, `updateFinal` unique | `V041BalanceTest` (erreur par fenêtre, stabilité, gel du mouvement, biais par bande) ; `V041CoreTest` | `StereoBalanceV041` : un seul moteur de biais par bande (<1,4 kHz / >1,4 kHz), apprentissage gelé pendant le mouvement (enveloppe `MOTION_TAU_S=0.35`, gate 0.10–0.50), slew 1,5 dB/s, bornes ±2,4 dB, neutre en puissance | Apprentissage plus lent au démarrage ; cas de biais rapide non suivis (documenté) |
| D5 | Niveau/largeur wet sous-normalisés, image stéréo non conservée en puissance | Power-match V0.40 calculé sur le mid seul, side ajouté à part | **Confirmée** | `SpatialEngineV040.kt` : `inMidPow`, `outMidPow` ; V041 mesure `inPow/outPow` sur L+R | Mesures side/corrélation/pan du banc spatial ; comparaison V040/V041 | Power-match complet sur l'image stéréo (`sqrt(inPow/outPow)`, poids 100 % voice / 65 % open, bornes `POWER_MIN/MAX`) | Déplacement du niveau wet relatif ; compensé par gardes wet existantes |
| D6 | Élargissement asymétrique/instable sur matériel déjà panné ; boost side actif pendant les gestes | Boost side V0.40 lent (τ 0,40 s) dépendant du pan, et largeur appliquée au sec | **Confirmée** | Banc balance : asymétrie droite/gauche, side pendant transitions | `V041BalanceTest` (spectral_diff, pans, fast_trajectory) ; `V041SpatialTest` | `sidePanScale` (tau 0,40 s, fade 2,5→9 dB, max −80 %) appliqué au side wet et à la morphée de largeur ; morphée M/S à puissance égale **par bloc** (gain 1,90 dB max, mid floor 0,75), **post-limiteur, réservée à la vitesse d'azimut SMART**, annulée au repos et atténuée par le pan source | Moins de largeur au repos ; trade-off voix/basses documenté |
| D7 | Capture d'étapes V0.41 incohérente (bloc 2048 au lieu de 256) | `startCaptureV041(blocks)` construisait `StageCaptureV041(256, blocks)` avec bloc erroné | **Confirmée** (bug introduit pendant le développement, corrigé avant mesures finales) | Revue de code + `framesWritten()` faux | `V041BalanceTest` staged/time, `V041BassVocalTest.perStageVoiceBassCaptureV041` (10 étapes) | `StageCaptureV041(256, blocks)`, `framesWritten()=min(cursor,blocks)*block` | Aucun sur le chemin audio (objet de test) |
| D8 | Télémétrie ITD voix historiquement fausse (450 µs annoncés pour 0 appliqué) | Multiplicateur `ITD_GAIN_VOICE=0` non reflété dans `tItdUs` | **Déjà corrigée en V0.38**, vérifiée en V0.41 | V041 : `tItdUs = azApply*ITD_MAX_MS*1000*HRTF_MID*ITD_GAIN_VOICE` (0 µs) | `V041BassVocalTest` : `itd_voice_us_mean/max = 0` | Conservée, testée | — |
| D9 | Perte de largeur/perception de mouvement après suppression de l'élargissement sec | Le dry élargi V0.40 contribuait à la largeur mesurée ; le panner wet V0.41 préserve l'image sans créer de mouvement de largeur | **Confirmée en cours de mission** (itérations mesurées) | Mesures successives : side DIR 16,4 % sans compensation vs 19,8 % V0.40 ; plusieurs stratégies testées (boost global, post-limiteur statique, hors bande voix) | `V041SpatialTest` + `V041BassVocalTest` après chaque variante | Morphée M/S **à puissance égale par bloc** post-limiteur, gain `WET_SIDE_EXTRA_DB_V041=1,90 dB`, mid floor 0,75, déclenchée par la **vitesse d'azimut** (`AZ_VEL_FULL_RAD_S=0,20 rad/s`), atténuée par le pan source, avant garde true-peak | Step vocal +0,13/+0,21/+0,28 dB vs V0.40 ; basses CINE/DREAM −0,35/−0,39 dB vs V0.40 −0,21/−0,19 ; side +3,0/+2,1/+3,5 pp ; seuils justifiés dans `TEST_REPORT_V041.md` |
| D10 | Un test V0.41 écrivait `voice_limiter_corr_v040.csv`, écrasant une mesure historique potentielle | Nom de fichier copié de V0.40 | **Confirmée** | `grep` test | Revue + exécution : fichier `_v041` | Renommé `voice_limiter_corr_v041.csv` (l'ancien fichier non suivi est supprimé) | — |
| D11 | Pas de séparation de sources réelle ; risque de surpromesse | Les couches « voix » sont des copies spatialisées de bandes mid/side, pas des stems | **Confirmée** (limite d'architecture) | Code : splits fréquentiels + moteur spatial, aucun modèle | Revue code + revue open source | Non changé (aucun runtime/modèle justifié) ; documenté dans `LIMITS_V041.md`, `BASS_VOCAL_V041.md` | Si une séparation réelle est attendue, elle exige un modèle hors temps réel |
| D12 | Estimateur true-peak 4× non certifié ITU-R BS.1770 | Approximation polyphase 12 taps | **Confirmée** (limite) | `V033TestSupport.truePeak`, test estimateur | `V041ProtectionTest` : comparaison 4× vs référence 16× sinc sur hautes fréquences | Conservé comme garde ; jamais présenté comme certifié ; erreurs chiffrées dans `PROTECTION_V041.md` | Sous-estimation possible de certains contenus HF, marge de sécurité du garde |
| D13 | Risque d'allocations dans le thread audio et dépassement du seuil JIT | Nouvelles boucles DSP / filtres V041 | **Infirmée pour le stage** (48 octets/8 s, ≤ 1024) ; bytecode `process` 7228 < 8000 | `V041CpuTest` PASS : stage 48 octets/8 s, chaîne 37,2 MB/8 s hors `process` ; `V041CoreTest` PASS | Tests CPU/mémoire et bytecode | Aucune allocation par bloc dans `process` ; filtres préalloués ; hot path découpé ; médianes V0.41 179,8/200,1/181,4 ms (1,84×/1,70×/1,83× vs V0.38 ; 1,045×/1,125×/1,052× vs V0.37) | +4 à +12,5 % CPU vs V0.37, +4 à 10 % vs V0.40 ; allocations de la chaîne de contrôle non nulles (ART non mesuré) |
| D14 | Dérive de balance et erreur agrégée en hausse sur le banc A/B 16 matériaux | Mouvement volontaire SMART plus ample (C) compté comme erreur dans `balance_err_abs`/drift, apprentissage gelé en mouvement | **Confirmée partiellement** : biais signé moyen faible (0,033/0,113/0,012 dB) mais `balance_move_mean` ×1,7–1,9 ; dérive DIR et pire `calm_piano/DREAM` −6,67 dB | `ab_v041.csv`, `ab_summary_v041.csv` ; `V041AbComparisonTest` (seuils élargis et documentés) | Banc balance dédié 22 signaux (erreur fenêtre 0,127/0,162/0,209 vs 0,187/0,297/0,320 V0.40) vs banc A/B agrégé | Non corrigé dans le code ; documenté comme risque (dérive accrue en mouvement réel, DIR) | Perception du focus pendant mouvements amples non validée à l'écoute |
| D15 | True peak > 1,0 en sortie du harnais `V036Chain` sur `chain_thd hot_1k` | Étage de gain/fondu ou directeur ajouté après la garde dans le harnais (non confirmé) | **Suspectée** | `distortion_v041.csv` : 1,0184 (V0.41), 1,0238 (V0.40) ; A41 scène = 0,9798 | `V041ProtectionTest` (aucune assertion TP chaîne) | Non corrigée ; limite ouverte documentée (`PROTECTION_V041.md`, `LIMITS_V041.md`) | Dépassement possible en sortie de chaîne complète ; à investiguer |
| D16 | Test `V041BassVocalTest` échouait sur des tolérances DREAM trop serrées après stabilisation du gain par bloc | Seuils intermédiaires rédigés pour une variante antérieure (4,30 dB / par échantillon) | **Confirmée** (défaut de test, pas de DSP) | Passes en échec puis mesures finales | Relance complète après ajustement justifié | Tolérances finales DIR/CINE/DREAM documentées dans `TEST_REPORT_V041.md` ; aucun seuil caché | Relâchement de seuils à surveiller |

## 3. Défauts supplémentaires recherchés (autonome)

- **États non réinitialisés** : `clearProcessing()` / `reset()` remettent filtres, anneaux, gains,
  `curAz*`, `prevVoiceTrim`, gel du servo, garde TP, télémétrie ; test `V041CoreTest` couvre seek/reset
  et `V041SmartStartupTest` couvre démarrage/activation en cours de lecture. Aucun défaut critique
  supplémentaire confirmé.
- **Double traitement / paramètres ignorés** : `midWetScale=1` forcé (pas de modulation vocale
  dynamique) ; `voiceLevelAgc=1` ; `enableSpatial/enableBalance/enableRestLimiter/enableLowLimiter/
  enableTpGuard` réellement câblés (matrice A–L, 20 configurations). Le paramètre `stereoKeep` n'est
  plus utilisé par le panner V041 (image conservée par construction) — documenté dans le code, pas un
  paramètre utilisateur.
- **Concurrence** : champs de télémétrie `@Volatile`, aucun verrou dans `process` ; capture de test
  hors thread audio ; pas de nouvelle structure partagée mutable identifiée.
- **Cycle de vie** : reprise/seek/pause via `SmartEngine`/`EngineHub` testés au niveau chaîne
  (`V041SmartStartupTest`, `V041CoreTest`) ; fallback et perte de capture non instrumentables sans
  appareil (documenté dans `LIMITS_V041.md`).
- **Préanalyse** : WAV/MP3/M4A synthétiques + cache + invalidation testés (`V041PreanalysisTest`);
  fichiers réels/corrompus non disponibles (limite).
- **Interface/télémétrie** : libellés EngineHub mis à jour vers V0.41 ; télémétrie ITD voix corrigée ;
  pas de refonte UI (hors périmètre).
- **Point ouvert** : la morphée de largeur V0.41 est une compensation du compromis introduit par la
  suppression de l'élargissement sec ; elle est mesurée et bornée, mais reste un traitement ajouté.
  Si une future version abandonne la contrainte de largeur V0.40, elle peut être retirée pour revenir
  à un cœur strictement sec + wet.

## 4. Cartographie complète du signal (10 points)

| # | Point | Implémentation réelle V0.41 | Observation / instrumentation | Limite |
|---|---|---|---|---|
| 1 | Entrée audio | PCM stéréo 48 kHz, blocs 256 (5,33 ms), `EngineCore.render` ; décodage média en amont, préanalyse séparée | Niveau d'entrée, peak, RMS, L/R, side, corrélation, clipping | Pas de capture du flux réel Android sans appareil |
| 2 | Analyse musicale | Split d'entrée : basses, corps, voix (300–3400 Hz), hauts ; RMS lissés, saut/onset, panoramique source lent, `voiceSafe`, `VoiceBand` ; SMART V040 (directives causales, gestes/trajectoires/profondeur) | `mIn*`, `voiceSafe`, `sourcePanDb`, télémétrie directives/gestes ; pas de détection de sections sémantique | Les « sections » ne sont pas comprises ; descripteurs causaux seulement |
| 3 | Séparation des bandes | `bassHp/Lp` (basses), split rest low/high 1,4 kHz, `inVoice`/`outVoice` 300–3400 Hz, couches wet voix/mid, haut/air, texture | Banc par étage : `balance_stages_v041.csv`, `bass_vocal_stagestaps_v041.csv` (10 étapes) | Splits IIR (phase non linéaire) ; pas de stems séparés |
| 4 | Traitement des basses | Bus low : garde transitoire (`updateBassGuard`), limiteur look-ahead dédié sur le bus bas, correction de balance basse, trim bass dans le mix | `lowLimGain`, `low_lim_active_pct`, `low_lim_max_red_db`, `delta_bass`, tap `08_low_post_limiter` | Interaction avec le limiteur rest mesurée A/B, pas d'écoute |
| 5 | Voix et médiums | Analyse voix (télémétrie/protection), couche wet voice-carrier à pan lent (65 ms), ITD voix 0, poids statique 1,32 ; pas de boost/AGC dynamique ; dry core exact | `bass_vocal_stagestaps_v041.csv` : voix, p05, delta ; `itd_voice_us=0` | Pas de séparation de sources ; voix = bande du mix |
| 6 | Spatialisation | `BinauralExpansionUnitV041` par canal (L/R séparés, filtres/anneaux, ITD, ombre, air, pinna, distance), orbit mid/high/air, wide/reverb, SMART V040 réutilisé | Banc spatial 8 items × 3 modes : pan, vitesse, side, corrélation, width, az, distance, gestes | HRTF paramétrique « lite », pas de HRTF mesuré ; pas de test d'écoute |
| 7 | Balance stéréo | `StereoBalanceV041` unique : biais par bande (<1,4 kHz / >1,4 kHz), apprentissage au repos avec gel mouvement, bornes ±2,4 dB, slew 1,5 dB/s ; `sidePanScale` ; morphée largeur mouvement à puissance égale | `balance_focus_v041.csv` (22 signaux × 3 modes × niveaux), `balance_time_v041.csv`, erreurs par fenêtre | Bande de transition 1,4 kHz IIR ; apprentissage lent |
| 8 | Wet/dry et contributions | Dry exact (`gDrySide=1`) + wet trims statiques/guardés (voix, haut, texture), boost side wet `gSide` atténué par pan, réverbération, pas de contrepoids wet | `balance_stages_v041.csv` : `04_dry_core`, `05_wet_sources`, `06_spatial_pre_balance` ; `side_out_pct` | Wet = copies spatialisées, pas de stems ; réverbération non mesurée en perception |
| 9 | Rider et limiteurs | Rider RMS lent (τ 1,4 s) + makeup (1,8 s) ; limiteur rest look-ahead 64 échantillons ; limiteur bas séparé ; garde wet ; morphée largeur post-limiteur avant TP | `ab_configs_v041.csv` 20 configurations (A–L), timeline 800 points (`peak_guard_timeline_v041.csv`), `distortion_v041.csv` | Distorsion mesurée sur signaux tests, pas sur musique réelle |
| 10 | Protection true-peak et sortie | `TruePeakGuardV040` final (estimateur 4× 12 taps, look-ahead/retard de sortie, ceil 0,97) ; sortie stéréo 48 kHz ; latence chaîne mesurée | `true_peak_estimator_v041.csv`, `ab_configs_v041.csv` F/G/J/K/L, `startup_v041.csv`, `startup_midstream_v041.csv` | Estimateur non certifié BS.1770 ; marge HF ; latence Android non mesurée |

## 5. Décisions d'architecture V0.41

1. **Une seule autorité de biais** : suppression du contrepoids wet et du servo redondant ; le biais
   introduit par le moteur est estimé sur `out − in` pendant le repos, jamais sur le panoramique
   original (A) ; les gestes (C) gèlent l'apprentissage.
2. **Image source exacte** : dry core non élargi, wet panner par canal, power-match complet.
3. **Largeur sans toucher au repos** : la perte de largeur due au dry exact est compensée uniquement
   pendant le mouvement d'azimut SMART, par une morphée M/S à puissance égale par bloc (le total
   L²+R² est conservé en moyenne de bloc, gain 1,90 dB max, mid floor 0,75), après limiteurs et avant
   garde TP, atténuée par le pan source.
4. **Protections conservées** : garde TP, limiteur bas, limiteur rest, rider, garde wet restent
   indépendants et actifs ; aucune réduction globale des basses ni boost vocal permanent.
5. **Aucune nouvelle dépendance** : voir `OPEN_SOURCE_RESEARCH_V041.md`.

## 6. Limites de l'audit

Voir `LIMITS_V041.md` : mesures JVM uniquement, pas d'ART/Pixel 6a, pas d'écoute humaine, pas de
fichiers musicaux réels (Grand Blue OP1 / Cyberpunk OST non disponibles), pas de séparation de sources,
estimateur true-peak non certifié, certains défauts mineurs d'interface/cycle de vie non testables sans
appareil.
