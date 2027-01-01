# Prélecture des sources externes & préanalyse V0.35

Deux mécanismes **distincts** sont conservés et améliorés :

1. **Prélecture (lookahead) des sources externes** : buffer circulaire à retard fixe qui rejoue
   les échantillons **déjà capturés** (YouTube/Musicolet/capture interne) pendant que
   l'analyseur étudie les échantillons encore en avance sur la sortie. Aucune prédiction de
   samples futurs non capturés n'est revendiquée.
2. **Préanalyse hors ligne des fichiers locaux** (WAV/MP3/M4A) : le morceau entier est analysé
   en arrière-plan, timeline + Spatial Score mis en cache ; aucune latence ajoutée à la lecture.

## 1. Buffer circulaire V0.35 (`LookaheadBufferV035`)

- Retard fixe exact D échantillons : OFF (0), 0,5 s, 1 s, 2 s, 3 s ; **1,0 s recommandé**
  (`LookaheadProfileV035.RECOMMENDED = S1`).
- Anneaux L/R en `FloatArray` de capacité `nextPow2(3 s × fréquence + 2 blocs + 64)` :
  **2 097 152 octets (2 MiB)** à 48 kHz, alloués une fois, aucune allocation dans `pushAndPull`.
- OFF = **passthrough bit-exact** ; D > 0 : les D premiers échantillons sont du silence
  (pré-roll), puis sortie = entrée retardée de D.
- La latence réelle est D échantillons ; l'analyseur « futur » (`FutureFeatureAnalyzerV035`)
  reçoit les échantillons capturés qui sont en avance sur la sortie.
- Thread audio : aucun verrou, aucune I/O, aucune allocation ; seul le contrôleur construit
  les cues immuables (`LookaheadCueV035`).

## 2. Sources, restrictions Android

- La prélecture ne s'applique qu'aux sources **réellement capturées** par le chemin interne
  de l'application (`CaptureController`) : `trackId == null` et lecture en cours.
- Les sources non capturables (DRM, sorties protégées, applications bloquant la capture)
  restent en **temps réel uniquement** : aucun contournement de protection n'est fait.
- Aucun accès réseau n'est nécessaire ; la capture et l'analyse sont locales et hors ligne.
- Limite de retard : 3 s maximum (taille du buffer et mémoire).

## 3. Raccordement réel dans `EngineHub` (V0.35)

