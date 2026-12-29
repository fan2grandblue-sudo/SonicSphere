# Détection des événements musicaux et contexte — v0.24

**Objet :** rappeler le rôle du détecteur d'événements (inchangé depuis la v0.23) et ce que la v0.24 ajoute autour : analyse de profil, contexte, refus contextuels, latences mesurées.
**Fichiers :** `core/stage/MusicEventDetectorV023.kt` (inchangé), `core/stage/MusicProfileV024.kt` (analyseur v0.24), `core/stage/CinematicDirectorV024.kt`, `core/smart/SmartEngine.kt`.
**Version :** `0.24.0-alpha01` (versionCode 31) · **Date :** 28 décembre 2026.
**Référence détaillée v0.23 :** [MUSIC_EVENT_DETECTION_V023.md](MUSIC_EVENT_DETECTION_V023.md) (seuils, fenêtres, hystérésis du détecteur).

---

## 1. Ce qui n'a pas changé

Le détecteur `MusicEventDetectorV023` est **inchangé** en v0.24. Il tourne sur le fil de contrôle, à partir des `AnalysisMetrics` existantes, sans horloge ni effet calé sur le temps. Événements produits (`StageEvent`) :

| Événement | Principe (détail dans la doc v0.23) |
|---|---|
| `RISE` | Énergie court terme en hausse sur la référence 3 s, avec flux / brillance ; confirmé après 0,6 s. |
| `DROP` | Saut d'énergie ≥ 4 dB sur la référence 3 s, avec flux / transitoire. |
| `BREAK` | Baisse soutenue ≥ 3,2 dB sous la référence, au-dessus du plancher de silence (un silence numérique n'est pas un break). |
| `RESUME` | Reprise après un break (≥ 2 dB au-dessus du minimum, proche du niveau d'avant break) ou retour après silence. |
| `CUT` | Changement brusque d'énergie ou de spectre entre deux hops, avec pic de flux. |
| `PHRASE_END` | Baisse d'énergie court terme avec nouveauté après une phrase stable. |
| `ACCENT` | Transitoire rythmique isolé sans événement structurel dominant. |
| `TRANSITION` | Changement de section confirmé. |
| `VOICE_IN` / `VOICE_OUT`, `WIDTH_CHANGE`, `SILENCE` | Changements lents de voix, de largeur stéréo, ou silence. |

Chaque détection porte une confiance et une **latence de détection** (`eventLatencyMs`, temps écoulé depuis le début du motif détecté) ; l'incertitude produit `NONE` (le directeur reste alors en `NO_OP`).

## 2. Ce que la v0.24 ajoute

1. **Un événement n'est plus une raison suffisante pour jouer un son.** Il ouvre un emplacement ; le directeur propose des candidats avec une intention (`SoundIntent`), et `SoundSelectorV024` décide selon le **profil musical** et le **contexte** (voix, basses, densité, brillance, calme), le rôle, la répétition et un seuil de compatibilité 0,56. Voir [MUSICAL_COMPATIBILITY_V024.md](MUSICAL_COMPATIBILITY_V024.md).
2. **Analyse de profil locale** (`MusicProfileAnalyzerV024`) : 16 features lissées (EMA 0,055), 8 profils scorés, hystérésis 700 ms, observation 3 ticks ; drapeaux `voice`, `bassHeavy`, `dense`, `bright`, `calm`, `melodicRisk`, énergie.
3. **Refus** : cloches interdites sur profils électroniques / rock ; pas de note mélodique sous voix sur ces profils ; pas de `SUB` / `BASS` / impact lourd en passage chargé en basses ; pas d'impact / riser / glitch en passage calme ; `PHRASE_END` sans cloche générique. Chaque refus produit une raison lisible et incrémente les compteurs.
4. **Gain spatial par cue** : le directeur choisit aussi le `spatialGain` (0–1) ; le plan le transmet à `EngineHub` → `EngineCore.triggerStageCue(..., spatialGain)` → `SpatialStageV024`.
5. **Reprise de la scène et montée prolongée** : le directeur suit l'état de montée (`BUILD`) pour n'ajouter un riser que si la montée est réellement soutenue ; les scènes d'ambiance et les événements partagent les budgets, cooldowns et le repos.
6. **Latences mesurées** : `ab_detections.csv` donne, pour chaque détection de chaque scénario/extrait, `first_seen_ms`, la confiance et `detector_latency_ms` ; `ab_events.csv` donne la latence de déclenchement du cue (`trigger_latency_ms` = écart entre l'échéance planifiée et le déclenchement effectif dans le moteur, un tick de 64 ms max dans le banc). Voir [AB_COMPARISONS_V024.md](AB_COMPARISONS_V024.md).

## 3. Limites

- Le détecteur reste une heuristique DSP : les événements ne sont pas une vérité structurelle de la partition ; un événement manqué ou faux est possible (les scénarios de référence montrent les cas attendus).
- Les seuils du détecteur n'ont pas été retouchés en v0.24 (par choix de stabilité) ; seules les décisions en aval changent.
- Les latences mesurées en JVM hors ligne (ticks de 64 ms, blocs de 256 à 24 kHz) diffèrent du contrôle réel `EngineHub` (~50 ms) ; elles donnent un ordre de grandeur, pas la latence Android.
- Aucune écoute humaine : la pertinence perçue d'un déclenchement n'est pas mesurée.
