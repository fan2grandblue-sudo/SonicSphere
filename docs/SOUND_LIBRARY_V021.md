# Bibliothèque sonore — Sonic Sphere v0.21.0-alpha01

**Principe :** la bibliothèque de la v0.21 est **entièrement procédurale et non tonale** : aucun échantillon, aucun oscillateur, aucune hauteur fixe, aucun accord, aucune harmonie inventée. Chaque son est du bruit à graine fixe façonné par des filtres, des formants et des enveloppes douces. Provenance : « Synthèse procédurale originale non tonale (bruit filtré, enveloppes douces sans clic), graine fixe, aucun échantillon ». Licence : **Apache-2.0 (Sonic Sphere)**. Les sons sont générés à la volée dans `AtmosphereMixer.kt` (Kotlin), sans fichier ni dépendance.

La v0.21 ajoute l'**organisation en 8 familles**, les **métadonnées contextuelles** et une **couche séparée de propagation sphérique** (4 blooms), sans casser les identifiants ni les palettes v0.20 (12 textures, 10 événements, `DIRECTOR_IDS` / `CINEMATIC_IDS` / `DREAMSCAPE_IDS` inchangés).

## 1. Les 8 familles (`TextureFamily`)

| Famille | Textures | Nombre | Rôle dans la bibliothèque |
|---|---|---|---|
| **Nature** (`NATURE`) | `night_haze` | 1 | Ambiance naturelle lointaine, jamais permanente (rafales irrégulières). |
| **Aérien** (`AERIAL`) | `sub_drone`, `air_sheen` | 2 | Souffle et profondeur : socle très discret, respiration. |
| **Cristallin** (`CRYSTALLINE`) | `crystal_chimes` | 1 | Particules rares et douces, scintillement jamais continu. |
| **Organique** (`ORGANIC`) | `organic_breath` | 1 | Chaleur intime, présence respirante. |
| **Cinématographique** (`CINEMATIC`) | `distant_choir`, `cinema_strings`, `deep_brass` | 3 | Chœur lointain, tension narrative, ampleur grave. |
| **Spatial** (`SPATIAL`) | `ethereal_choir`, `nocturnal_pad` (+ les 4 blooms de propagation) | 2 + 4 | Espace flottant, nappe nocturne, propagation sphérique. |
| **Abstrait** (`ABSTRACT`) | `sub_pulse` | 1 | Soutien abstrait des passages intenses. |
| **Transition** (`TRANSITION`) | `tension_riser` | 1 | Montée réservée aux builds et transitions. |

**Décision de conception :** les 8 familles sont une **direction**, pas un quota. La v0.21 ne crée pas de nouvelle texture pour « remplir » les familles : elle conserve les 12 textures validées v0.20 (déjà couvertes par les tests de hiérarchie, de centrage et de priorité) et ajoute la richesse par la **mise en scène** (palettes, scènes, repos), les **métadonnées contextuelles**, les **4 blooms** et les **nouveaux filtres**. Les familles les plus fines (Nature, Cristallin, Organique, Abstrait, Transition) n'ont qu'une texture : c'est assumé et documenté ; une extension future devra passer par les mêmes tests (centrage, non-tonalité, Voice Anchor, anti-répétition).

## 2. Textures de fond (12)

Cooldown = délai minimal avant réutilisation ; durée max = durée maximale d’une scène avec cette texture ; Voice Anchor = texture évitée/réduite quand une voix est estimée (×0,05 si `masksVoice`). Plafonds de style : DIRECTOR 0,10 · CINEMATIC 0,22 · DREAMSCAPE 0,27 FS ; budgets : 1 / 2 / 3 couches.