- `EngineCore` possède un buffer et un analyseur V0.35 dédiés
  (`setLookaheadV035`, `lookaheadFallbackV035`, `lookaheadRearmV035`, `flushLookaheadV035`,
  `lookaheadStatsV035`, `lookaheadCueV035`). `EngineHub` pilote désormais ces méthodes V0.35
  (le chemin V0.34 reste compilé pour l'A/B).
- **Choix du profil** : `EngineHub.setLookaheadProfileV035(p)` (temp réel / 0,5 / 1 / 2 / 3 s) ;
  pour une source externe, le profil demandé = réglage utilisateur, sinon OFF.
- **Changement de piste** : `flushLookaheadV035()`, buffer vidé, réarmement demandé, état
  d'anticipation du directeur remis à zéro (`SmartEngine.seekResetV035()`), cue poussée = null
  tant que le buffer n'est pas réarmé.
- **Seek local** (saut de position > 2,5 s) : `flushLookaheadV035()`, réarmement, remise à zéro
  des rampes d'anticipation (aucune commande `DROP`/`EXPAND` obsolète rejouée).
- **Changement de route/périphérique** (écouteurs → haut-parleur, Bluetooth…) :
  `flushLookaheadV035()` + `lookaheadRearmV035()` + `seekResetV035()` : les échantillons de
  l'ancienne route ne sont jamais rejoués.
- **Repli automatique temps réel** (`LookaheadAutoFallbackV035`, politique pure testée JVM) :
  - déclenchement : source externe, profil > 0, buffer chaud (`pulled > D + 2 s`) et
    `underrunBlocks` augmente de plus de 2 blocs (instabilité de capture) ;
  - action `FALLBACK` : `engine.lookaheadFallbackV035()` → le buffer passe en **repli temps
    réel bit-exact** (`state = "repli temps réel"`, `effectiveDelaySamples = 0`), sans coupure
    audio ; la cue de flux n'est plus poussée (`smart.lookaheadStreamV035 = null`) et les
    rampes d'anticipation sont remises à zéro ;
  - action `REARM` : après **12 s** de lecture sans nouvelle instabilité
    (`cooldownMs = 12 000`), `flushLookaheadV035()` + `lookaheadRearmV035()` : le buffer se
    réamorce (silence de pré-roll D) puis redevient `actif` ; un nouvel épisode d'instabilité
    peut redéclencher le repli ;
  - source locale ou profil OFF : la politique se réinitialise (`fallbackActive = false`).
- La télémétrie `LookaheadStatsV035` reste disponible (état, retard effectif, latence réelle,
  futur bufferisé en ms, underruns, overflows, blocs de warm-up, flushs, mémoire).

## 4. Interface discrète (écran SMART existant, aucune nouvelle page)

Une carte « Prélecture & préanalyse » est ajoutée en tête de l'écran SMART, sous le panneau
SMART IMMERSIVE 2.0 :

- **État prélecture** : inactive (source locale) / amorçage (retard prévu) / active (retard
  effectif en ms + profil + « analyse anticipée disponible » ou « pas d'événement anticipé
  fiable ») / repli automatique temps réel / temps réel uniquement (0 ms).
- **État préanalyse** : statut texte, progression %, terminée (cache ou calcul + durée,
  codec, événements), échec (codec non pris en charge nommé) → analyse temps réel.
- **Réglage** : cinq boutons compacts 0 / 0,5 / 1 / 2 / 3 s (profil persisté en mémoire de
  session ; 1 s par défaut).
- Textes produits par `lookaheadUiText(LookaheadUiStateV035)` — fonction pure testée
  (`V035CoreTest.lookaheadUiTextCoversAllStates` couvre tous les états).
- Alimentation : `EngineHub.lookaheadUiStateV035()` interroge la télémétrie du buffer, l'état
  de la piste courante, la cue de flux et l'état de préanalyse ; rafraîchissement 700 ms dans
  l'écran.

## 5. Tests exécutés (JVM)

| Test | Ce qui est vérifié | Résultat |
|---|---|---|
| `V035CoreTest.automaticRealtimeFallbackAndRearmPolicy` | source locale/OFF → aucune action ; warm-up non terminé ignoré ; seuil > +2 underruns ; FALLBACK ; maintien pendant le cooldown ; pas de REARM en pause ; REARM après 12 s en lecture ; nouvel épisode possible ; reset sur OFF | **passe** |
| `V035CoreTest.lookaheadBufferV035FallbackIsBitExactAndRearms` | buffer 1 s actif (48 000 éch.), repli temps réel bit-exact (état, retard 0, sortie = entrée), réarmement → actif, flush → temps réel, réarmement après flush, mémoire < 4 Mo | **passe** |
| `V035CoreTest.lookaheadUiTextCoversAllStates` | tous les libellés d'état (actif, anticipation, temps réel, repli auto, amorçage, préanalyse terminée/en cours/aucune) | **passe** |
| `V034LookaheadTest` (conservé) | buffer OFF bit-exact, retard exact D, profils 0,5/1/2/3 s, underruns, analyseur de futur DROP/BUILD, timeline→directeur | **passe** (suite existante) |

## 6. Limites et non-vérifié

- **Pas de test sur appareil** : la capture externe réelle (MediaProjection) et le chemin
  AudioTrack ne sont pas exercés ici ; les tests couvrent le buffer, la politique de repli,
  l'UI et le directeur.
- La détection de seek repose sur un saut de `positionMs` > 2,5 s ; un seek plus petit n'est
  pas distingué d'une lecture normale (limite inchangée).
- Les sources DRM ou non capturables restent en temps réel uniquement (limite Android).
- Le repli automatique réagit aux underruns de buffer ; une dégradation de capture sans
  underrun (ex. silence soudain) n'est pas détectée comme instabilité.
- Aucune écoute humaine n'a été réalisée pour juger l'apport perceptif de l'anticipation.
