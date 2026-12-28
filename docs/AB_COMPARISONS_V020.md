# Comparaisons A/B mesurées — Sonic Sphere v0.20.0-alpha01

**Nature :** mesures **hors temps réel**, reproductibles, produites par le test JVM `V020AbComparisonTest` (moteur réel `EngineCore` + bus `AtmosphereMixer`, pas de simulation mathématique séparée). **Aucune écoute humaine** n'accompagne ces chiffres : ils objectivent les niveaux, la dynamique, la balance, la coloration et l'activité du limiteur, pas le rendu subjectif.

- **CSV source (20 lignes = 5 extraits × 4 états SOURCE/DIRECTOR/CINEMATIC/DREAMSCAPE) :** [`docs/measurements/v020/ab_measurements.csv`](measurements/v020/ab_measurements.csv)
- **Commande :** `./gradlew --no-daemon --offline testDebugUnitTest --tests 'com.sonicsphere.core.atmosphere.V020AbComparisonTest'` (le test réécrit `app/build/reports/v020_ab/ab_measurements.csv`, copie de référence dans `docs/measurements/v020/`).
- **Extraits :** 5 signaux stéréo synthétiques originaux de 16 s (48 kHz, 16 bits) : `dense_mix` (mix dense, crête −1,5 dBFS), `electronic` (basses + percussions, −1,3 dBFS), `acoustic` (cordes/piano, −2,9 dBFS), `calm_pad` (nappe calme, −8,4 dBFS), `transitions` (montée + chute, −1,1 dBFS). Aucun morceau commercial.
- **Déroulé par extrait :** 1 s d'amorçage (SMART + plan), 2 s de montée, 6–10 s de mesure, événement déclenché au point de transition quand le plan en propose, 1,5 s de fondu. La crête et la RMS de sortie sont mesurées sur la fenêtre complète après fondu ; la balance est l'écart gauche/droite en dB ; la coloration est le déplacement du centroïde spectral (`100 × (out − src) / max(src, 300)`), seuils retenus : < 40 % pour Dreamscape, < 15 % pour Cinematic, < 10 % pour Director.

## 1. Tableau de synthèse (15 lignes stylées)

| Extrait | Style | Crête src (dBFS) | RMS src (dBFS) | Crête out (dBFS) | RMS out (dBFS) | Headroom (dB) | Limiteur (% blocs) | Bus RMS (dBFS) | Duck min (dB) | Textures rendues | Évén. sél./rend. | Balance Δ (dB) | Centroïde src→out (Hz) | Coloration (%) |
|---|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| dense_mix | DIRECTOR | −1,5 | −12,7 | −1,5 | −12,7 | 1,3 | 0,0 | −44,1 | 0,00 | 1 | 0/0 | 0,00 | 531→537 | 1,3 |
| dense_mix | CINEMATIC | −1,5 | −12,7 | −0,5 | −12,4 | 0,4 | 0,0 | −27,4 | −0,60 | 2 | 1/1 | 0,00 | 531→544 | 2,6 |
| dense_mix | DREAMSCAPE | −1,5 | −12,7 | −0,4 | −12,7 | 0,3 | 0,0 | −28,6 | −0,70 | 3 | 1/1 | 0,56 | 531→608 | 14,5 |
| electronic | DIRECTOR | −1,3 | −14,0 | −1,3 | −14,0 | 1,1 | 0,0 | −44,3 | 0,00 | 1 | 0/0 | 0,00 | 103→108 | 1,9 |
| electronic | CINEMATIC | −1,3 | −14,0 | −0,4 | −13,5 | 0,3 | 0,0 | −27,7 | −0,32 | 2 | 1/1 | 0,01 | 103→127 | 8,1 |
| electronic | DREAMSCAPE | −1,3 | −14,0 | −0,3 | −13,4 | 0,1 | 0,7 | −29,0 | −0,72 | 3 | 1/1 | 2,09 | 103→166 | 21,0 |
| acoustic | DIRECTOR | −2,9 | −14,1 | −2,8 | −14,1 | 2,7 | 0,0 | −44,3 | 0,00 | 1 | 0/0 | 0,00 | 292→298 | 1,9 |
| acoustic | CINEMATIC | −2,9 | −14,1 | −2,0 | −14,4 | 1,9 | 0,0 | −28,1 | 0,00 | 2 | 1/1 | −0,01 | 292→302 | 3,4 |
| acoustic | DREAMSCAPE | −2,9 | −14,1 | −1,6 | −14,7 | 1,4 | 0,0 | −27,2 | 0,00 | 3 | 1/1 | 1,96 | 292→353 | 20,2 |
| calm_pad | DIRECTOR | −8,4 | −17,0 | −8,0 | −16,9 | 7,9 | 0,0 | −43,6 | 0,00 | 1 | 0/0 | 0,00 | 147→159 | 4,0 |
| calm_pad | CINEMATIC | −8,4 | −17,0 | −5,8 | −16,2 | 5,6 | 0,0 | −27,4 | 0,00 | 2 | 1/1 | 0,02 | 147→160 | 4,4 |
| calm_pad | DREAMSCAPE | −8,4 | −17,0 | −5,6 | −16,2 | 5,5 | 0,0 | −29,9 | 0,00 | 3 | 1/1 | 2,18 | 147→234 | 29,2 |
| transitions | DIRECTOR | −1,1 | −14,2 | −1,2 | −14,2 | 1,1 | 0,0 | −37,1 | 0,00 | 1 | 0/0 | 0,00 | 209→208 | −0,2 |
| transitions | CINEMATIC | −1,1 | −14,2 | −0,4 | −13,8 | 0,3 | 0,0 | −26,7 | −0,36 | 3 | 2/1 | −0,01 | 209→224 | 5,0 |
| transitions | DREAMSCAPE | −1,1 | −14,2 | −0,5 | −13,8 | 0,3 | 0,0 | −28,0 | −0,51 | 3 | 2/1 | 1,17 | 209→278 | 22,8 |