| id | Nom | Famille | Catégorie | Rôle | Contexte préféré | Contexte évité | Cooldown | Durée max | Voix (masque) | Filtre / génération v0.21 |
|---|---|---|---|---|---|---|---|---|---|---|
| `sub_drone` | Nappe profonde | Aérien | DEEP_PAD | Socle de profondeur discret | CALM, MELANCHOLIC, BREAK, NEUTRAL | INTENSE, BUILD, TRANSITION | 42 s | 24 s | non | Bruit brun passe-bas 2 pôles ≤ 110 Hz, dérive aléatoire non périodique (0,9 s). |
| `air_sheen` | Souffle d'air | Aérien | AIR_TEXTURE | Respiration aérienne très discrète | CALM, MELANCHOLIC, BREAK, INTENSE, NEUTRAL | BUILD, TRANSITION | 36 s | 22 s | non | Bande 180–1 100 Hz + très léger souffle aigu à −18 dB (étage 6,4 kHz), dérive non périodique. |
| `night_haze` | Brise lointaine | Nature | NATURE | Ambiance naturelle lointaine, jamais permanente | CALM, MELANCHOLIC, BREAK | INTENSE, EPIC, BUILD, TRANSITION | 52 s | 18 s | **oui** | Bande 160–700 Hz, rafales irrégulières non périodiques. |
| `distant_choir` | Chœur lointain | Cinématographique | CINEMATIC | Présence chorale lointaine pour l'émotion | CALM, MELANCHOLIC, EPIC, BREAK | INTENSE, BUILD | 44 s | 22 s | **oui** | 3 formants de bruit 280 / 540 / 820 Hz, souffle lent non périodique. |
| `cinema_strings` | Cordes de tension | Cinématographique | CINEMATIC | Tension narrative et ampleur | EPIC, INTENSE, BUILD, TRANSITION | CALM, BREAK | 38 s | 20 s | **oui** | Bande 90–1 300 Hz, résonances larges, pression d'archet aléatoire. |
| `deep_brass` | Cuivres profonds | Cinématographique | CINEMATIC | Ampleur grave pour les moments épiques | EPIC, INTENSE, BUILD | CALM, MELANCHOLIC, BREAK | 46 s | 18 s | non | Bande 42–340 Hz, résonance large, dérive lente. |
| `tension_riser` | Nappe montante | Transition | TRANSITION | Montée réservée aux builds et transitions | BUILD, TRANSITION | CALM, MELANCHOLIC, BREAK, EPIC | 48 s | 16 s | **oui** | Bande balayée 150 → 900 Hz sur un cycle lent de 32 s (seule modulation périodique conservée, réservée aux montées). |
| `crystal_chimes` | Particules cristallines | Cristallin | CRYSTALLINE | Scintillement cristallin sparse, jamais continu | CALM, EPIC, BREAK, NEUTRAL | INTENSE, BUILD, TRANSITION | 40 s | 18 s | non | **Grains doux** passe-bande 2,3–6,5 kHz, fenêtre de Hann, espacement irrégulier 0,15–0,47 s (pas de bruit continu). |
| `organic_breath` | Souffle organique | Organique | ORGANIC | Chaleur intime et présence humaine | CALM, MELANCHOLIC, BREAK, EPIC | INTENSE, TRANSITION | 38 s | 22 s | **oui** | Bande 200–900 Hz, enveloppe organique irrégulière. |
| `ethereal_choir` | Chœur éthéré | Spatial | SPATIAL | Espace choral flottant, cœur de Dreamscape | CALM, MELANCHOLIC, EPIC, TRANSITION, BREAK | INTENSE, BUILD | 36 s | 24 s | **oui** | Formants doux 380 / 720 / 1 150 Hz dans 260–1 500 Hz, dérive lente. |
| `nocturnal_pad` | Nappe nocturne | Spatial | DEEP_PAD | Nappe nocturne enveloppante | CALM, MELANCHOLIC, EPIC, BREAK | INTENSE, BUILD | 42 s | 24 s | non | Bruit chaud passe-bas 380 Hz, dérive non périodique 1,8 s. |
| `sub_pulse` | Pulsation abstraite | Abstrait | DEEP_PAD | Soutien abstrait des passages intenses | INTENSE, BUILD, TRANSITION, NEUTRAL | CALM, MELANCHOLIC, BREAK | 50 s | 16 s | non | Bruit sub 30–80 Hz, enveloppe irrégulière douce. |

