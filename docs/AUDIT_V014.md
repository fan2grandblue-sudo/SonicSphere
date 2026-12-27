# AUDIT V0.14 — COUPURES ET GRÉSILLEMENTS SMART IMMERSIVE

## 1. Base de travail

- Branche : `v0.9.0-alpha01`, HEAD au départ `3bc839b` (v0.13.0-alpha01).
- Version cible : `0.14.0-alpha01` (versionCode 21).
- Aucune modification non commitée au départ.
- Appareil physique Pixel 6a / Android 16 : NON disponible dans cet environnement. Aucune validation physique n'a été faite.

## 2. Chemin audio examiné

PcmDspStage (blocs 1024 à 48 kHz) → EngineCore.render → SmartEngine (thread de contrôle, tick 50 ms) → EngineHub.setParams → EngineCore.setParams → compile() → pendingPlan.

## 3. Cause réelle identifiée

`EngineCore.needsSwapFade(old, new)` déclenchait un **fondu de sortie vers zéro (4 ms) + swap de plan + `limiter.reset()` + 64 échantillons de silence (lookahead) + fondu d'entrée (4 ms)** dès que :

- la liste des types d'effets actifs changeait (`activeTypes`), ou
- le nombre de couches spatiales changeait (`spatial.size`).

Or SMART Immersive active et coupe en boucle ses couches artistiques (`art_space`, `art_envelop`, `art_motion`, `art_ambience`, `art_relief`, `art_proximity`, `art_voice`, `art_air`, `art_warmth`) via des verrous d'hystérésis. Chaque bascule changeait donc `activeTypes`/`spatial.size` et déclenchait un fondu vers le silence complet, répété à chaque adaptation. C'est la source des coupures/grésillements entendus sur appareil.

Autres points examinés :
- Underruns AudioTrack / taille de buffer : non modifiés (262 144 octets, 48 kHz).
- Allocations sur le thread audio : aucune dans `render()` (buffers préalloués).
- Synchronisation bloquante : `EngineCore` ne verrouille pas le thread audio ; `setParams` compile sur le thread de contrôle.
- Changements de taux/format : inchangés.
- Saturation CPU : non mesurable sans appareil.

## 4. Correction implémentée

1. `needsSwapFade` ne déclenche plus le fondu que pour un vrai changement de chemin de sortie : `bypass` ou `loudnessMatch`. Ajouter/retirer un effet ne coupe plus le signal.
2. Les mixes des effets sont lissés et ramenés par échantillon dans le bloc (rampe linéaire sur le bloc), avec conservation du plan précédent pendant la décroissance : spatial, immersive, ambisonics, reverb, haas, widener, crossfeed, bass, gains de tone.
3. Les états internes des effets sont conservés (pas de reconstruction de chaîne, pas de reset du limiteur).
4. Compteurs de diagnostic ajoutés : `planSwaps`, `swapFades`, `limiterResets`, `maxBlockNanos`.

## 5. Références open source étudiées

- Oboe (Apache 2.0, Google) : référence faible latence AAudio/OpenSL. Non intégré : Sonic Sphere utilise AudioTrack/Media3 en Kotlin ; migration native hors périmètre, gain non démontré.
- MWEngine (référence architecture Android native, licence à vérifier) : aucune intégration.
- Nagare DSP : pistes d'optimisation ; aucun code repris.
- AudioTrack / Media3 AudioProcessor : comportement conservé ; aucune API cachée.

Aucune dépendance ajoutée.

## 6. Ce qui n'est PAS fait

- Aucune validation sur Pixel 6a (underruns réels, écoute, CPU, batterie).
- Aucune mesure matérielle avant/après.
