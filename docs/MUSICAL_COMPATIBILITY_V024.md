# Métadonnées artistiques et compatibilité musicale v0.24

**Objet :** points 8 et 9 de la documentation V0.24 — métadonnées artistiques des sons, classification locale du contexte musical, règles de compatibilité, score et seuil, silence préféré.

**Version :** `0.24.0-alpha01` (versionCode 31) · **Date :** 28 décembre 2026.
**Fichiers :** `core/stage/SoundMetadataV024.kt` (profils, tags, 59 fiches, règles pures), `core/stage/MusicProfileV024.kt` (analyseur de profil, sélecteur `SoundSelectorV024`), `core/stage/CinematicDirectorV024.kt` (candidats par rôle, scènes, refus).
**Nature des données :** règles et seuils codés, vérifiés par `V024StageTest` et mesurés par `V024AbComparisonTest` (voir [AB_COMPARISONS_V024.md](AB_COMPARISONS_V024.md)). **Aucune validation d'écoute** : la cohérence mesurée n'est pas une garantie de goût.

---

## 1. Profils musicaux détectés (9 valeurs)

| Profil | Libellé | Signification |
|---|---|---|
| `ELECTRONIC_DENSE` | Électronique dense | Électro rythmée, chargée en basses, sans voix prédominante. |
| `ELECTRONIC_VOCAL` | Électronique avec voix | Base électronique + ancre de voix détectée. |
| `ELECTRONIC_AMBIENT` | Électronique ambient | Électro douce, large, peu rythmique. |
| `ORCHESTRAL` | Orchestral | Largeur stéréo, dynamique, flux faible, graves/médiums présents. |
| `ROCK` | Rock | Percussivité et attaques marquées, présence, basses modérées, peu de sub. |
| `ACOUSTIC_CALM` | Acoustique calme | Bas niveau, articulé, flux faible, peu de graves. |
| `MELANCHOLIC` | Mélancolique | Intermédiaire calme/énergie, faible largeur, flux modéré. |
| `AMBIENT` | Ambiant / spatial | Large, homogène, flux faible, niveau moyen. |
| `UNKNOWN` | Inconnu | Observation en cours ou signal non concluant. |

## 2. Analyse légère et locale du contexte (`MusicProfileAnalyzerV024`)