**Incompatibilités explicites (déclarées dans les métadonnées, jamais associées dans une même scène) :** `sub_pulse` ↔ `sub_drone` ; `night_haze` ↔ `air_sheen` ; `deep_brass` → `sub_drone` ; `tension_riser` ↔ `crystal_chimes` ; `nocturnal_pad` → `sub_drone`. La sélection vérifie la contrainte dans les deux sens (une texture est écartée si une texture déjà retenue la déclare incompatible ou si elle déclare incompatible une texture retenue).

**Corrections de qualité v0.21 :**

- Suppression du bruit permanent dans les aigus 3–7 kHz qui donnait une impression de souffle / vagues en continu en CINEMATIC et DREAMSCAPE ; les cristaux deviennent de vrais grains rares.
- Remplacement des LFO périodiques « vagues » par des **marches aléatoires interpolées** (périodes 6–12 s) pour toutes les textures, sauf `tension_riser`.
- Normalisation RMS en ligne à `TARGET_TEX_RMS = 0,82` (gain lissé attaque 0,06 / retrait 0,45 par bloc) avant plafond de style : niveaux homogènes entre textures.
- Toutes les enveloppes partent et finissent à zéro ; le silence est exact après désactivation ou fin de scène.

## 2 bis. Audit des 12 textures et 10 événements (grille de la mission §3.2)

Cet audit s'appuie sur le code de génération v0.20 (relu avant réécriture), les paramètres v0.21, les tests JVM de non-tonalité/centrage et le banc A/B. **Aucune écoute humaine** : les jugements « qualité » et « reconnaissance » sont des analyses de génération et de mesures, pas des avis d'écoute. « Coût » : aucun profilage texture par texture n'a été fait ; toutes partagent la même structure (3 générateurs de bruit, 2–3 biquads statiques, marches aléatoires par bloc), le coût mesuré est global par style (93–156 µs/bloc de rendu en JVM, § `AB_COMPARISONS_V021.md`). « Niveau » = crête relative après normalisation RMS 0,82 et plafond de style (0,10 / 0,22 / 0,27 FS).

### Textures

