# Rapport de tests v0.30 — ce qui est prouvé et ce qui ne l'est pas

## 1. Tests automatisés (JVM)
- Suite complète : voir section « Résultat » ci-dessous (mise à jour après le run complet).
- Nouveaux tests v0.30 :
  - `V030StageTest` 8/8 : passthrough bit-exact à l'arrêt, source mono centrée sans compensation,
    gestes centrés, crête maîtrisée sans clamp, queue de reverb tenue à l'arrêt, reverb OFF réelle,
    ids de room, scène large non sur-élargie.
  - `V030IntelligenceTest` 10/10 : 14 sections + abstention, structure 36 s, transitions, émotions,
    instruments honnêtes, refus des poids indéterminés, score SSSCORE 2 aller-retour + checksum,
    import v1, suivi de score (dérive/seek/pause/fallback), anticipation conditionnelle.
  - `V030StabilityTest` 2/2 : 24 rendus v029/v030 + queue de reverb.
  - `V030AbComparisonTest` 1/1 (~66 s) : 60 rendus versions, 30 rendus modes, 10 rendus reverb,
    16 rendus presets, 67 WAV et 8 CSV.
  - `V030BenchQcTest` 3/3 : invariants CSV, absence de fuite de noms de sources réelles, cohérence
    des colonnes.

## 2. Tests audio synthétiques et fichiers réels
- **Synthétiques** : `hot_bass_voice`, `electronic_dense`, `fast_percussion`, `brickwall_pop`,
  `compressed_mix`, `structured_track`, `sudden_transitions`, `voice_hold`, etc. servent aux mesures
  de stabilité, modes, reverb, presets et performance.
- **Extraits musicaux réels libres** : Chopin, Beethoven, Choral Compline, Monroeville,
  Under The Spell (déjà présents dans les versions précédentes), utilisés pour la stabilité et le banc.
- **Morceaux commerciaux** : « I Really Want to Stay at Your House » (Cyberpunk OST), « Hikaru Nara » (Your Lie in April OP1), « Grand Blue » de Shōnan no Kaze (Grand Blue OP1), « Black Sorrow — Alien Stage » **non disponibles → NON TESTÉS**. Aucun résultat
  ne doit être interprété comme une validation sur ces morceaux.
- Aucun test d'écoute humaine ; aucune mesure de latence audio réelle, CPU ou mémoire sur appareil.
- Perf JVM desktop (`performance_v030.csv`) : v027 22,2× (min 14,4), v028 21,8× (15,6), v029 22,2×
  (11,4), v030 DIRECTOR 23,9× (11,4), CINEMATIC 24,1× (11,3), DREAMSCAPE 26,9× (17,8) — temps réel
  ×53,3; **desktop JVM, pas Pixel 6a**. Mémoire (`memory_v030.csv`) : tas JVM +158,5 Mo sur 60 rendus
  (20,8 → 179,3 Mo), non représentatif de la RSS Android ; fuite éventuelle non conclue.

## 3. Tests sur appareil et validation humaine
- **Pixel 6a / Android 16 : NON TESTÉ** (aucun appareil, aucun émulateur, aucun test instrumenté,
  UI non vue, `lintDebug` non relancé). Protocole : `docs/PIXEL6A_VALIDATION_V030.md`.
- **Validation d'écoute humaine : NON RÉALISÉE.** Les tests JVM, mesures et WAV ne sont pas une preuve
  d'écoute. Les phases A–D ne sont pas déclarées « validées à l'écoute » : seuls les critères
  mesurables le sont, partiellement (voir limites).

## 4. Résultat du run complet
- `./gradlew :app:testDebugUnitTest --offline` : **BUILD SUCCESSFUL in 13m 23s**, **702 tests, 0 échec, 0 erreur, 0 ignoré** (102 suites XML ; v0.29 : 678 tests / 97 suites ; +24 tests / +5 suites).
- Nouveaux tests : `V030StageTest` 8/8, `V030IntelligenceTest` 10/10, `V030StabilityTest` 2/2, `V030AbComparisonTest` 1/1 (65,7 s), `V030BenchQcTest` 3/3.
- **Incident corrigé pendant la validation** : le premier run complet a échoué sur `V029StabilityTest.beforeAfterStabilityOnStressAndRealItems` (ligne 103, corrélation voix/basses v0.29) parce que le nouveau limiteur prédictif s'appliquait aussi au chemin v0.29. Correction : `Limiter.predictiveAttack` désactivé par défaut, activé par `EngineCore` uniquement quand `MusicSpatialStageV030` est actif ; les chemins v0.25–v0.29 gardent leur limiteur historique. Sous-ensemble V029Stability + V030Stage + DynamicsSpace 22/22 vert, puis run complet 702/702 vert. Les CSV/WAV v0.30 ont été régénérés par ce run final ; les valeurs publiées correspondent à ce run.
