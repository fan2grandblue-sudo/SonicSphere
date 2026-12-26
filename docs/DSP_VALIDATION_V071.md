# Sonic Sphere v0.7.1-alpha01 — Validation DSP

Date: 26/12/2026. Tests reproductibles : `app/src/test/java/com/sonicsphere/core/engine/DspValidationTest.kt`
(11 tests, JVM, 48 000 Hz, blocs de 256 frames, `EngineCore` seul sans Media3). Les valeurs
ci-dessous sont celles imprimées par les tests (`[dsp]`) lors de l'exécution du 26/12/2026 ;
les mesures de performance varient de quelques pourcents selon la machine.

## 1. Ce qui a été audité (code)

- **Chaîne** : conversions entrée (mono dupliqué / stéréo) → tonal (basses adaptatives, enhancer,
  EQ 10 bandes, tone stack) → spatial (blend de SpatialUnits, Immersive, Ambisonics, dry) →
  réverbération/Haas → widener/crossfeed → dynamique (compresseur, night, loudness, adaptatif) →
  gain master lissé → limiteur look-ahead 64 échantillons, plafond 0,97 → A/B égalisé en loudness.
- **Précision** : tout en `Float` (IEEE 754 simple précision), pas de conversion intermédiaire en
  entier sur le chemin Media3 ; le chemin `AudioTrack` interne convertit en PCM 16 bits seulement
  en repli si PCM float est refusé.
- **NaN/Inf** : chaque étage borne ou remplace les valeurs non finies ; le limiteur et le gain
  master sont lissés ; les filtres biquad sont réinitialisés sur changement de plan.
- **Transitions** : tout changement de plan passe par un fondu 4 ms → maintien 64 échantillons →
  fondu 4 ms (fondu croisé entre ancien et nouveau plan).
- **Allocations** : `EngineCore.render` n'alloue pas en régime établi (audit du code : tampons
  préalloués, aucun objet/collection créé dans le chemin, `computePose` écrit dans un tableau de
  3 floats réutilisé). La mesure d'allocation par thread (`ThreadMXBean`) n'était pas disponible
  sur le JVM de test — non mesurée, donc non revendiquée.
- **Latence du moteur** : limiteur look-ahead 64 échantillons (1,33 ms à 48 kHz) + lissage des
  paramètres ; la latence totale de sortie dépend de l'`AudioTrack`/Bluetooth (non mesurée).
- **Sample rate** : les tests forcent 48 kHz ; `DspAudioProcessor` rééchantillonne les sources
  avant le DSP.

## 2. Bypass (toutes couches désactivées) — copie bit-exacte

Entrée = sortie après le fondu de transition, pour sinus, stéréo, bruit blanc, impulsion, basses,
transitoires (`bypassIsBitExactAt48kForEverySignalType`).

| Signal (187 blocs) | Blocs non exacts | Dernier bloc non exact |
|---|---|---|
| Sinus 1 kHz | 4 | 3 |
| Stéréo | 4 | 3 |
| Bruit blanc | 4 | 3 |
| Impulsion | 1 | 0 |
| Basses | 4 | 3 |
| Transitoires | 0 | — (exact dès le premier bloc) |

Le bypass est donc exact après ≤ 4 blocs (≈ 21 ms), y compris quand l'impulsion de transition
est dans le premier bloc.

## 3. Gain master et niveau de sortie

| Test | Résultat mesuré |
|---|---|
| Sinus 1 kHz, gain 0 dB | −0,000000000003 dB (transparent) |
| Gain +6 dB | +5,9998 dB |
| Gain −6 dB | −5,9997 dB |
| Sinus 0,6 + gain +12 dB + intensité 1,5 | peak **0,970**, RMS 0,685 — le plafond limiteur 0,97 tient, pas d'écretage |
| Sinus faible 0,003 (−50 dBFS), 3D / 8D / 360 | RMS 0,00149 / 0,00105 / 0,00142 (gain −3,05 / −6,10 / −3,50 dB), réduction limiteur **0,0 dB** |
| Bruit blanc, peak max tous modes | 0,616 (360, +2,89 dB de gain) ; 0,172–0,184 hors 360 |
| Empilement lourd (+6 dB, intensité 1,5) | peak 0,555 — pas de saturation |