| id | Utilité artistique | Qualité / risque de bruit parasite | Répétitivité / reconnaissance | Contextes adaptés / déconseillés | Niveau | Spatial | Coût | CINEMATIC / DREAMSCAPE | Décision v0.21 |
|---|---|---|---|---|---|---|---|---|---|
| `sub_drone` | Socle de profondeur, très discret | Bon : bruit brun ≤ 110 Hz, aucun souffle aigu ; risque de masquage des graves faible (niveau bas) | Faible : dérive aléatoire 0,9 s, non périodique | CALM, MELANCHOLIC, BREAK, NEUTRAL / INTENSE, BUILD, TRANSITION | Bas (plafond de style, normalisé 0,82) | Centré, aucun biais | Faible (1 texture) | Utile aux deux ; cœur de CINEMATIC | Conservée ; LFO remplacé par marche aléatoire, coupure 110 Hz |
| `air_sheen` | Respiration aérienne | **Réécrite** : v0.20 laissait un souffle 3–7 kHz permanent (grésillement perçu) ; v0.21 : bande 180–1 100 Hz + très léger étage 6,4 kHz à −18 dB | Faible : dérive non périodique | CALM, MELANCHOLIC, BREAK, INTENSE, NEUTRAL / BUILD, TRANSITION | Bas | Centré | Faible | Utile aux deux | **Réécrite** (filtre, niveau du souffle aigu) |
| `night_haze` | Ambiance naturelle lointaine, jamais permanente | Moyen : rafales irrégulières 160–700 Hz ; peut évoquer une brise ; Voice Anchor obligatoire | Moyenne (caractère « nature » identifiable) mais rafales non périodiques | CALM, MELANCHOLIC, BREAK / INTENSE, EPIC, BUILD, TRANSITION | Bas | Centré | Faible | CINEMATIC : rare ; DREAMSCAPE : oui | Conservée ; LFO vague remplacé par rafales aléatoires ; durée max 18 s |
| `distant_choir` | Présence chorale lointaine | Bon : formants 280/540/820 Hz ; aucun partiel fixe | Faible : souffle lent non périodique | CALM, MELANCHOLIC, EPIC, BREAK / INTENSE, BUILD | Moyen-bas | Centré | Faible | Cœur CINEMATIC ; DREAMSCAPE possible | Conservée ; LFO remplacé par marche aléatoire |
| `cinema_strings` | Tension narrative, ampleur | Moyen : résonances larges 90–1 300 Hz ; Voice Anchor (risque de masquer cordes/voix) | Faible | EPIC, INTENSE, BUILD, TRANSITION / CALM, BREAK | Moyen | Centré | Faible | CINEMATIC : cœur ; DREAMSCAPE : rare | Conservée ; pression d'archet aléatoire (plus de cycle) |
| `deep_brass` | Ampleur grave épique | Bon : 42–340 Hz, résonance large | Faible | EPIC, INTENSE, BUILD / CALM, MELANCHOLIC, BREAK | Moyen | Centré | Faible | CINEMATIC : cœur ; DREAMSCAPE : rare | Conservée ; dérive lente non périodique |
| `tension_riser` | Montée réservée aux builds/transitions | Moyen : balayage 150–900 Hz sur 32 s ; volontairement périodique, donc réservé | **Élevée si permanent** → plafonné à 16 s, cooldown 48 s, contextes BUILD/TRANSITION seulement | BUILD, TRANSITION / CALM, MELANCHOLIC, BREAK, EPIC | Bas-moyen | Centré | Faible | CINEMATIC : oui, rare ; DREAMSCAPE : non (palette sans riser) | Conservée avec garde-fous renforcés |
| `crystal_chimes` | Particules cristallines rares | **Réécrite** : v0.20 = bruit aigu continu (grésillement) ; v0.21 = grains de Hann 2,3–6,5 kHz, espacement 0,15–0,47 s | Faible : chaque grain est aléatoire, jamais continu | CALM, EPIC, BREAK, NEUTRAL / INTENSE, BUILD, TRANSITION | Bas (pics de grains) | Centré | Faible | DREAMSCAPE : oui ; CINEMATIC : possible | **Réécrite** (grains sparse) |
| `organic_breath` | Chaleur intime, présence | Bon : 200–900 Hz, enveloppe irrégulière | Faible | CALM, MELANCHOLIC, BREAK, EPIC / INTENSE, TRANSITION | Bas-moyen | Centré | Faible | Cœur DREAMSCAPE ; CINEMATIC possible | Conservée ; respiration non périodique |
| `ethereal_choir` | Espace choral flottant | Bon : formants doux 380/720/1 150 Hz | Faible | CALM, MELANCHOLIC, EPIC, TRANSITION, BREAK / INTENSE, BUILD | Moyen-bas | Centré | Faible | Cœur DREAMSCAPE | Conservée ; dérive lente aléatoire |
| `nocturnal_pad` | Nappe nocturne enveloppante | Bon : bruit chaud ≤ 380 Hz, dérive 1,8 s | Faible | CALM, MELANCHOLIC, EPIC, BREAK / INTENSE, BUILD | Moyen-bas | Centré | Faible | Cœur DREAMSCAPE ; utile CINEMATIC | Conservée ; dérive non périodique |
| `sub_pulse` | Soutien abstrait des passages intenses | Moyen : sub 30–80 Hz ; peu audible sur haut-parleur de téléphone, peut alourdir | Faible : enveloppe irrégulière douce | INTENSE, BUILD, TRANSITION, NEUTRAL / CALM, MELANCHOLIC, BREAK | Bas-moyen | Centré | Faible | Surtout CINEMATIC (INTENSE/BUILD) ; absent des palettes DREAMSCAPE courantes | Conservée ; enveloppe non périodique |