- **Source** : les métriques déjà calculées par `SmartEngine` (`AnalysisMetrics`), aucune analyse supplémentaire du signal, aucun modèle, aucun réseau.
- **16 features** lissées par EMA (α = 0,055) : `rmsDb`, `percussiveness`, `onsetRateHz`, `lowRatio`, `midRatio`, `highRatio`, `airRatio`, `sideMidRatio`, `voiceScore`, `spectralFlatness`, `dynamicSpreadDb`, `spectralFlux`, `subBassRatio`, `presenceRatio`, `stereoCorrelation`, `spectralCentroidHz`.
  - **Ancre de voix** : la voix n'est **pas** déduite de `voiceScore` seul (celui-ci vaut 0,48–0,63 sur presque tous les extraits mesurés, il n'est donc pas discriminant). L'analyseur utilise l'ancre de voix existante de `SmartEngine` (`voiceAnchor`) via une moyenne glissante `voiceRate` (α = 0,08) ; `voice = voiceAnchor || voiceRate ≥ 0,45` (drapeau de **protection** : refus des sons sensibles à la voix). La voix est aussi retenue dès que le détecteur d'événements v0.23 émet `VOICE_IN` (verrou conservateur pour le reste du morceau, `VOICE_OUT` ne le relâche pas) : sur le mix « voix + basses », le sub porte 82 % de l'énergie et l'ancre seule ne se déclenche jamais.
  - **Preuve acoustique/classique** (`classical`) : dynamique réelle (≥ 5–7,5 dB), largeur stéréo (`sideMidRatio`) et débit d'attaques (`onsetRateHz`) élevés. Elle ajoute +0,50 au score `MELANCHOLIC` et retire −0,55 à la base électronique : un nocturne de piano large et dynamique n'est pas classé « électronique » du seul fait de son milieu de spectre.
  - **Preuve rock** (`rockEv`) : attaques percussives + contenu médium/aigu harmonique + corps dans les graves, avec peu de sub. Sans sub ni médiums/aigus (batterie + basses seules), le morceau reste électronique. Le score rock est annulé sans corps dans les graves (`rockBody` : `lowRatio < 0,25` → 0, un piano médium-grave n'est jamais « rock ») et favorisé par la dynamique réelle (`dynamicSpreadDb ≥ 5,5–8 dB`), qui pénalise à l'inverse le score électronique dense (−0,20 ; la preuve rock retire aussi −0,30 × `rockEv` au score dense).
  - **Scores** : huit formules additives (calme, mélancolique, ambiant, électronique dense, électronique voix, électronique ambient, rock, orchestral) combinant énergie, sub, flux, présence, largeur, dynamique, preuve acoustique/rock, ressemblance tonale et ancre de voix. Le détail des poids est dans `MusicProfileV024.kt` (`classify()`).
- **Décision** : meilleur score ≥ `MIN_SCORE = 0,46`, après `OBSERVATION_TICKS = 3` ticks ; changement de profil confirmé après `SWITCH_HOLD_MS = 700 ms` (hystérésis). Un silence (> 1,2 s) conserve le profil confirmé.
- **Contexte dérivé** (`MusicalContextV024`) :

| Drapeau | Règle |
|---|---|
| `voice` | `voiceAnchor`, `voiceRate ≥ 0,45` ou événement `VOICE_IN` vu. |
| `bassHeavy` | `subBassRatio ≥ 0,28` ou `lowRatio ≥ 0,44`. |
| `dense` | `rmsDb ≥ −20 dB` ou (percussivité élevée et `rmsDb ≥ −24 dB`). |
| `bright` | `highRatio ≥ 0,08` ou `airRatio ≥ 0,02` ou `presenceRatio ≥ 0,12`. |
| `calm` | `rmsDb ≤ −26 dB`, percussivité basse, dynamique ≤ 6,6 dB. |
| `melodicRisk` | `voiceAnchor`, `voiceRate ≥ 0,40` ou événement `VOICE_IN` vu. |
| `energy` | `(rmsDb + 40) / 28`, borné 0..1. |

- **Groupes** : `electronic` = {ELECTRONIC_DENSE, ELECTRONIC_VOCAL, ELECTRONIC_AMBIENT} ; `acoustic` = {ACOUSTIC_CALM, MELANCHOLIC}.
- **Limite** : la classification est heuristique et calée sur 8 extraits réels + 7 mixes synthétiques (24 kHz). Sur d'autres morceaux, un profil peut être erroné ; les règles de refus restent alors actives par profil et par drapeaux (voix, basses, calme), et le silence reste possible.

---

## 3. Métadonnées artistiques des 59 sons (`SoundMeta`)

Chaque son possède :

| Champ | Rôle |
|---|---|
| `affinity` | Profils où le son est naturellement pertinent (score de base 0,93). |
| `acceptable` | Profils où il peut servir avec un score plus bas (0,72). |
| `refused` | Profils incompatibles : **refus dur** (score 0,08 et exclusion). |
| `tags` | 28 tags : `AQUATIC`, `NATURE`, `AIR`, `BELL`, `CRYSTALLINE`, `MELODIC`, `PIANO`, `HARP`, `STRINGS`, `PAD`, `PULSE`, `ARP`, `GLITCH`, `IMPACT`, `RISER`, `WHOOSH`, `SUB`, `BASS`, `PERCUSSIVE`, `TEXTURE`, `ETHEREAL`, `ORGANIC`, `ELECTRONIC`, `CINEMATIC`, `ABSTRACT`, `VOICE_SENSITIVE`, `BRIGHT`, `HEAVY_BODY`. |
| `rarity` | 0..1 (les sons rares sont moins proposés / plus espacés). |
| `phraseEndAllowed` | Profils où le son peut clore une phrase (souvent vide ou restreint à calme / mélancolique / ambiant). |

### 3.1 Exemples d'incompatibilités codées

- **Cloches / cristallin** (`BELL`, `CRYSTALLINE`, `SOFT_BELL`, `CRYSTAL_DROP`, `GLASS_RESONANCE`, `CELESTIAL_RESONANCE`, `CRYSTAL_NOTES`, `GLASS_HARP`, `ORBITAL_RESONANCE`, `CIRCULAR_RESONANCE`, `SUSPENDED_RESONANCE`…) : **refus dur** dès que le son porte le tag `BELL` **ou** `CRYSTALLINE` sur tout profil électronique ou rock (raison « cloche / note cristalline interdite sur un profil … ») ; en `PHRASE_END`, refusées hors des profils autorisés (`phraseEndAllowed`), refusées sans contexte identifié, refusées sous voix.
- **Sons graves** (`SUB`, `BASS`) : refus dur si `bassHeavy` ; `IMPACT` + `STRINGS` (impact orchestral lourd) aussi refusé si `bassHeavy`.
- **Sons sensibles à la voix** (`VOICE_SENSITIVE`) : refus dur si `voice`. **Notes mélodiques** (`MELODIC`) : refus dur sous voix sur profil électronique ou rock ; pénalité −0,26 sous voix en général.
- **Passage calme** (`calm`) : refus dur pour `IMPACT`, `SUB`, `RISER`, `GLITCH`.
- **Électronique** : pénalité sur `ELECTRONIC` (−0,16) pour qu'un morceau électronique ne reçoive pas automatiquement un son électronique ; pénalité sur `ORGANIC` + `MELODIC` (−0,18).
- **Rock** : pénalité sur `PAD` / `ETHEREAL` (−0,25), sur `ELECTRONIC` + `GLITCH` (−0,25). `WATER_DROP` et `SPHERICAL_PROPAGATION` sont **acceptables** sur `ROCK` (0,72, aucune cloche ni cristallin) : la goutte d'eau et la sphère de DREAMSCAPE restent possibles même si un passage de morceau est lu « rock » ; les autres sons aquatiques restent refusés sur rock.
- **Orchestral** : pénalité sur `GLITCH` / `ARP` / `PULSE` (−0,35), sur `ELECTRONIC` (−0,18).
- **Acoustique** : pénalité sur `ELECTRONIC` / `GLITCH` (−0,38). **Ambiant** : pénalité sur `IMPACT` / `SUB` / `PERCUSSIVE` (−0,30).
- **Rôle** : en `PHRASE_END`, pénalité sur `BELL` / `CRYSTALLINE` (−0,10) et hors profils autorisés (−0,30) ; en `ACCENT`, pénalité si non percussif (−0,25) ; en `CUT_CROSS`, pénalité sans `WHOOSH` / `IMPACT` (−0,15) ; en `RISE_BUILD`, pénalité sans `RISER` / `STRINGS` (−0,20).

Exemple concret visé par la mission : sur un morceau électronique, une fin de phrase ne déclenche **jamais** `SOFT_BELL` ; le directeur propose `CINEMATIC_END`, `DEEP_RESONANCE`, `BOWED_STRINGS`… et si aucun ne passe le seuil, **il ne joue rien**.

---

## 4. Règles pures (`SoundSelectionRulesV024`)

1. **Refus dur** (`hardRefusal`) évalué avant tout score ; la raison est une phrase lisible (affichée dans les diagnostics, ex. « Cloche douce : pas un effet de fin de phrase générique pour « Électronique dense » »).
2. **Compatibilité** (`compatibility`) : score de base selon le profil, puis pénalités contextuelles (voix, basses, densité, brillance, calme, profil, rôle), borné 0..1.
3. **Seuil** : `THRESHOLD = 0,56`.

## 5. Sélection (`SoundSelectorV024`)

Pour chaque emplacement de cue, le directeur fournit une liste de candidats `(son, intention, bonus de rôle)`.

```
pour chaque candidat :
  si cooldown(son) > maintenant : ignorer
  si hardRefusal(meta, contexte, intention) : refuser (raison conservée)
  score = compatibilité + bonus_rôle − pénalité_répétition
  pénalité_répétition : −0,10 × (1 − Δt/20 s) pour Δt < 20 s
                        −0,14 × (1 − Δt/6 s)  pour Δt < 6 s
                        −0,04 si le son a déjà été joué ≥ 4 fois (profil connu)
meilleur candidat retenu si score ≥ 0,56, sinon AUCUN SON
```

- **Silence préféré** : si aucun candidat n'atteint 0,56 (ou tous refusés / en cooldown), `choose()` retourne `sound = null` avec la raison (« refus contextuel : … ; meilleur score restant 0,49 < 0,56 » ou « aucun son retenu — silence préféré »). Le directeur n'émet aucun cue pour cet emplacement, compte le refus (`refusedTotal`, `refusedBySound`) et le plan reste `NO_OP` avec `refusalReason` lisible.
- **Anti-répétition** : pénalité de récence ci-dessus + cooldown par son dans le directeur (renforcé pour les cloches / cristallins, 6–20 s selon le son) + budget de voix par style (2 en CINÉMATIQUE, 3 en DREAMSCAPE).
- **Raison du choix** : formatée et exposée dans le plan (`soundReason`, `soundCompatibility`) : « Nom · compatibilité 0,93 + rôle 0,26 − répétition = 1,19 (seuil 0,56) pour « Orchestral » ».
- **Traçabilité** : `refusedTotal()`, `refusedBySound()` et le dernier `refusalReason` remontent jusqu'aux diagnostics (panneau SMART et JSON de `PlasmaScreen`).

## 6. Ce que ces règles garantissent — et ce qu'elles ne garantissent pas

**Garanti par le code et les tests** : les refus durs s'appliquent avant le score ; aucune cloche ni son cristallin sur profil électronique ou rock ; aucune note mélodique sous voix sur électronique/rock ; aucun son `SUB`/`BASS` sur passage chargé en basses ; aucun impact/riser/glitch sur passage calme ; un score sous 0,56 produit le silence, pas un son de secours ; une répétition rapprochée est pénalisée et aucun couple (même son, même mouvement) n'est déclenché deux fois à moins de 2,5 s d'intervalle dans les scénarios mesurés (`same_sound_within_2s = 0`). Les traversées alternées voulues (whoosh gauche→droite puis droite→gauche toutes les ~1,5 s en CINÉMATIQUE, sphères/orbites en DREAMSCAPE) ne sont pas des répétitions.

**Non garanti** : la justesse artistique subjective ; la classification parfaite du profil (heuristique) ; l'absence de tout masquage résiduel (les mesures de bande vocale et de niveau du bus sont des proxys, pas une preuve d'intelligibilité perçue). Voir [TEST_PROTOCOL_V024.md](TEST_PROTOCOL_V024.md) pour l'écoute réelle.
