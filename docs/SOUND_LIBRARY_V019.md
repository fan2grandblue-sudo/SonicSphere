# Bibliothèque de sons et textures — v0.19.0-alpha01

**Source unique :** synthèse procédurale originale écrite pour Sonic Sphere (sinusoïdes, bruit filtré, enveloppes). Aucun échantillon enregistré, aucun fichier tiers, aucun téléchargement. **Licence : Apache-2.0 (Sonic Sphere)** — aucune attribution tierce requise, aucune restriction commerciale. Les sons sont générés en temps réel à 48 kHz, stéréo, sans allocation dans le thread audio.

> **SHA-256 / fichier :** sans objet — aucun fichier audio n'est embarqué ; le code de synthèse est dans `core/atmosphere/AtmosphereEngine.kt` (empreinte du code : voir le commit de release). La colonne « Niveau intégré » donne le plafond de crête FS par style (Director / Cinematic / Dreamscape) ; la cible réelle est `score × plafond du style × (0,58 + 0,42 × confiance)`.

## 1. Textures (12, durables, fondu ~0,8 s, arrêt immédiat au bypass)

| ID | Nom | Catégorie | Type DSP | Bande | Crête base | Cohérence | Masque voix | Tags | Niveau intégré | Filtre / caractère | Spatialisation | Provenance |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| `sub_drone` | Nappe profonde | Nappes profondes | SUB_DRONE | 45–140 Hz | 0,70 | 0,95 | Non | profond, sub, chaud | 0,10/0,22/0,27 FS | Sinusoïdes 55/82,5/110 Hz, LFO 0,07 Hz ; ≤ 220 Hz | Large centré | Synthèse originale, graine fixe |
| `air_sheen` | Voile d'air | Textures aériennes | AIR_SHEEN | 5 500–12 000 Hz | 0,35 | 0,70 | Non | aérien, souffle, brillant | 0,10/0,22/0,27 FS | Bruit filtré aigu (différence de passe-bas) | Stéréo large corrélée | Synthèse originale |
| `night_haze` | Brume nocturne | Atmosphères mystérieuses | NIGHT_HAZE | 1 400–3 800 Hz | 0,28 | 0,80 | **Oui** | mystérieux, brume, nuit | 0,10/0,22/0,27 FS | Bruit filtré + modulation 0,13 Hz | Stéréo enveloppante | Synthèse originale |
| `distant_choir` | Chœur lointain | Sons cinématographiques | DISTANT_CHOIR | 220–660 Hz | 0,42 | 0,90 | **Oui** | chœur, cinématique, voix | 0,10/0,22/0,27 FS | Partiels 261,6 Hz + vibrato 4,2 Hz | Chœur large centré | Synthèse originale |
| `cinema_strings` | Cordes de tension | Sons cinématographiques | CINEMA_STRINGS | 110–900 Hz | 0,42 | 0,86 | **Oui** | cordes, tension, drame | 0,10/0,22/0,27 FS | Additif 110/164,8/220 Hz + vibrato 0,21 Hz ; passe-bas 900 Hz | Grande scène, côté indépendant | Synthèse originale |
| `deep_brass` | Cuivres profonds | Sons cinématographiques | DEEP_BRASS | 55–520 Hz | 0,48 | 0,93 | Non | cuivres, ample, puissant | 0,10/0,22/0,27 FS | Additif 55/82,5/110/165 Hz, souffle lent | Large centré | Synthèse originale |
| `tension_riser` | Nappe montante | Transitions | TENSION_RISER | 146–1 800 Hz | 0,36 | 0,82 | **Oui** | montée, tension, suspense | 0,10/0,22/0,27 FS | Battements 146,8/155,6 Hz + bruit filtré, enveloppe lente | Stéréo corrélée, côté indépendant | Synthèse originale |
| `crystal_chimes` | Cristaux cristallins | Textures cristallines | CRYSTAL_CHIMES | 1 800–8 500 Hz | 0,30 | 0,62 | Non | cristallin, onirique, cloches | 0,10/0,22/0,27 FS | Partiels 1 568/2 093/2 637/3 136 Hz, scintillement 0,07 Hz | Stéréo scintillante, côté indépendant | Synthèse originale |
| `organic_breath` | Souffle organique | Ambiances organiques | ORGANIC_BREATH | 280–2 400 Hz | 0,34 | 0,78 | **Oui** | organique, souffle, vivant | 0,10/0,22/0,27 FS | Bruit filtré passe-bande, respiration 0,11 Hz | Stéréo naturelle | Synthèse originale |
| `ethereal_choir` | Chœur éthéré | Atmosphères mystérieuses | ETHEREAL_CHOIR | 300–1 400 Hz | 0,36 | 0,68 | **Oui** | éthéré, chœur, flottant | 0,10/0,22/0,27 FS | Partiels 329,6/392/493,9 Hz, vibrato 3,6 Hz, air | Stéréo large douce, côté indépendant | Synthèse originale |
| `nocturnal_pad` | Nappe nocturne | Nappes profondes | NOCTURNAL_PAD | 65–420 Hz | 0,44 | 0,90 | Non | nuit, contemplatif, profond | 0,10/0,22/0,27 FS | Accord doux 73,4/110/174,6 Hz, LFO 0,05 Hz | Large centré | Synthèse originale |
| `sub_pulse` | Pulsation profonde | Nappes profondes | SUB_PULSE | 38–90 Hz | 0,55 | 0,98 | Non | sub, pulsation, discret | 0,10/0,22/0,27 FS | Sinusoïde 41,2 Hz, pulsation 0,35 Hz | Mono-centre | Synthèse originale |