Le gain de 0 dB est transparent à 3·10⁻¹² dB près. Le limiteur n'agit pas sur les signaux
faibles et plafonne les signaux forts sans dépasser 0,97.

## 4. Bruit blanc (niveau 0,1 par canal)

| Mode | Peak | RMS | Gain vs entrée |
|---|---|---|---|
| 3D | 0,165 | 0,0676 | −6,59 dB |
| 4D | 0,173 | 0,0450 | −10,12 dB |
| 8D | 0,184 | 0,0364 | −11,96 dB |
| 16D | 0,140 | 0,0343 | −12,48 dB |
| 360 | 0,616 | 0,2011 | +2,89 dB |

Les modes 4D/8D/16D atténuent le bruit large bande de 10 à 12,5 dB (ombrage HRTF, crossfeed,
mélange avec la voie sèche) ; 360 l'augmente de 2,9 dB (lift aérien + réflexions). Aucun mode ne
dépasse 0,62 en crête. Ce sont des choix de rendu, pas des normalisations : l'utilisateur règle le
niveau avec le gain master.

## 5. Distorsion harmonique (THD, sinus 93,75 Hz, FFT)

| Mode | THD |
|---|---|
| Référence sans couche | 0,0001 % |
| 3D | 0,0001 % |
| 4D | 0,0523 % |
| 8D | 0,0882 % |
| 16D | 0,0251 % |
| 360 | 0,0058 % |

La référence et le mode 3D sont au plancher de mesure. En 4D/8D/16D, le « mouvement » module
l'amplitude et la phase (ombrage HRTF, panoramique tournant), ce que la FFT sur une fenêtre fixe
lit comme des raies latérales ; ce n'est pas de la distorsion d'écretage (aucun dépassement de
0,97, aucun étage non linéaire actif à ce niveau). Valeur maximale mesurée : **0,088 %**, très
en dessous d'un seuil audible de 0,5–1 %.

## 6. Impulsion et transitoires

| Mode | Impulsion : peak | Queue (100 derniers ms de 2 s) |
|---|---|---|
| 3D | 0,491 | 0,0 |
| 4D | 0,453 | 0,0 |
| 8D | 0,460 | 8,2·10⁻⁸ |
| 16D | 0,330 | 1,0·10⁻⁷ |
| 360 | 0,887 | 2,6·10⁻⁷ |

La traîne mesurée est nulle ou < −130 dBFS : pas de réverbération persistante en 3D/4D, résidus
négligeables en 8D/16D/360 (la réverbération 360 est réglée à zéro dans ce test).

