# Détection des événements musicaux — Sonic Sphere v0.23.0-alpha01

**Objet :** décrire le fonctionnement réel de `MusicEventDetectorV023` (fenêtres, seuils adaptatifs, hystérésis, confirmation, latence mesurée, confiance) et les résultats mesurés dans le banc A/B.

**Version :** `0.23.0-alpha01` (versionCode 30) · **Date :** 28 décembre 2026.
**Fichier :** `app/src/main/java/com/sonicsphere/core/stage/MusicEventDetectorV023.kt` (fil de contrôle uniquement, déterministe, sans horloge d'effet).
**Nature des données :** mesures **hors temps réel en JVM** (ticks de contrôle 64 ms dans le banc, blocs de 256 échantillons à 24 kHz) ; **aucune écoute réelle, aucun test Pixel 6a / Android 16, aucun test instrumenté ni émulateur**.

## 1. Entrées et état

À chaque tick de contrôle, `update(m: AnalysisMetrics, section, sectionConfidence, nowMs)` reçoit les métriques existantes de `SmartEngine` : `rmsDb`, `spectralFlux`, `highRatio`, `airRatio`, `midRatio`, `sideMidRatio`, `transient`, `percussiveness`, `onsetRateHz`, `voiceScore`, `silenceMs`, `clipping`, `peak`, `valid`.

- **Anneau d'historique** : 128 échantillons `Sample(t, rms, flux, high, side, voice)` (≈ 6,4 s à 50 ms, ≈ 8,2 s à 64 ms).
- **Validité** : `silence = silenceMs ≥ 1500 ms || rmsDb < −55 dBFS` ; `clipping = m.clipping || peak ≥ 0.999` ; `valid = m.valid && !silence && !clipping`.
- **Signal invalide** : tous les états internes sont remis à zéro (montée, break, cut armé, blocages, `firstValidMs`). Un `SILENCE` est émis **une fois** au passage au silence musical (`confiance 0,95`, latence 120 ms, raison « Silence musical ou pause : le moteur s'arrête (aucun ajout, aucune texture) ») ; un signal saturé donne « Signal saturé : aucune décision ». Aucun événement n'est émis sur un signal invalide.
- **Un seul événement par tick**, par ordre de priorité : `DROP` → `BREAK` / `RESUME` → `CUT` → `RISE` → `PHRASE_END` → `ACCENT` → `TRANSITION` → `VOICE_IN` / `VOICE_OUT` → `WIDTH_CHANGE`.
- Chaque événement porte : `eventSerial` (incrémenté), `eventConfidence` (0–1, bornée), `eventAtMs` (= `nowMs` d'émission), `eventLatencyMs`, `eventReason` (texte lisible : valeurs mesurées, seuils franchis). Le libellé du dernier événement est **conservé 3 s** pour le diagnostic, puis repasse à `NONE` (le `eventSerial` ne change pas).
- **Warm-up** (ancienneté `historyMs = nowMs − firstValidMs`) : aucun verdict structurel avant **2 000 ms** pour DROP et BREAK, **1 200 ms** pour CUT (armement et confirmation), **900 ms** pour RISE.

## 2. Fenêtres et indices

| Indice | Définition codée |
|---|---|
| `shortDb` | moyenne RMS des échantillons de 0 à 420 ms |
| `midDb` | moyenne RMS de 420 à 1 200 ms |
| `base3` | moyenne RMS de 1 000 à 3 200 ms |
| `baseDb` | `max(base3, midDb × 0,35 + base3 × 0,65)` — seuil adaptatif au niveau du morceau |
| `fluxAvg` | moyenne du flux spectral sur 3 000 ms |
| `fluxRatio` | `flux / max(fluxAvg, 0,012)` — seuil adaptatif au flux propre du morceau |
| `deltaInstant` | `rmsDb(t) − rmsDb(t−1)` (variation d'un hop) |
| `deltaShort` | `shortDb − baseDb` |
| `stepDb` | `shortDb − midDb` (marche tenue : les 0,4 s dernières contre les 0,4–1,2 s précédentes ; un coup de batterie isolé ne déplace presque pas `stepDb`) |
| `cutAbruptNow` | `(abs(deltaInstant) ≥ 4 dB && (transient || fluxRatio ≥ 1,35))` ou `(fluxRatio ≥ 2,5 && abs(deltaInstant) ≥ 2 dB)` ou `(abs(highRatio − highRatio_précédent) ≥ 0,14 && fluxRatio ≥ 1,8 && abs(deltaInstant) ≥ 1,5 dB)`, avec `rmsDb > −42 dBFS` |
| `risingNow` | `shortDb > baseDb + 0,8` **et** `shortDb − midDb > 0,25` **et** `(fluxRatio > 1,02 || highRatio > highAvg + 0,008)` **et** `rmsDb > −40 dBFS` |

## 3. Les événements

### 3.1 DROP (drop / climax)

- **Candidats** : `dropJump = rmsDb − baseDb`.
  - `dropByJump` : `dropJump ≥ 4 dB` **et** `stepDb ≥ 2,5 dB` **et** (`transient` ou `fluxRatio ≥ 1,7` ou `nearRise`) ;
  - `dropByBurst` : `deltaInstant ≥ 4,5 dB` **et** `stepDb ≥ 2,5 dB` **et** `fluxRatio ≥ 1,8` **et** plus de 300 ms après un CUT.
- **Contexte** : `nearRise = riseActive || riseConfirmed || now − dernier RISE < 6 000 ms` ; accepté si `(dropByJump || dropByBurst)` **et** `(nearRise || dropJump ≥ 5,5 dB)` **et** `!inBreak`.
- **Garde-fous** : cooldown 1 400 ms depuis le dernier DROP ; `historyMs ≥ 2 000 ms` ; `now ≥ dropBlockedUntilMs` (blocage 2 500 ms après un DROP, 1 500 ms après BREAK/RESUME, 600 ms après CUT, 400 ms après RISE) ; déclenchement d'un « drop » non soutenu impossible car `stepDb ≥ 2,5 dB` exige une marche tenue (un crescendo lent sous une roulement de caisse claire n'est pas un drop).
- **Confiance** : `0,50 + 0,06 × dropJump + 0,10 × (fluxRatio − 1) + 0,12 si nearRise`.
- **Latence** : `nowMs − dropOnsetMs` (premier hop où `deltaInstant ≥ 4 dB` avec transitoire ou flux ≥ 1,7).

### 3.2 BREAK (respiration musicale) et RESUME (reprise)

- **Niveau bas** : `lowLevel = historyMs ≥ 2 000 && baseDb > −38 && shortDb ≤ baseDb − 3,2 && shortDb > −50` (un silence numérique, une pause ou un passage très bas ne sont **pas** un break).
- **Entrée** (candidat) : `lowLevel` **et** chute rapide `shortDb − avg(420–840 ms) ≤ −2,0 dB` **et** flux non dominant `spectralFlux < fluxAvg × 1,6` → `breakCandidateAtMs = now`, `breakPreDb = baseDb`, `breakMinDb = shortDb`.
- **Confirmation** : le niveau bas doit **tenir** : `settled = |shortDb − avg(180–340 ms)| ≤ 2,5 dB` et `now − breakCandidateAtMs ≥ 650 ms` → `inBreak = true`, événement `BREAK`. Les 650 ms et le critère de stabilité rejettent les fondus de fin de morceau (le niveau continue de chuter). Si `lowLevel` devient faux avant confirmation, le candidat est abandonné.
- **Confiance BREAK** : `0,45 + 0,05 × (breakPreDb − shortDb) + 0,08 × (1 − énergie)` ; **latence** = `now − breakCandidateAtMs`.
- **RESUME** : tant que `inBreak`, `breakMinDb` suit le creux ; `recovered = shortDb ≥ breakPreDb − 2,2 && shortDb − breakMinDb ≥ 2,0` → `inBreak = false`, événement `RESUME`. Sortie sans événement si le break dure > 25 s.
- **Confiance RESUME** : `0,45 + 0,06 × (shortDb − breakMinDb) + 0,10 × clamp(fluxRatio − 1)` ; **latence** = temps depuis le hop précédent (≈ 1 hop).

### 3.3 CUT (rupture brutale)

- **Armement** : `cutAbruptNow` (voir §2) **et** `!cutArmed` **et** `historyMs ≥ 1 200 ms` **et** `now ≥ cutArmBlockedUntilMs` → `cutArmed = true`, `cutOnsetMs` = horodatage du hop précédent. Un pic isolé (coup de batterie) arme mais ne confirme pas.
- **Confirmation** : `cutCooldownOk` (`now − lastCutAtMs ≥ 160 ms`), `historyMs ≥ 1 200`, `now ≥ cutBlockedUntilMs`, `cutArmed`, `!fallingIntoBreak` (`stepDb ≤ −2,5 && shortDb ≤ baseDb − 3,2 && shortDb > −50 && baseDb > −38` : une chute vers un break n'est pas un cut), `!inBreak`, `abs(stepDb) ≥ 2,5 dB`, `now − cutOnsetMs ∈ 0..1 000 ms`, plus de 300 ms après un DROP, `rmsDb > −42 dBFS`.
- **Après un CUT** : `lastCutAtMs = now`, `cutArmBlockedUntilMs = now + 600 ms` (le nouveau niveau doit se stabiliser avant qu'un nouveau saut puisse armer), `dropBlockedUntilMs = now + 600 ms`, `cutBlockedUntilMs = now + 1 000 ms` (tout autre événement décidé bloque les cuts 1 s).
- **Confiance** : `0,36 + 0,06 × |stepDb| + 0,10 × clamp(fluxRatio − 1,2)` ; **latence** = `now − cutOnsetMs` (de l'ordre de 130–260 ms dans le banc).
- L'armement expire au bout de 1 000 ms sans confirmation ; tout événement décidé consomme l'armement.

### 3.4 RISE (montée)

- `risingNow` (voir §2) depuis `riseFor ≥ 600 ms` (état `riseActive` depuis `risingStartMs` ; abandonné si `shortDb < baseDb + 0,2`), `!inBreak`, `!riseConfirmed`, `historyMs ≥ 900 ms`, et délais : dernier RISE ≥ 3 000 ms, dernier CUT ≥ 350 ms, dernier DROP ≥ 4 000 ms, dernière RESUME ≥ 3 000 ms, dernier BREAK ≥ 2 000 ms.
- **Confiance** : `0,38 + 0,07 × deltaShort + 0,08 × (fluxRatio − 1) + 0,08 × riseFor / 600` ; **latence** = `riseFor` (durée de la tendance soutenue requise avant confirmation, ≈ 600–1 000 ms mesurés).
- `DetectorSnapshot.rising`, `risingForMs`, `risingStartMs` alimentent le directeur (relance de la montée : riser / ondes harmoniques).

### 3.5 PHRASE_END, ACCENT, TRANSITION, VOIX et LARGEUR

| Événement | Conditions codées | Confiance | Latence |
|---|---|---|---|
| **PHRASE_END** | aucun autre candidat ; `!risingNow`, `!inBreak`, `!cutArmed`, `deltaInstant > −2,6 dB`, ≥ 3 500 ms depuis le dernier PHRASE_END, ≥ 2 200 ms depuis le dernier événement, `baseDb − shortDb ≥ 1,4 dB`, `shortDb > −46 dBFS`, `fluxRatio ≥ 0,90`, `rmsDb ≤ midDb − 0,4 dB` | `0,34 + 0,06 × (baseDb − shortDb) + 0,06 × clamp(fluxRatio − 0,9)` | hop précédent |
| **ACCENT** | aucun autre candidat ; `transient`, `!risingNow`, `!inBreak`, `!cutArmed`, `rmsDb > −34 dBFS`, `percussiveness ≤ 0,50` (une rythmique dense est la musique, pas un accent), `onsetRateHz ≤ 2,5 Hz`, ≥ 900 ms depuis le dernier ACCENT, ≥ 220 ms depuis le dernier CUT | `0,32 + 0,25 × percussiveness + 0,12 × clamp(fluxRatio − 1)` | `tickHintMs` (50 ms) |
| **TRANSITION** | section utilisable (non vide, ≠ `UNKNOWN`, confiance ≥ 0,35) différente de la précédente (qui doit être valide), aucun autre candidat, ≥ 1 500 ms depuis la dernière TRANSITION | `0,40 + 0,35 × confiance de section` | `tickHintMs` |
| **VOICE_IN** | voix lissée (`voiceSmoothed += (voice − voiceSmoothed) × 0,25`) au-dessus de **0,44** pendant ≥ 450 ms (hystérésis : retour sous **0,30** pour sortir) ; aucun autre candidat ; ≥ 1 200 ms depuis le dernier VOICE_IN et ≥ 800 ms après un PHRASE_END | 0,40 | `tickHintMs` |
| **VOICE_OUT** | voix lissée sous 0,30 pendant ≥ 700 ms ; aucun autre candidat | 0,40 | `tickHintMs` |
| **WIDTH_CHANGE** | aucun autre candidat ; `recentSide = avg(side, 0–420 ms)`, `oldSide = avg(side, 700–2 600 ms)`, `abs(recentSide − oldSide) ≥ 0,11` ; ≥ 1 800 ms depuis le dernier WIDTH_CHANGE, ≥ 900 ms depuis le dernier événement | `0,30 + 0,5 × abs(delta)` | 420 ms |

## 4. Hystérésis, seuils adaptatifs, confiance, latence

- **Seuils adaptatifs** : `baseDb` (niveau du morceau sur 3,2 s, mixé avec `midDb`), `fluxAvg` (flux propre du morceau sur 3 s), `highAvg` (1,5 s), `fluxRatio`, `dropJump`, `deltaShort`, `stepDb` : les décisions sont relatives au morceau, pas à des niveaux absolus (sauf planchers de protection : `rmsDb > −42 dBFS` pour CUT, `> −40` pour la montée, `> −34` pour ACCENT, `shortDb > −50` pour BREAK, `baseDb > −38` pour BREAK).
- **Hystérésis / confirmation** : montée soutenue 600 ms ; break : chute rapide + 650 ms de niveau bas stabilisé ; cut : armement puis confirmation d'une marche tenue `|stepDb| ≥ 2,5 dB` dans la fenêtre 1 000 ms ; drop : `stepDb ≥ 2,5 dB` et cooldown 1,4 s ; voix : seuils 0,44 / 0,30 et durées 450 / 700 ms ; délais croisés entre événements (§3).
- **Confiance** : chaque événement porte une confiance bornée 0–1, fonction des marges mesurées (sauts en dB, flux, stabilité, confiance de section). Le directeur l'utilise pour moduler les gains (`0,80 + 0,20 × confiance d'analyse`) et l'affiche dans le diagnostic.
- **Latence mesurée** : `eventLatencyMs` = temps écoulé entre le début de l'observation (premier hop du saut, début du candidat break, début de la tendance de montée…) et l'émission de l'événement. C'est une latence **de détection** (fenêtres d'analyse), pas une latence audio de sortie.
- **Incertitude** : aucun événement si le signal est invalide, silencieux, saturé, ou si les conditions ne sont pas tenues ; le directeur reste alors en NO_OP.
- **Limite honnête** : ce sont des heuristiques DSP explicites avec confiance, pas une vérité structurelle (pas de ML, pas de modèle). Elles peuvent se tromper sur des morceaux réels (voir §5).

## 5. Mesures dans le banc

Fichiers : [`ab_summary.csv`](measurements/v023/ab_summary.csv) (colonnes `events_detected`, `truth_match`) et [`ab_events.csv`](measurements/v023/ab_events.csv) (une ligne par cue déclenchée : événement porté, confiance, `detector_latency_ms`, horodatages). Scénarios à vérité terrain (ticks 64 ms, 24 kHz) :

| Scénario | Événements détectés (heure) | Résultat vérité terrain |
|---|---|---|
| `build_drop` (16 s : montée 2→10 s, drop à 10,0 s) | Accent@2,24 ; **RISE@4,16** (conf 0,86, latence 1 024 ms) ; Transition@7,74 ; **DROP@10,24** (conf 1,00, latence 128 ms) ; Transition@11,20 | RISE ☑ (cue à 4,16 s) ; DROP ☑ (cue à 10,24 s, +240 ms) — CINEMATIC et DREAMSCAPE |
| `break_resume` (18 s : break 8,5→14 s, reprise à 14,0 s) | **CUT@2,18** (conf 0,62, lat 128 ms) ; **RISE@2,75** (conf 1,00, lat 640 ms) ; Transition@5,57 ; **BREAK@9,41** (conf 0,93, lat 704 ms) ; Transition@9,60 ; **RESUME@14,46** (conf 1,00, lat 64 ms) ; Accent@15,68 ; Transition@15,81 | BREAK ☑ (+908 ms) ; RESUME ☑ (+464 ms) — CINEMATIC et DREAMSCAPE |
| `cuts` (12 s : 8 blocs de 1,5 s, 7 frontières à 1,5–10,5 s) | Entrée de voix@1,28 ; **CUT@3,26** (conf 0,61, lat 192 ms) ; puis CUT à 4,74 (0,63 / 192 ms), 6,34 (0,55 / 256 ms), 7,81 (0,63 / 192 ms), 9,34 (0,54 / 256 ms), 10,75 (0,62 / 128 ms) | **CINEMATIC : 6 / 7** frontières retrouvées (la frontière à 1,5 s tombe dans le warm-up) ; **DREAMSCAPE : 5 / 7** (4,74 / 6,34 / 7,81 / 9,34 / 10,75 s) |
| `calm` (16 s de piano/pad calme) | Silence/pause@0,19 ; Entrée de voix@1,60 ; Accent@2,37 ; Sortie de voix@4,16 ; Fin de phrase@9,66 | Aucun DROP / RISE / CUT / BREAK : CINEMATIC 0 cue (NO_OP 100 %) ; DREAMSCAPE 1 scène d'ambiance « Pierre dans l'eau calme » |

Gabarit des textes de raison (le code y injecte les valeurs mesurées à l'exécution) : « Saut d'énergie brutal <dropJump> dB au-dessus de la base 3 s, tenu (+<stepDb> dB), flux ×<fluxRatio>[, après une montée confirmée] » ; « Baisse soutenue de <écart> dB sous la base (niveau <shortDb> dBFS) : respiration musicale, pas un silence numérique » ; « Rupture brutale confirmée : +<stepDb> dB tenus entre deux hops, flux ×<fluxRatio> » ; « Montée confirmée : +<deltaShort> dB au-dessus de la base, flux ×<fluxRatio>, tendance soutenue depuis <riseFor> s ».

Sur les 8 extraits réels de 12 s, `ab_events.csv` contient 130 lignes de cues : 37 CINEMATIC, 56 DREAMSCAPE et 37 en configuration combinée (1 à 10 cues par extrait en CINEMATIC, 4 à 12 en DREAMSCAPE, 0 cue refusée). Sur l'extrait `calm_piano`, le détecteur relève RISE, DROP, CUT et TRANSITION et CINEMATIC programme 6 cues (bus 22,2 % de l'énergie) : c'est une **limite connue** des seuils sur un morceau doux réel, à écouter et à affiner ; le scénario `calm` contrôlé, lui, ne déclenche aucun cue CINEMATIC.

## 6. Limites et vérifications

- **Vérifié en unitaire** (`V023StageTest.detectorMeasuresLatencyConfirmsEventsAndIgnoresSteadyMusic`) : musique stable sans faux DROP / CUT / BREAK ; DROP mesuré sur le hop de changement (latence 0–150 ms, confiance ≥ 0,5) ; un creux de 2 dB n'est pas un break ; BREAK confirmé avec latence ≤ 800 ms ; RESUME après break.
- **Vérifié dans le banc** : latences de mise en scène et couverture de la vérité terrain (tableau §5) ; cohérence entre l'événement stocké avec chaque cue et l'événement détecté.
- **Mesures JVM hors temps réel uniquement** (24 kHz, ticks 64 ms) ; **aucune écoute réelle, aucun test Pixel 6a / Android 16, aucun test instrumenté ni émulateur**.
- Les latences du tableau (128–1 024 ms pour le détecteur ; +240 ms pour le DROP, +908 ms pour le BREAK, +464 ms pour la RESUME, +144 à +344 ms pour les CUT) dépendent de la taille des fenêtres (0,42 / 0,42–1,2 / 1–3,2 s) et du tick de contrôle ; elles sont à confronter à l'écoute (voir [TEST_PROTOCOL_V023.md](TEST_PROTOCOL_V023.md)).
- La latence de déclenchement des cues dépend aussi de la file `EngineHub` (triée par `atMs`, délai mesuré 0–62 ms) : voir [SPATIAL_ENGINE_INTEGRATION_V023.md](SPATIAL_ENGINE_INTEGRATION_V023.md) §4.

## 7. Documents liés

[SMART_CINEMATIC_DIRECTOR_V023.md](SMART_CINEMATIC_DIRECTOR_V023.md) · [SPATIAL_ENGINE_INTEGRATION_V023.md](SPATIAL_ENGINE_INTEGRATION_V023.md) · [AB_COMPARISONS_V023.md](AB_COMPARISONS_V023.md) · [TEST_REPORT_V023.md](TEST_REPORT_V023.md) · [docs/measurements/v023/README.md](measurements/v023/README.md)