**Protection Voice Anchor :** les textures `masksVoice` sont rétrogradées (score ×0,05) **avant** la sélection ; les styles Cinematic/Dreamscape gardent des textures non masquantes (cordes/cuivres/sub/aigu ou cristaux/souffle non masquant). Un mix dense (richesse ≥ 86 %) réduit l'intensité de 28 %.

## 2. Événements ponctuels (10, sans clic, centrés, un à la fois)

| ID | Nom | Catégorie | Durée | Crête | Styles | Provenance |
|---|---|---|---|---|---|---|
| `evt_chime` | Carillon doux | Accents | 2,6 s | 0,16 FS | Historique (v0.18) | Sinusoïdes D5/A5/D6, enveloppe 120 ms / 0,9 s |
| `evt_air_swell` | Nappe d'air | Transitions | 2,8 s | 0,15 FS | Historique (v0.18) | Sinusoïdes A3/E4/A4 + vibrato |
| `evt_sparkle` | Étincelle | Accents | 2,4 s | 0,13 FS | Historique (v0.18) | Partiels E6/A6/E7 + scintillement 5,5 Hz |
| `evt_soft_impact` | Impact doux | Impacts doux | 3,0 s | 0,20 FS | CINEMATIC (drop) | Sub 58→34 Hz + bruit filtré, attaque 60 ms |
| `evt_cinematic_swell` | Montée cinématographique | Transitions | 3,6 s | 0,18 FS | CINEMATIC (refrain, rupture, pont, début) | Accord cuivré 146,8/220/293,7/440 Hz |
| `evt_cinematic_riser` | Riser de montée | Transitions | 3,2 s | 0,16 FS | CINEMATIC (montée) | Balayage 70→340 Hz + bruit filtré, crescendo |
| `evt_crystal_shower` | Pluie de cristaux | Textures cristallines | 3,6 s | 0,14 FS | DREAMSCAPE (refrain, fin de phrase) | Partiels 1 568–3 136 Hz, scintillement lent |
| `evt_dream_sweep` | Balayage onirique | Atmosphères mystérieuses | 3,8 s | 0,13 FS | DREAMSCAPE (drop, montée, pont) | Balayage 196→306 Hz + souffle filtré |
| `evt_organic_bloom` | Éclosion organique | Ambiances organiques | 3,6 s | 0,13 FS | DREAMSCAPE (rupture, début, transition sombre) | Accord 130,8/196/261,6 Hz + respiration |
| `evt_cinematic_mark` | Marque cinématographique | Accents | 1,8 s | 0,10 FS | CINEMATIC (fin de phrase) | Sinusoïdes 220/330/440 Hz, attaque 80 ms |

**Identité et anti-répétition :** chaque style possède sa propre liste d'événements ; deux événements consécutifs ne sont jamais identiques (rotation automatique) ; cooldown 8 s (CINEMATIC) / 10 s (DREAMSCAPE) ; aucun événement sans `MusicalEvent` détecté (drop, montée, refrain, rupture, pont, transition, fin de phrase, début/reprise). DIRECTOR n'émet jamais d'événement.

## 3. Espace et mouvement

| Style | Espace (retard / feedback / croisement / mix) | Mouvement |
|---|---|---|
| DIRECTOR | Aucun | Aucun |
| CINEMATIC | 0,21 s / 0,26 / 0,10 / 0,16 | Aucun |
| DREAMSCAPE | 0,43 s / 0,40 / 0,16 / 0,28 | ±0,14 à 0,045 Hz, gains `sqrt(1 ± pan)` : moyenne L/R nulle sur un cycle de 22,22 s |

## 4. Contrôle des crêtes et headroom

- Plafond de style appliqué au mixeur : **0,10 / 0,22 / 0,27 FS** ; lissage du plafond sur ~1,5 s lors d'un changement de style (premier réglage immédiat).
- Limiteur doux `room × tanh(x / room)` sur le bus ; arrêt immédiat (`setEnabled(false)`) vide les tampons et le délai d'espace.
- `EngineCore` mesure le pic du lit et du morceau, applique un ducking (attaque ~10 ms, relâchement ~140 ms) pour que `musique × duck + lit ≤ 0,97 FS`, puis borne la sortie à **0,985 FS**.
- Bypass A/B : bus silencieux, signal original bit-à-bit (test historique conservé).
- Les fondus d'entrée/sortie et le crossfade de 0,8 s évitent les clics ; aucun gain général n'est modifié.