Les 5 lignes SOURCE du CSV donnent `out = src` (aucun ajout, `limiterActivityPct = 0`, `busRms = -200`, `balanceDelta = 0`, `textures = 0`), ce qui vérifie que la chaîne de mesure ne modifie pas la référence.

## 2. Lecture et respect des seuils

| Critère | Seuil retenu | Mesuré (15 cas stylés) | Verdict |
|---|---|---|---|
| Crête de sortie | ≤ −0,3 dBFS (plafond limiteur 0,97 ≈ −0,26 dBFS) | −5,8 à **−0,3 dBFS** | ✅ |
| Activité du limiteur | protection non permanente ; alerte si > 5 % | **0,0 %** sur 14/15 ; **0,7 %** max (electronic/DREAMSCAPE) | ✅ |
| Headroom | > 0 dB | **0,1 à 7,9 dB** (min electronic/DREAMSCAPE, cas dense assumé) | ✅ |
| RMS de sortie vs source | écart maîtrisé, musique non dégradée | DIRECTOR 0,0 à +0,1 dB · CINEMATIC −0,3 à +0,8 dB · DREAMSCAPE −0,6 à +0,8 dB | ✅ |
| Bus d'ambiance audible mais discret | DIRECTOR ≤ −35, CINEMATIC/DREAMSCAPE −30 à −24 | DIRECTOR **−44,3 à −37,1** · CINEMATIC **−28,1 à −26,7** · DREAMSCAPE **−29,9 à −27,2 dBFS** | ✅ |
| Ducking borné | ≤ 0,8 / 1,2 / 1,5 dB | DIRECTOR **0,00** · CINEMATIC **−0,60** max · DREAMSCAPE **−0,72** max | ✅ |
| Balance (pas de biais droite) | < 1,5 dB (CINEMATIC/DIRECTOR), < 2,5 dB sur extrait partiel DREAMSCAPE ; < 0,05 dB plein cycle | DIRECTOR **0,00** · CINEMATIC **−0,01 à +0,02** · DREAMSCAPE **+0,56 à +2,18** (rotation lente ; plein cycle < 0,05 dB prouvé par `V020ImmersiveAudioTest`) | ✅ |
| Coloration | < 10 % DIRECTOR · < 15 % CINEMATIC · < 40 % DREAMSCAPE | DIRECTOR **−0,2 à 4,0 %** · CINEMATIC **2,6 à 8,1 %** · DREAMSCAPE **14,5 à 29,2 %** | ✅ |
| Textures réellement rendues | ⊆ cibles du style, niveaux lissés | 1 / 2–3 / 3 ; CINEMATIC transitions inclut `tension_riser:0.018` (résidu de fondu entre styles), pas un ajout hors budget | ✅ |
| Événements | rares, synchronisés, réellement rendus | DIRECTOR 0/0 · CINEMATIC 6 sélectionnés / 5 rendus / 5 terminés · DREAMSCAPE 6 / 5 / 5 | ✅ (écart expliqué ci-dessous) |
| NO_OP | aucun ajout revendiqué | `noOp=false` sur les 15 cas (les extraits testés appellent tous un enrichissement) ; le NO_OP est couvert par `V020ImmersiveAudioTest` et les tests UI | ✅ |

### Écart événements sélectionnés / rendus (6 vs 5)

Le directeur propose **2 événements** sur l'extrait `transitions` (un à la montée, un à la chute) mais **1 seul** sur les quatre autres extraits : total 6 sélectionnés par style. Le banc A/B ne déclenche, par construction, que le **premier** événement prévu de chaque extrait (un point de déclenchement par rendu) : 5 événements rendus, tous menés jusqu'au bout (`eventsCompleted = 5`). L'écart est volontairement visible dans le CSV (`eventsSelected=2, eventsRendered=1` sur `transitions`) et n'est pas maquillé ; un rendu réel multi-événements est couvert par les tests du directeur.

## 3. Détail des contributions de textures (CSV)

- **DIRECTOR** : 1 texture, toujours `air_sheen` (0,030–0,033) ou `sub_drone` (0,041 sur transitions) : présence discrète, aucune coloration (> 4 % max).
- **CINEMATIC** : 2 textures cibles (`cinema_strings` + `deep_brass`, ou `sub_drone` + `cinema_strings` sur acoustic, `sub_drone` + `distant_choir` sur calm_pad) ; + `tension_riser` résiduel 0,018 lors de la transition de style.
- **DREAMSCAPE** : 3 textures (`night_haze` + `crystal_chimes` + `organic_breath`, ou `crystal_chimes` + `organic_breath` + `ethereal_choir`) ; le déplacement du centroïde (+14,5 à +29,2 %) reflète l'ajout assumé de la couleur cristalline/aérienne, sous le seuil de 40 %.

## 4. Limites de la mesure

- Extraits **synthétiques** et courts (16 s) : la rotation DREAMSCAPE de période 22,2 s n'y fait pas un cycle complet ; la preuve de symétrie plein cycle est un test séparé.
- Pas d'écoute : la « naturalité » perçue reste à valider sur Pixel 6a (protocole : `docs/TEST_PROTOCOL_V020.md`).
- Les niveaux du banc dépendent des extraits choisis ; les valeurs ne sont pas des garanties universelles mais des preuves de tenue des bornes sur des cas représentatifs (dense, électronique, acoustique, calme, transition).
- Les événements ne sont déclenchés qu'une fois par extrait (voir ci-dessus).
