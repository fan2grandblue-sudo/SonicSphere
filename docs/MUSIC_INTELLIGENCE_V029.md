# Intelligence musicale v0.29 — architecture à 3 niveaux

Code : `app/src/main/java/com/sonicsphere/core/stage/MusicIntelligenceV029.kt` (618 lignes). Tests : `V029IntelligenceTest` (5 tests). **Niveau A seul est actif** ; B et C sont documentés et bornés, non embarqués/activés.

## 1. Vue d'ensemble

| Niveau | Rôle | État v0.29 | Coût | Réseau |
|---|---|---|---|---|
| **A — temps réel** | Écouter le flux audio qui joue (blocs de 256 à 48 kHz), produire un état musical stable et guider le directeur | **Actif**, embarqué, 0 allocation par bloc dans l'analyse (tampons préalloués) | ≈ quelques µs par bloc (inclus dans la mesure de performance : 34,6–37,3× temps réel chaîne complète) | Non |
| **B — open source hors ligne** | Analyser le morceau **avant** lecture (structure, sections, énergie, instruments) avec un modèle | **Audit seul** ([OPEN_SOURCE_MUSIC_AI_V029.md](OPEN_SOURCE_MUSIC_AI_V029.md)) ; aucun modèle intégré ; `SpatialScoreAnalyzerV029.analyzeOffline` existe et utilise le niveau A hors ligne | — | Non |
| **C — enrichissement Internet** | Ajouter des indices de sections issus de sources fiables (p. ex. analyse externe d'un morceau identifié avec certitude) | **Politique + tests seulement**, aucun appel réseau dans le code | — | Non (désactivé) |

## 2. Niveau A — `MusicAnalysisEngineV029` (temps réel)

### 2.1 Entrées et mesures

À chaque bloc (48 kHz, 256 échantillons ≈ 5,3 ms) : RMS court (≈ 0,4 s) et long (≈ 8 s), enveloppe, bandes basse (20–180 Hz), corps (180 Hz–1,4 kHz), aigu (1,4 kHz+), **indice de voix** (bande 300–3400 Hz + modulation), densité spectrale (flux/platitude), tendance d'énergie `eTrend` (dB/s sur ≈ 1,4 s), `trendRise` (différence de tendance entre maintenant et il y a 1,4–2,4 s), détection de silence (< −68 dBFS pendant 600 ms).

États produits (`MusicStateV029`) : `usable`, `rmsShort`, `rmsLong`, `energy`, `density`, `voice`, `tension`, `eTrend`, `snapshot` (BREAK/DROP/…), `section`, `sectionProbability`, `transition`, `transitionConfidence`.

### 2.2 Classifieur de sections (heuristique, softmax T = 0,18)

Sept sections : `INTRO`, `VERSE`, `BUILD`, `CHORUS`, `BREAK`, `DROP`, `CLIMAX`, plus `INSTRUMENTAL`, `UNKNOWN`, `SILENCE`. Scores réglés :

- `INTRO` : décroît avec le temps (14 s) et exige énergie/densité basses ;
- `VERSE` : cible énergie ≈ 0,55 ;
- `CHORUS` : énergie + densité + voix ;
- `BREAK` : `0,62·(…) + 0,20·(1 − D) + 0,10·(1 − V) + 0,40` si le snapshot est en break ;
- `BUILD` : autorisé si `rmsShort < −12 dBFS` ou moins de 12 s écoulées ;
- `CLIMAX` : seulement si `rmsShort > maxRmsLong − 1,2 dB` **et** `rmsShort > −12 dBFS` ;
- probabilité = softmax(T = 0,18), **hystérésis** : changement de section après **1,2 s** (DROP 0,25 s, BREAK 0,3 s), donc pas de clignotement.

Transitions (`MusicTransitionV029`) : `VOICE_IN`, `DROP`, `BREAK`, `RELEASE`, `BUILD_UP`, `CLIMAX_ENTRY`, `LAYER_CHANGE`, `NONE`. `BUILD_UP` exige `buildScore > 0,50 && eTrend > 1,2 && trendRise > 0,25` ; `RELEASE` exige `eTrend < −3,2 && releaseScore > 0,50` ; maintien 0,7 s.

### 2.3 Résultats mesurés

**Morceau synthétique `structured_track` (36 s, structure connue : intro calme 0–6 s, couplet avec voix 6–14 s, montée 14–18 s, refrain 18–26 s, break 26–30 s, reprise 30–36 s)** — rendu en DREAMSCAPE :

- intro 2,5–5,8 s reconnue `INTRO`/`INSTRUMENTAL`/`BREAK` ≥ 85 % ; refrain 20,5–25,5 s `CHORUS`/`DROP`/`CLIMAX` ≥ 80 % ; break 29,5–32 s `BREAK`/`INSTRUMENTAL` ≥ 55 % (break reconnu avec ~2 s de retard) ;
- transition `VOICE_IN`/`DROP`/`LAYER_CHANGE` entre 6,2 et 9,0 s ; `BREAK`/`RELEASE` entre 26,0 et 29,6 s ;
- **7 changements de section** en 36 s (≤ 9), **9 onsets de transition** (≤ 12), transition la plus courte ≥ 3 ticks (192 ms), ≥ 3 libellés de section distincts.

**Extraits réels (8 s)** : `electronic_dense` et `calm_piano` : `usable` ≥ 97 %, `UNKNOWN` ≤ 15 % après 2,5 s, ≤ 6 changements de section, ≤ 8 onsets de transition.

**Banc A/B (10 matériaux × 12 s, 3 styles)** : `usable_pct` ≥ 99,5 % partout ; 4,3 changements de section et 5,0 onsets de transition en moyenne (mêmes valeurs pour les 3 styles : l'analyse est commune, seul le directeur diffère).

### 2.4 Limites du niveau A

- Heuristique : pas de modèle appris, pas de reconnaissance d'instruments ni de genre ; les libellés `VERSE`/`BUILD` sont approximatifs ; certaines transitions arrivent en retard (~2 s sur le break du morceau synthétique) ;
- validé sur 1 morceau synthétique à structure connue + 2 extraits réels de 8 s + 10 matériaux du banc — **pas** sur des chansons commerciales ;
- aucun test d'écoute : on ne sait pas si les gestes déclenchés par ces sections « tombent juste » musicalement.

## 3. Niveau B — open source hors ligne

Audit complet : [OPEN_SOURCE_MUSIC_AI_V029.md](OPEN_SOURCE_MUSIC_AI_V029.md). Conclusions :

- **Aucun modèle n'est intégré** dans la v0.29 : les candidats sérieux pour la structure (All-In-One, Essentia EffNet/MSD-MusiCNN, Beat This!) sont soit **non commerciaux** (CC BY-NC-SA, à vérifier), soit trop lourds pour un téléphone en temps réel, soit sans portage Android éprouvé ;
- seuls candidats légers et permissifs : **Silero VAD** (MIT, détection de voix) et **basic-pitch** (Apache-2.0, transcription de notes) — utiles mais partiels (pas de structure) ;
- **pas de bibliothèque de détection de « drop »** : la littérature utilise la nouveauté de Foote / auto-similarité (librosa, ISC, hors ligne) ;
- **décision** : garder le niveau A comme cœur ; B reste une piste documentée (pré-analyse hors ligne sur l'appareil ou sur PC, résultats importés dans un **Spatial Score**), à n'activer que si licence + taille + qualité sont vérifiées.

## 4. Niveau C — enrichissement Internet : règles strictes

`ExternalKnowledgePolicyV029` (aucune I/O) formalise les règles de la mission. **Non activé** : aucune requête réseau, aucun client HTTP dans le code v0.29.

| Règle de la mission | Traduction dans le code | Test |
|---|---|---|
| Jamais de recherche continue | Pas de recherche déclenchée par le moteur ; une entrée est fournie **a priori** (pré-analyse) et mise en cache ; `MIN_MATCH_CONFIDENCE = 0,90` : si l'identification du morceau est incertaine (< 0,90), l'entrée est **rejetée** | `uncertain track match rejected`, `entry match < 0.90 rejected` |
| Ne jamais bloquer l'audio | L'audio n'attend jamais de réponse : la politique est une fonction pure évaluée sur des données déjà présentes ; pas de réseau sur le thread audio | (par construction : aucun appel réseau) |
| Sources fiables avec provenance et confiance | `source` et `url` non vides obligatoires, `confidence ≥ 0,70` (seuil de `accept`), date `retrievedAtMs ≤ 30 jours` | `no source rejected`, `no URL rejected`, `stale entry rejected (> 30 j)`, `low confidence rejected` |
| Pas d'interprétation fantaisiste | Seuls des indices de sections typés (`ExternalSectionHintV029(label, atMs, confidence, source)`) sont acceptés ; le biais maximal est plafonné à **0,10** (`MAX_BIAS`) et ne touche que `dropAnticipation` (indice d'anticipation), jamais une règle spatiale | `bounded bias ≤ 0.10`, `bias is an anticipation index, never a spatial rule` |
| Ne jamais contredire l'audio | `conflictsWithAudio(entry, audio)` : si la section affirmée par la source diffère de la section audio certaine (`sectionProbability` suffisante), l'entrée est en conflit → **aucun biais** ; `bias()` refuse aussi si l'audio est sûr, si l'indice est incertain (< 0,60) ou si l'audio n'est pas exploitable | `contradiction detected`, `certain audio wins: no bias`, `uncertain hint ignored`, `audio unavailable: hint ignored` |
| Jamais une règle rigide | Le biais n'est appliqué que si l'audio est **incertain** et que l'indice est **contraire de faible ampleur** ; il est borné à 0,10 ; il ne modifie que l'anticipation d'une transition | `bounded anticipation accepted when audio is unsure` |
| 100 % hors ligne possible | Toutes les fonctions sont pures et facultatives ; sans entrée, le comportement est identique | 5 tests |

## 5. Analyse hybride (niveau A + B + C)

Cible architecturale (documentée, pas encore active pour B/C) :

1. **Hors ligne (B)** : `SpatialScoreAnalyzerV029.analyzeOffline(l, r, sr, trackKey)` produit un `SpatialScore` (sections, transitions, énergie, provenance `preanalysis`, confiance) → stocké en texte `SSSCORE 1` (checksum).
2. **Avant lecture** : si un score existe pour le morceau (clé `trackKey`), il est chargé ; s'il est absent ou rejeté (checksum), le niveau A prend le relais sans discontinuité.
3. **Pendant la lecture (A)** : l'audio reste **la référence** ; le score pré-analysé ne peut que confirmer/anticiper (biais borné), jamais contredire une section audio certaine ; le mode C suit les mêmes règles (`conflictsWithAudio`).
4. **Repli** : sans score ni niveau B, fonctionnement actuel (A seul).

Aujourd'hui, seul ce repli (A seul) est branché dans l'application ; le chargement d'un score dans le directeur et l'analyse B ne sont pas implémentés côté application (voir limites).

## 6. Limites

- Niveau B non intégré ; niveau C non activé (aucun test réseau réel, aucune source réelle) ; pas de recherche web fiable pour vérifier les licences des modèles (voir audit).
- Le « score » pré-analysé n'est pas consommé par le directeur dans l'application ; pas d'UI.
- Pas de test sur appareil ; performance de l'analyse non isolée (mesurée avec la chaîne complète).