**Synthèse textures :** 2 textures **réécrites** (`air_sheen`, `crystal_chimes`) pour supprimer le souffle aigu permanent ; les 10 autres **conservées** avec remplacement des LFO de vagues par des marches aléatoires (sauf `tension_riser`, réservé) ; **aucune supprimée** (toutes ont un rôle documenté et testé) ; 6 textures portent `masksVoice` (risque de masquage de voix : `night_haze`, `distant_choir`, `cinema_strings`, `tension_riser`, `organic_breath`, `ethereal_choir`) → Voice Anchor ×0,05 quand une voix est estimée.

### Événements

| Kind | Utilité artistique | Qualité / risque | Répétitivité | Contextes adaptés / déconseillés | Niveau (crête) | Spatial | Coût | Pertinence CINEMATIC / DREAMSCAPE | Décision v0.21 |
|---|---|---|---|---|---|---|---|---|---|
| `CHIME` | Accent doux historique | Correct, non tonal ; risque de « carillon » générique | Faible (cooldown 20 s + global) | NEUTRAL ; rare | 0,16 | Centré | Faible (1 actif max) | CINEMATIC : rare ; DREAMSCAPE : rare | Conservé, jamais sélectionné par défaut (contexte NEUTRAL) |
| `AIR_SWELL` | Nappe de transition douce | Bon | Faible | NEUTRAL | 0,15 | Centré | Faible | Rare | Conservé |
| `SPARKLE` | Étincelle | Correct ; proche de `CRYSTAL_SHOWER` | Faible | NEUTRAL | 0,13 | Centré | Faible | Rare | Conservé |
| `SOFT_IMPACT` | Impact doux sur les moments forts | Bon ; évité en mélancolique/rupture | Faible | EPIC, BUILD, INTENSE / MELANCHOLIC, BREAK | 0,14 | Centré | Faible | CINEMATIC : oui | Conservé + métadonnées v0.21 |
| `CINEMATIC_SWELL` | Montée cinématographique | Bon ; le plus utilisé par CINEMATIC sur extraits calmes/épiques | Moyenne (1 par scène max, cooldown) | EPIC, TRANSITION, CALM, NEUTRAL / MELANCHOLIC, BREAK | 0,11 | Centré | Faible | CINEMATIC : oui | Conservé |
| `CINEMATIC_RISER` | Souffle montant | Bon | Faible | EPIC, BUILD, INTENSE / MELANCHOLIC, BREAK | 0,10 | Centré | Faible | CINEMATIC : oui | Conservé |
| `CRYSTAL_SHOWER` | Pluie de cristaux | Bon ; risque de confusion avec `crystal_chimes` | Faible | CALM, EPIC, TRANSITION / MELANCHOLIC | 0,085 | Centré | Faible | DREAMSCAPE : oui | Conservé |
| `DREAM_SWEEP` | Balayage onirique | Bon | Faible | BUILD, TRANSITION, EPIC / MELANCHOLIC | 0,085 | Centré | Faible | DREAMSCAPE : oui (non déclenché dans le banc) | Conservé |
| `ORGANIC_BLOOM` | Éclosion organique | Bon ; événement DREAMSCAPE le plus fréquent du banc | Moyenne | CALM, MELANCHOLIC, BREAK | 0,085 | Centré | Faible | DREAMSCAPE : oui | Conservé |
| `CINEMATIC_MARK` | Souffle de fin de phrase | Bon, très discret | Faible | TRANSITION, BREAK, CALM | 0,075 | Centré | Faible | Les deux styles | Conservé |

