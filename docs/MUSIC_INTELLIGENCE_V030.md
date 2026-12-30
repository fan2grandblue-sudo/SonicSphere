# Intelligence musicale v0.30 — architecture et limites

## Séparation des responsabilités
1. **Music Intelligence** (`MusicAnalysisEngineV030`, `MusicIntelligenceV030.kt`) : estime sections,
   transitions, énergie, émotions et présence instrumentale à partir de features DSP. Thread contrôle.
2. **Music Knowledge** (`SpatialScoreV030.kt`, `ExternalKnowledge*`, `CachedKnowledgeProviderV030`) :
   informations documentaires ou score pré-calculé, **facultatifs**, jamais réseau dans le thread audio,
   jamais accès DSP direct.
3. **Artistic Director** (`SmartSpatialDirectorV030`) : transforme l'état musical + le hint de score en
   intentions spatiales (gestes, largeur, profondeur, reverb).
4. **Spatial Engine** (`MusicSpatialStageV030`) : réalise le DSP ; ne décide rien.

## Sections (14 étiquettes + abstention)
`UNKNOWN` (indéterminé), `INTRO`, `VERSE` (couplet), `PRECHORUS`, `CHORUS`, `BRIDGE`, `BREAK`,
`BUILD`, `DROP`, `CLIMAX`, `OUTRO`, `INSTRUMENTAL`, `VOCAL`, `TRANSITION` (transition d'ambiance).
- Scores heuristiques → softmax (T = 0,18) ; mémoire temporelle par anneau (0,6 / 2,4 / 8 / 20 s).
- Hystérésis : dwell 1,2 s (drop 0,8 s, break 0,9 s), changement seulement si le challenger dépasse
  la section courante de + 0,06 et atteint 0,20.
- **Abstention** : `UNKNOWN` n'est jamais choisi comme meilleure classe ; il est atteint après 2 s
  quand ni la section courante ni le meilleur challenger n'ont une probabilité ≥ 0,24 / marge ≥ 0,02.
  `sectionProbability` vaut alors 0 et `abstainedReason` est renseigné. Au démarrage, il faut 600 ms
  d'analyse + 450 ms de stabilité de candidat. La probabilité est une **cohérence interne**, pas une
  probabilité calibrée.
- Transitions (10) : `BUILD_UP`, `DROP`, `BREAK`, `RELEASE`, `LAYER_CHANGE`, `RHYTHM_CHANGE`,
  `STYLE_CHANGE`, `VOICE_IN`, `VOICE_OUT`, `NONE`, avec tenue 0,7 s (hystérésis).

## Émotions (11) et confiance
Énergie, tension, mélancolie, euphorie, sérénité, suspense, intensité dramatique, nostalgie,
atmosphère rêveuse, atmosphère agressive, montée/libération. Chaque valeur est dans 0..1 ; la confiance
globale est bornée 0,20–0,50 et la confiance dominante 0,15–0,55. **Aucun modèle de hauteur/mode** :
mélancolie, nostalgie et rêveuse restent explicitement « peu fiables » (`reason` le mentionne). Ces
valeurs sont des indices pour le directeur, pas une lecture d'émotion.

## Instruments (8) — honnêteté sur la séparation
- Voix, basses, percussions, textures électroniques : présence + confiance modérée (0,18–0,75),
  `reliable` seulement au-dessus de seuils simples (bandes/transitoires/tempo).
- Synthétiseurs, cordes, guitares, pianos : `reliable=false`, confiance ≤ 0,25, base
  « indéterminé : pas de séparation de sources ». **Jamais** utilisés pour un DSP indépendant.
- Densité et superposition 0..1 ; note explicite « aucune séparation de sources ».

## Anticipation et mémoire
Mémoire temporelle 20 s, enveloppes d'événements (drop 1,6 s, break 1,4 s), `dropAnticipation`
(build/rising) ; `SpatialScoreFollowerV030` peut en plus annoncer un drop ≤ 4 s à l'avance quand un
score fiable est suivi.

## Résultats de tests (JVM, signaux synthétiques / extraits libres)
- `structured_track` 36 s (générée, structure connue du générateur seulement) : 563 ticks, 99,5 %
  utilisables ; labels observés : UNKNOWN 66, INSTRUMENTAL 86, DROP 58, VERSE 79, CHORUS 125,
  BREAK 82, BUILD 28, PRECHORUS 39 ; intro 3–6 s et refrain 21,5–25,5 s reconnus ≥ 80 % ; break 29,5–32 s
  ≥ 55 % ; changements de section 4..12 ; UNKNOWN < 25 % ; transitions voix/drop/break présentes.
- `electronic_dense` et `calm_piano` (extraits libres 8 s) : ≥ 97 % utilisables, pas bloqués sur UNKNOWN
  après 3 s, ≤ 8 changements de section.
- `fast_percussion` synthétique : 100 % UNKNOWN — l'abstention fonctionne sur une matière ambiguë, le
  directeur conserve alors les gestes d'énergie sans forcer de section.
- Profil ambigu statique (énergie moyenne tombante, voix/tempo flous) : reste UNKNOWN avec raison
  d'abstention après > 2 s.
- Émotions : `calm_pad` sérénité > agressivité ; `compressed_mix` énergie > sérénité et agressivité >
  calme ; confiances dans les bornes.
- Instruments : voix seule détectée en présence > 0,20 ; synth/strings/guitar/piano non fiables,
  confiance ≤ 0,25, base « indéterminé ».

## Limites restantes
- Heuristiques non entraînées : pas de précision chiffrée sur de vrais morceaux ; les extraits de test
  sont synthétiques ou libres, aucun morceau commercial n'a été testé.
- Les extraits courts (< 14 s) sont biaisés vers `INTRO` par la prior de découverte (visible sur
  `electronic_dense` 8 s) ; ce biais n'est pas une vérité musicale.
- Pas de détection de tonalité, tempo robuste sur voix seule, ni de séparation de sources.
- Aucun test sur Pixel 6a / Android 16, aucune validation d'écoute humaine.

## Enrichissement externe (Google / documentaire)
`ExternalKnowledgeEntryV030` porte titre/artiste/album/genre/source/URL/date/licence/confiance. La
politique `ExternalKnowledgePolicyV030` n'accepte que : correspondance ≥ 0,90, confiance ≥ 0,60,
source + URL + licence non vides, date ≤ 30 jours ; un conflit avec une section audio confiante
(≥ 0,55) est rejeté ; le biais est plafonné à 0,10 et ne peut qu'anticiper une transition, jamais
régler un paramètre DSP. `CachedKnowledgeProviderV030` ne lit que le cache mémoire local ; l'application
n'a **aucune permission INTERNET** et aucun chemin réseau n'existe. Google n'est donc pas utilisé.
