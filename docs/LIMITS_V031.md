# Limites restantes et points non vérifiés — v0.31.0-alpha01

Date : 30 décembre 2026.

## 1. Validation humaine et matérielle — NON réalisée

- **Aucune écoute humaine** n'a été effectuée. Les résultats sont des mesures JVM et des WAV générés ; « perceptible à l'écoute », « plus agréable », « voix stable » ne sont **pas validés humainement**.
- **Aucun test sur Pixel 6a ni Android 16**, aucun émulateur, aucun test instrumenté, **UI non vue**. La compatibilité, la latence réelle, la consommation CPU/batterie, la mémoire RSS et la chauffe sur appareil ne sont pas mesurées. Les temps réels (27–33×) et la mémoire (+19,4 Mo de tas JVM) sont des mesures **desktop JVM**, pas des garanties mobiles.
- **Morceaux de référence non testés** car non disponibles : *I Really Want to Stay at Your House* (Cyberpunk OST), *Grand Blue — Opening 1* (Hikaru Nara), *Black Sorrow* (Alien Stage). Substituts : signaux synthétiques et extraits libres du dépôt. Protocole d'écoute fourni dans [AB_COMPARISONS_V031.md](AB_COMPARISONS_V031.md).
- **Sources externes** (YouTube, Musicolet) : non testées sur appareil ; le chemin temps réel et l'absence de permission Internet sont conservés dans le code.

## 2. Spatialisation

- `BinauralExpansionUnitV031` est un modèle **paramétrique** (ILD, ITD, ombre, air, élévation), **pas une HRTF mesurée**. Aucun rendu binaural réel avant/arrière n'est revendiqué ; `FRONT_BACK` repose sur distance + absorption + niveau, pas sur une convolution directionnelle.
- Pas de **séparation de sources** réelle : la « voix » est la bande 180–1400 Hz et le noyau sec contient toute la musique sans basses. Les mouvements différenciés par couches sont des mouvements **par bandes** (corps/aigu/air), pas par instrument.
- L'azimut moyen augmente modérément (+3 à +14 % sur 9 items) ; sur `structured_track`, l'azimut CINEMATIC est quasi égal à V030. Le gain d'immersion vient surtout de l'orbite, de l'air, de la largeur et de la vitesse des gestes : **à confirmer à l'écoute**.
- Sur masters saturés (`brickwall_pop`, `electronic_dense`), le garde-fou wet agit 68–77 % des blocs (jusqu'à −6 dB, plancher 0,5) : la spatialisation est fortement réduite pour protéger la stabilité. Compromis assumé, mais l'immersion peut y être inférieure à V030 en amplitude perçue.

## 3. Voix et basses

- **Voix CINEMATIC / DREAMSCAPE moins stable que V030** sur le panneau : p05 −1,54/−1,83 dB vs −0,85/−0,87 dB ; pas vocal max moyen 3,44/3,55 dB vs 2,47/2,78 dB. Reste dans les seuils V030, mais la priorité « voix stable » n'est pas entièrement atteinte.
- Pire cas : `electronic_dense` CINEMATIC `voice_band_delta_min ≈ −1,95 dB` ; `hot_bass_voice` DREAM −2,02 dB ; `brickwall_pop` DREAM p05 −4,14 dB (source déjà très compressée).
- **Basses** : le tasseur de transitoires agit sur 82,4 % des blocs de `brickwall_pop` (max −1,92 dB) ; ce n'est pas une coupure statique mais l'effet cumulé sur master saturé reste à écouter. Aucun boost ni atténuation statique (`bassTrimDb = 0`).
- Le trim de noyau sec (`coreGuard`) est **désactivé** (`CORE_GUARD_FLOOR = 1.0`) car il dégradait la voix ; la crête pré-limiteur peut donc atteindre 1,54 FS sur `brickwall_pop` et c'est le limiteur qui garantit 0,970.

## 4. Garde-fou de saturation

- Seuils **diagnostiques et correctifs dans l'étage** : 1,03 FS pré-limiteur, plancher wet 0,5, tasseur basses 0,88/0,80, GR avertissement 3/5 dB, Δ voix/basses −1,5/−3,0 dB. Ils sont justifiés mais **non validés à l'écoute**.
- L'estimation inter-échantillon est une **moyenne des échantillons adjacents**, pas un true-peak 4× ; elle peut sous-estimer certains dépassements.
- Le système n'est pas un limiteur absolu : la crête pré-limiteur dépasse 1,0 FS sur les masters chauds et le limiteur aval travaille encore 2–4 dB.
- La **dynamique** n'a pas été remesurée comme métrique dédiée en V031 ; la baisse de GR limiteur est un indice favorable, pas une preuve de conservation de la dynamique.
- Sur `brickwall_pop`, GR reste 2,8–3,0 dB malgré le garde-fou : la source est saturée par construction.

## 5. Intelligence musicale et SSSCORE2

- `MusicAnalysisEngineV030` est réutilisé sans modification : heuristiques non calibrées sur morceaux commerciaux, retards ~1–2 s, biais INTRO < 14 s, instruments souvent UNKNOWN.
- **Analyse préalable plus riche non implémentée** : l'analyseur SSSCORE2 n'émet pas de zones de protection vocale, de zones d'adaptation des basses, d'intensité spatiale planifiée ni de mouvements prévus détaillés. Il influence réellement la scène via sections/transitions/gestes/événements/anticipation de drop (test dédié), mais le cahier des charges V0.31 sur ce point n'est **pas complet**.
- YouTube/Musicolet : temps réel seulement, non testés.

## 6. Recherche open source

- **Recherche web en ligne indisponible le 30 décembre 2026** : licences, dates de maintenance et compatibilités Android sont documentaires et **à revérifier en ligne** avant toute intégration. Aucune bibliothèque ajoutée (voir [OPEN_SOURCE_AUDIO_V031.md](OPEN_SOURCE_AUDIO_V031.md)).

## 7. Processus de publication

- La création de PR GitHub a échoué en v0.30 avec HTTP 403 (jeton sans `pull_requests: write`) ; si l'erreur se reproduit, l'intégration se fait par merge `--no-ff` sur `main` (documentée dans la fiche de release), sans force-push ni réécriture de branche.
- Aucune validation lint, aucun test instrumenté, aucun test de charge longue durée.

## 8. Ce qui reste expérimental

- Les nouveaux gestes `ORBIT_FULL`, `ELLIPSE`, `SPIRAL_UP`, `SPIRAL_DOWN`, `FRONT_BACK` et les pondérations par mode V031.
- La rampe intra-bloc du garde-fou wet et le tasseur de basses.
- Les plages de `BinauralExpansionUnitV031` (notamment ombre 3,5 kHz, ITD 0,65 ms, bed 0,06) : peuvent être plus directionnelles que confortables sur certains casques.
- Le profil `DREAMSCAPE_ORGANIC` et la différenciation DREAMSCAPE/CINEMATIC à l'oreille.