**Synthèse événements :** aucun événement supprimé (identifiants et palettes v0.20 préservés) ; tous reçoivent en v0.21 les métadonnées contextuelles, cooldowns par type (16–22 s), et ne sont déclenchés que dans une scène active (jamais en repos/observation ni en DIRECTOR). **Limite :** le niveau isolé de chaque événement dans le mix n'est pas enregistré dans le CSV A/B (seule la crête normalisée et le RMS du bus complet le sont) ; le banc v0.20 avait déjà ce manque.

## 3. Événements atmosphériques one-shot (10)

Rares, centrés (L = R), jamais en DIRECTOR, jamais en repos/observation, au plus 1 par tick de décision (256 ms), cooldown global 8 s (CINEMATIC) / 10 s (DREAMSCAPE) + cooldown par type, déclenchés par un événement musical estimé (DROP, BUILD, TRANSITION, CHORUS, phrase) ou en début de scène selon contexte.

| Kind | Nom | Catégorie | Durée | Crête | Contextes préférés | Contextes évités | Cooldown type |
|---|---|---|---|---|---|---|---|
| `CHIME` | Carillon doux | ACCENT | 2,6 s | 0,16 | NEUTRAL | — | 20 s |
| `AIR_SWELL` | Nappe d'air | TRANSITION | 2,8 s | 0,15 | NEUTRAL | — | 20 s |
| `SPARKLE` | Étincelle | ACCENT | 2,4 s | 0,13 | NEUTRAL | — | 20 s |
| `SOFT_IMPACT` | Impact doux | SOFT_IMPACT | 3,0 s | 0,14 | EPIC, BUILD, INTENSE | MELANCHOLIC, BREAK | 20 s |
| `CINEMATIC_SWELL` | Montée cinématographique | TRANSITION | 3,6 s | 0,11 | EPIC, TRANSITION, CALM, NEUTRAL | MELANCHOLIC, BREAK | 20 s |
| `CINEMATIC_RISER` | Souffle montant | TRANSITION | 3,2 s | 0,10 | EPIC, BUILD, INTENSE | MELANCHOLIC, BREAK | 20 s |
| `CRYSTAL_SHOWER` | Pluie de cristaux | CRYSTALLINE | 3,6 s | 0,085 | CALM, EPIC, TRANSITION | MELANCHOLIC | 22 s |
| `DREAM_SWEEP` | Balayage onirique | MYSTERIOUS | 3,8 s | 0,085 | BUILD, TRANSITION, EPIC | MELANCHOLIC | 20 s |
| `ORGANIC_BLOOM` | Éclosion organique | ORGANIC | 3,6 s | 0,085 | CALM, MELANCHOLIC, BREAK | — | 22 s |
| `CINEMATIC_MARK` | Souffle de fin de phrase | ACCENT | 1,8 s | 0,075 | TRANSITION, BREAK, CALM | — | 16 s |

Identifiants : `evt_<kind minuscule>`. Les événements ne sont pas préchauffés silencieusement ; `eventsSelected` (directeur) et `eventsRendered` (mixer) sont comptés séparément.

## 4. Propagation sphérique (couche séparée, 4 blooms)

Les blooms ne sont **pas** des événements atmosphériques : ce sont des ondes spatiales dédiées, sélectionnées par le directeur (voir `AUDIO_PIPELINE_V021.md` §4) et rendues par `AtmosphereMixer`. Ils ne figurent dans aucune palette de textures et n'affectent pas les compteurs d'événements.

