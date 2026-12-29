# Audio Quality Guardian v0.25 — garde-fous et retour au neutre

**Fichiers :** `core/stage/AudioQualityGuardianV025.kt` (thread de contrôle), garde audio dans `core/stage/MusicSpatialStageV025.kt`, et plafond final du limiteur d'`EngineCore`.

**Principe :** le gardien qualité est un **superviseur de sécurité**, pas une preuve perceptuelle. En cas d'incertitude ou de dépassement, il demande un **traitement neutre** (la musique reste telle quelle, passthrough bit-exact si l'étage est inactif, reconstruction neutre sinon) pendant une courte durée, puis laisse le directeur reprendre progressivement.

## 1. Garde audio (thread audio, à chaque bloc de 256 échantillons)

| Garde | Règle | Effet |
|---|---|---|
| Lissage des paramètres | one-pole, τ 150 ms par bloc | aucun pas audible de largeur / profondeur / focus / sphérique / basses / réverb |
| Rider RMS lent | cible = RMS entrée / RMS sortie brute, gain borné **0,80–1,25**, τ 0,6 s | le traitement reste à niveau comparable (largeur « level-matched ») |
| Trim de crête | cible **0,985 FS** ; si la crête brute dépasse, le trim baisse immédiatement, remonte doucement (25 %/bloc) ; **plafond dur 0,998 FS** appliqué au gain | aucune crête > 0,998 FS en sortie d'étage |
| Garde de largeur | énergie latérale > **38 %** et largeur en cours > 0,02 → `widthGuard` −0,06/bloc (min 0,25), récupération +0,008/bloc | modère l'élargissement des morceaux déjà larges |
| Réduction d'effet | crête brute > 1,25 × crête d'entrée **et** > 0,5 FS → `guardScale` −0,05/bloc (min 0,30), récupération +0,005/bloc | réduit tous les effets demandés |
| Protection vocale | si `protectVoice` : largeur ≤ 0,08, profondeur ≤ 0,08, sphérique ≤ 0,06, réverb ≤ 0,03, focus ×0,25, pas de focus de bande | la voix reste centrée et stable |
| Neutralité | tous paramètres lissés < 10⁻³ et queue de réverb < 10⁻⁷ → reconstruction neutre, compteur `neutralBlocks` ; fin de queue → silence numérique exact | retour au neutre sans clic |

Mesures publiées par bloc dans `StageTelemetryV025` (instantané 256 échantillons × 2 canaux) : crête entrée/sortie, RMS, énergie latérale, corrélation, équilibre, dérive lissée (τ 1,5 s), ΔRMS lissé (τ 0,4 s), Δ basses, Δ reste, trim, gain RMS, compteurs (blocs, neutres, trims, réductions).

