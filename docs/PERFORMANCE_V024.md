# Performances — Sonic Sphere v0.24.0-alpha01

**Date :** 28 décembre 2026 (UTC) · **Périmètre :** banc JVM hors ligne `V024BenchQcTest.benchPerformanceOfflineJvm` et `V024StageTest.v024AudioThreadRenderPathAllocatesAlmostNothing`.
**Sortie brute :** [docs/measurements/v024/performance_v024.csv](measurements/v024/performance_v024.csv) (42 lignes).

> **Ce n'est pas une mesure sur appareil.** Les mesures sont prises sur la **JVM du runner cloud** (VM Linux partagée, OpenJDK 17), pas sur un Pixel 6a sous Android 16, pas en temps réel, pas avec un profileur ART. Les maxima (p99, max) incluent les pauses de la VM partagée et du ramasse-miettes : ils ne reflètent pas le comportement d'un téléphone. Aucune mesure de chauffe, de batterie, de latence de sortie audio ni de mémoire native n'a été faite.

## 1. Protocole

- Moteur réel `EngineCore.render()` à **48 kHz**, blocs de **256 échantillons** (5,33 ms → budget d'un bloc = **5 333,3 µs**), 1 875 blocs par scénario (= 10 s), 3 passages de chauffe avant mesure.
- 4 scénarios : **étage seul OFF** (aucun cue, seul le rendu du moteur + télémétrie) ; **CINÉMATIQUE typique** (1 cue toutes ~1,7 s, pic 2 voix) ; **CINÉMATIQUE stress** (1 cue tous les 45 blocs = ~233 ms, pic **8 voix** = polyphonie maximale) ; **DREAMSCAPE typique** (1 cue / 1,6 s, pic 3 voix).
- Mesures : temps **mur** par bloc (`wall_avg`, p95, p99, max), temps **CPU agrégé** de la boucle (`cpu_avg`), **octets alloués par bloc** (compteur du thread, `ThreadMXBean.getThreadAllocatedBytes`), pic de voix, tas JVM.
- Les cues de stress couvrent les 20 moteurs (dont `PAD`, `STRING`, `GLASS`, `CHIME`).

## 2. Résultats (run vert du 29/12/2026, 01:33 UTC)

| Scénario | Moyenne mur (µs/bloc) | Moyenne CPU (µs/bloc) | % du budget (moyenne) | p95 (µs) | p99 (µs) | Max (µs) | Alloc. (octets/bloc) | Voix pic |
|---|---|---|---|---|---|---|---|---|
| Étage seul OFF | **34,2** | 34,6 | 0,6 % | 49,7 | 60,5 | 88,9 | **0,2** | 0 |
| CINÉMATIQUE typique | **420,6** | 422,7 | 7,9 % | 808,5 | 2 534 | 7 008 | 276 | 2 |
| CINÉMATIQUE stress (8 voix, 1 cue/233 ms) | **665,9** | 667,5 | 12,5 % | 902,6 | 2 990 | 12 604 | 513 | 8 |
| DREAMSCAPE typique | **568,1** | 569,7 | 10,7 % | 1 003 | 4 789 | 49 614 | 284 | 3 |

Tas JVM utilisé en fin de banc : 218,6 Mo / 512 Mo (tas maximal, avec le chargement des classes de test et le moteur ONNX de l'application ; **sans rapport avec l'empreinte mémoire de l'application sur Android**).

**Variabilité d'un run à l'autre (même code, même VM)** : les moyennes observées sur les runs successifs de la même journée vont de **34 à 115 µs/bloc** (OFF) et de **420 à 953 µs/bloc** (CINÉMATIQUE typique/stress). Les p99 et max varient dans le même rapport (pauses de la VM partagée, compilation JIT à chaud, ramasse-miettes). Seule conclusion solide : **la moyenne reste à 6–18 % du budget de 5 333 µs et le p95 sous 1 600 µs** sur cette machine.

## 3. Allocations sur le fil de rendu

- **Étage seul OFF** : 0,2 octet/bloc (quasi nul ; quelques objets de télémétrie du harnais).
- **Étage actif** : **276 octets/bloc** (typique) à **513 octets/bloc** (8 voix). Ce n'est **pas zéro strict**. L'assertion du test est `< 1 024` octets/bloc. Les tampons de travail de `SpatialStageV024` (mono, panL, panR, send, dryL/R, wetL/R, pose) et de `SpatialPannerV024` (anneau de retard) sont préalloués ; les octets restants proviennent du chemin d'appel par bloc (télémétrie / objets éphémères du harnais ou du moteur, non isolés ligne à ligne ici).

**Conséquence honnête** : le chemin de rendu n'est pas prouvé « zéro allocation » en v0.24. À 48 kHz, 300–500 octets/bloc représentent ~0,15 Mo/s : le risque de pause GC est faible mais **non mesuré sur ART**. C'est un point à vérifier avec Android Studio Profiler / Perfetto sur Pixel 6a avant de conclure au temps réel dur (protocole : [TEST_PROTOCOL_V024.md](TEST_PROTOCOL_V024.md) §5).

## 4. Autres points de performance

- **Contrôle (fil de contrôle, hors fil audio)** : l'analyseur de profil (`MusicProfileAnalyzerV024`), le détecteur v0.23 et le directeur v0.24 tournent dans `SmartEngine.tick()` (thread de contrôle), pas dans `render()`. Le coût de `tick()` n'a pas été chronométré séparément en v0.24 ; en v0.23 la latence de déclenchement mesurée au banc était 0–62 ms, elle est de **20–60 ms** en v0.24 (`ab_summary.csv`).
- **Mémoire des sons** : aucun échantillon audio embarqué pour la scène (synthèse procédurale, 59 sons, 20 moteurs) ; la bibliothèque est du code, pas des données.
- **`render_realtime_x`** (banc A/B, 24 kHz, temps de rendu total ÷ durée d'audio) : 17,6–101,4 selon le matériau (min. 101,4 en CINÉ, 25,7 en DREAM ; un facteur < 1 signifierait un rendu plus lent que le temps réel — **aucun** matériau n'est concerné sur cette VM).
- **Aucune mesure** : latence de sortie audio (AudioTrack), chauffe, batterie, mémoire native/ART, comportement en arrière-plan, Bluetooth, appels.

## 5. Ce qu'il faut vérifier sur Pixel 6a / Android 16

Voir [TEST_PROTOCOL_V024.md](TEST_PROTOCOL_V024.md) §5 : `dumpsys meminfo` et compteur d'allocations (Perfetto `art` / `heapprofd`) pendant 10 min de DREAMSCAPE, sous-charges avec écran éteint, température batterie (`dumpsys battery`), `dumpsys media.audio_flinger` (under-runs), et latence de sortie. Ces mesures n'ont **pas** été faites ici.