| Kind | id | Nom | Durée | Crête | Brillance | Contextes préférés | Contexte évité | Cooldown | Description |
|---|---|---|---|---|---|---|---|---|---|
| `CALM_BLOOM` | `bloom_calm` | Onde calme | 7,0 s | 0,095 | 0,35 | CALM, MELANCHOLIC, BREAK | INTENSE, BUILD | 26 s | Onde de bruit filtré centrée, élargissement symétrique, coupure descendante, extinction douce. |
| `DEEP_BLOOM` | `bloom_deep` | Propagation profonde | 9,5 s | 0,105 | 0,55 | MELANCHOLIC, INTENSE, BUILD, TRANSITION | CALM | 28 s | Propagation sombre, naissance centrée, réflexions précoces symétriques, éloignement passe-bas. |
| `EPIC_BLOOM` | `bloom_epic` | Ouverture sphérique | 10,0 s | 0,115 | 0,90 | EPIC, INTENSE | CALM, MELANCHOLIC, BREAK | 30 s | Ouverture ample, centre → expansion → éloignement, cutoff descendant, extinction douce. |
| `SHIFT_BLOOM` | `bloom_shift` | Dérive spatiale | 8,0 s | 0,085 | 0,65 | TRANSITION, BREAK, CALM | INTENSE | 24 s | Largeur et réflexions évolutives, énergie gauche/droite symétrique. |

**Honnêteté sur l'espace :** la provenance indique explicitement « illusion psychoacoustique stéréo, pas de rendu binaural 3D réel ». Aucune revendication binaurale, aucun HRTF.

## 5. Sélection contextuelle

1. **Palette** : chaque style × contexte a une palette (5 candidats max, voir `AUDIO_PIPELINE_V021.md` §3) strictement incluse dans l'identité du style.
2. **Filtre de contexte** : score contextuel ; `preferredContexts` ajoute, `avoidedContexts` pénalise (−0,36) ; `NEUTRAL` sans observation passée → observation silencieuse (10–14,5 s), puis scène à 1 couche.
3. **Mémoire** : `recentSceneUse` décroît de 0,60 à chaque scène ; anti-répétition ; jitter déterministe par rotation de morceau (`trackRotation`).
4. **Cooldowns** : par texture (36–52 s), par événement (16–22 s + global), par bloom (24–30 s).
5. **Budget strict** : 1 / 2 / 3 couches ; scène 14–28 s (CINEMATIC) ou 16–28 s (DREAMSCAPE), suivie d'un repos artistique de 20–36 s (CINEMATIC) ou 18–34 s (DREAMSCAPE).
6. **Voix** : Voice Anchor réduit à 0,05 les textures `masksVoice` et évite les couches vocales.
7. **Incertitude** : confiance < 0,40 → pas de bloom ; pas de textures pertinentes → NO_OP.

## 6. Vérifications

- `V021MusicalIntelligenceTest` (10 tests) : familles et métadonnées complètes, cooldowns, intersections de contextes, scènes/repos, observation, plafonds, Voice Anchor, anti-répétition, blooms (contexte, cooldown, 1 par scène, DIRECTOR sans bloom).
- `V021SpatialPropagationTest` (6 tests) : centrage des blooms, corrélation > −0,35, file d'attente, sortie nulle à la fin, silence immédiat après désactivation, palette et crossfade.
- `V020ImmersiveAudioTest`, `V019SmartImmersiveTest` : 12 textures / 10 événements et palettes inchangés, hiérarchie des lits, équilibre.
- Aucun fichier audio dans `app/src/main/` ; les 8 WAV du banc A/B sont dans `app/src/test/resources/v021/` uniquement.

## 7. Limites connues

- 5 familles sur 8 n'ont qu'une seule texture ; la variété perçue à l'intérieur d'une famille repose sur la scène et les blooms, pas sur un catalogue large.
- Les blooms sont synthétisés dans le mixer avec un tampon de 4 096 échantillons ; un bloom demandé pendant qu'un autre joue attend la fin du précédent (file de 1) : au-delà, la demande est ignorée par le directeur (1 bloom par scène).
- Les événements et blooms n'ont pas été écoutés par un humain dans cette version ; seuls les tests objectifs et le banc A/B les couvrent.