Deux mesures sont **conditionnées à un bloc audible** (RMS du bloc ≥ −60 dBFS) et à une bande réellement présente :
- **Δ basses** et **Δ reste** (> 180 Hz) sont calculés sur les signaux de bande reconstruits (basse `bM`/`bS` ; reste `restM`/`restS` en entrée, bandes basse-médium + aiguës après gains en sortie), pas par différence « total − basses » (qui contenait des termes croisés et pouvait s'annuler sur un bloc presque uniquement grave). Le critère n'est **pas applicable** (valeur rapportée 0 dB) si la bande porte moins de 2 % de l'énergie d'entrée.
- **ΔRMS** est lissé (one-pole, τ 0,4 s) : un transitoire d'un seul bloc (coup de batterie réduit par le trim de crête, queue de réverbération après une note) ne déclenche pas le seuil ; un écart de niveau **durable** le déclenche en ~0,5 s.

Le focus n'est pas « bridé » par le gardien audio : c'est un déplacement latéral **voulu et borné** (±4,55 dB max, equal-power, au-dessus de 180 Hz, jamais sur les basses). La dérive d'équilibre est mesurée et transmise au gardien de contrôle.

## 2. Gardien de contrôle (`AudioQualityGuardianV025.evaluate`, toutes les 50 ms)

### Violations dures → veto + maintien **900 ms**

| Violation | Seuil |
|---|---|
| Crête de sortie écrêtée | `outPeak > 0,999 FS` (strictement ; le plafond dur de l'étage est à 0,998) ou un échantillon de l'instantané ≥ 0,9995 FS |
| True-peak estimé | > **+1,5 dBTP** (interpolation de Hermite ×4 sur l'instantané 256 échantillons) |
| ΔRMS sortie vs entrée (lissé τ 0,4 s) | > **1,8 dB** |
| Δ bande voix/aigus (reste hors basses) | > **2,2 dB** |

Pendant le maintien : directive neutre (`neutral = true`), raison explicite (« traitement neutre (garde qualité) : … »). Le veto est réévalué à chaque tick ; la sortie du veto se fait par la rampe de sortie du directeur.

### Violations souples → composant désactivé au tick suivant

| Violation souple | Seuil | Effet |
|---|---|---|
| Dérive d'équilibre L/R lissée | > **3,5 dB** | `GUARD_FOCUS` : focus = 0, pas de focus de bande |
| Énergie latérale | > **38 %** ou corrélation < **0,02** | `GUARD_WIDTH` : largeur positive = 0, réverb ≤ 0,04 |
| Δ bande basse | > **1,8 dB** | `GUARD_BASS` : gain de basses = 0 |

**3 ticks souples consécutifs** → neutre **500 ms** (puis reprise). Un seul tick souple ne déclenche pas de neutre.

### Seuils et justification

- `DRIFT_LIMIT_DB = 3,5` : le focus maximal théorique de l'étage est ±4,55 dB, mais le directeur ne demande jamais plus de |focus| = 0,62 (±2,8 dB) ; 3,5 dB signale donc une dérive **anormale**, pas le focus voulu.
- `SIDE_LIMIT_PCT = 38 %` : au-delà, près des deux tiers de l'énergie sont latéraux ; élargir encore dégraderait la compatibilité mono.
- `CORR_FLOOR = 0,02` : corrélation quasi nulle → risque d'annulation en mono.
- `RMS_LIMIT_DB = 1,8` et `REST_LIMIT_DB = 2,2` : au-delà, le traitement changerait le niveau ou l'équilibre tonal de façon perceptible.
- `TP_CEILING_DB = +1,5` : marge au-dessus de 0 dBTP pour les crêtes inter-échantillons.
- **Correction pendant la validation v0.25** : au premier passage du banc A/B, le Δ reste brut (différence total − basses) valait jusqu'à −125 dB sur des blocs presque uniquement graves (artefact numérique) et faisait annuler le traitement 60–74 % du temps sur les matériaux à fortes basses ; de même, un seul bloc transitoire à −7 dB (trim de crête sur une attaque forte) déclenchait 900 ms de neutre. Les deux corrections ci-dessus (bandes reconstruites + seuil de 2 % d'énergie, ΔRMS lissé τ 0,4 s) ramènent le veto à ses causes réelles (voir [AB_COMPARISONS_V025.md](AB_COMPARISONS_V025.md) §5) sans toucher aux seuils.

## 3. True-peak estimé — limite connue

L'estimation interpole l'instantané (256 échantillons) par Hermite cubique ×4 (3 points par intervalle, tous les intervalles) et retient le maximum absolu, comparé à la crête d'échantillon.

- **Précision** : sur un sinus fs/4 échantillonné à 45° (échantillons ±0,636, vrai pic 0,9 = −0,92 dBTP), l'estimation donne environ **−2,0 dBTP** (détecte le dépassement inter-échantillon de +1,9 dB, mais sous-estime le pic d'environ 1 dB).
- **Portée** : l'instantané est le **dernier** bloc de 256 échantillons ; un pic inter-échantillon bref entre deux ticks peut passer inaperçu. Le trim de crête de l'étage et le limiteur final 0,97 FS de `EngineCore` restent les garanties principales.
- **Conclusion** : le true-peak est un indicateur de sécurité et de mesure, pas une certification de conformité (pas de mesure unique BS.1770 sur appareil).

## 4. Retour au neutre

- Veto dur → neutre immédiat (directeur : paramètres à 0, `neutral = true`) ; l'étage audio ramène ses paramètres lissés à 0 en ~0,5 s et laisse la queue de réverb s'éteindre jusqu'au silence numérique exact (reset dès que le wet passe sous 3×10⁻⁵).
- 3 ticks souples → neutre 500 ms.
- Observation initiale (1,2 s) et silence → neutre.
- Le gardien ne bloque jamais l'utilisateur : désactiver SMART Immersive remet `setMusicSpatial(null)` → passthrough bit-exact.

## Limites déclarées

- Aucune écoute humaine, aucun test Pixel 6a / Android 16 : les seuils sont des garde-fous numériques, pas une validation perceptuelle.
- Les seuils (38 %, 1,8 dB, 3,5 dB, +1,5 dBTP) sont des choix de conception, pas le résultat d'une étude d'écoute.
- Le gardien de contrôle échantillonne la télémétrie toutes les 50 ms ; il peut manquer un événement très bref.