Transitoires (5 rafales de 40 ms, 1 kHz, à 0,9 s d'intervalle, mesure 0,9 s après la dernière) :
peaks 0,465 (16D), 0,616 (8D), 0,668 (360) ; queue résiduelle ≤ 0,008 (360, ≈ −42 dBFS) —
réverbération/halo attendu du mode 360, pas un artefact instable.

## 7. Basses (60–180 Hz) — compatibilité mono

| Mode | Peak | Gain RMS | Gain grave replié en mono | Corrélation L/R large bande | DC |
|---|---|---|---|---|---|
| 3D | 0,365 | −2,54 dB | −2,54 dB | 1,000 | 1,6·10⁻¹⁰ |
| 4D | 0,380 | −5,06 dB | −6,89 dB | 0,934 | 1,4·10⁻⁴ |
| 8D | 0,358 | −7,16 dB | **−11,27 dB** | **−0,197** | 1,1·10⁻⁵ |
| 16D | 0,273 | −7,29 dB | −7,85 dB | 0,959 | 3,4·10⁻⁵ |
| 360 | 0,461 | −1,24 dB | −1,29 dB | 0,993 | 9,0·10⁻⁵ |

Limite documentée : en **8D**, le mouvement orbital s'applique aussi au grave et la réverbération
oppose les canaux ; sur un contenu riche en basses, la sommation mono perd ≈ 11 dB de grave et la
corrélation L/R large bande devient négative. 4D perd ≈ 7 dB en mono. 3D, 16D et 360 conservent
un grave centré et une bonne compatibilité mono. Ce n'est pas un défaut de stabilité
(aucun NaN, pas de dépassement), mais une limite de rendu à connaître pour une écoute sur
haut-parleur mono ou en sommation mono ; aucune retouche n'a été faite sans écoute réelle.

## 8. Réponse fréquentielle (mode 3D, balayage par sinus, gain vs entrée)

| Fréquence | 125 Hz | 250 Hz | 500 Hz | 1 kHz | 2 kHz | 4 kHz | 8 kHz |
|---|---|---|---|---|---|---|---|
| Gain | −2,57 dB | −2,72 dB | −3,17 dB | −3,84 dB | −3,30 dB | −3,78 dB | −4,46 dB |

Réponse régulière (variation ≈ 2 dB de 125 Hz à 8 kHz), sans bosse ni creux supérieur à ±1 dB
autour de la pente moyenne. La pente globale négative (≈ −3 à −4,5 dB) correspond au mélange
voie directe + spatial et à l'ombrage HRTF ; le gain master la compense.

## 9. Stabilité

- Aucun NaN ni Inf sur tous les signaux, modes, gains (+12 dB, intensité 1,5) et empilements.
- Aucun écrêtage : peak maximal observé **0,970** (plafond du limiteur), ≤ 0,97 après le limiteur.
- Impulsion, transitoires, bruit, basses : sortie bornée, traîne nulle ou négligeable.
- Mode 8D : corrélation L/R négative sur basses (voir §7), pas une instabilité.

## 10. Performance moteur (JVM, `EngineCore.render` seul, 48 kHz)

Machine de test : JVM du build (HotSpot, JDK 17), après échauffement. Un bloc = 256 frames =
5,33 ms de temps réel. Mesure par `System.nanoTime` sur des milliers de blocs. Deux exécutions
le même jour montrent la variabilité de la VM partagée :

| Mode | Run A (classes isolées) ms/bloc · % temps réel | Run B (suite complète) ms/bloc · % temps réel |
|---|---|---|
| 3D | 0,043 · 0,80 % | 0,093 · 1,74 % |
| 4D | 0,031 · 0,58 % | 0,099 · 1,86 % |
| 8D | 0,039 · 0,73 % | 0,113 · 2,12 % |
| 16D | 0,063 · 1,19 % | 0,142 · 2,66 % |
| 360 | 0,032 · 0,60 % | 0,153 · 2,87 % |

Ordre de grandeur : **0,03–0,15 ms par bloc, soit 0,6–2,9 % d'un cœur** pour le moteur DSP
seul sur JVM de bureau (le mode 16D est le plus coûteux, le mode 360 dépend de la charge).
La consommation réelle sur Pixel 6a (CPU ARM, autres étages, décodeur, interface) est **non
mesurée** et sera supérieure ; voir le protocole dans `AUDIO_DEVICE_COMPATIBILITY_V071.md` §6.

## 11. Limites et réserves

- Mesures JVM uniquement : pas de validation à l'écoute, pas de mesure sur appareil réel.
- La mesure des allocations en régime établi n'a pas pu être exécutée (API indisponible sur le
  JVM de test) : l'absence d'allocation repose sur l'audit du code, pas sur une mesure.
- Le THD des modes à mouvement (4D/8D/16D) inclut la modulation spatiale ; il faudrait une
  analyse temps-fréquence pour séparer strictement modulation et distorsion.
- Aucun changement de gain, de seuil ou de courbe n'a été apporté : la validation n'a révélé
  aucun défaut fonctionnel justifiant une modification du DSP (règle : pas de retouche sans
  écoute réelle).
