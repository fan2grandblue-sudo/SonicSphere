# AUDIT V0.15 — ÉTAT DU DÉPÔT ET DE LA V0.14

Date : 2026-12-27. Base : branche `v0.9.0-alpha01`, commit `3d93d37` (v0.14.0-alpha01).

## Branche et divergences

- `origin/main` dernier commit : `95da1de` (v0.8.0), soit **58 commits d'avance** de la branche de travail ; `main` ne contient pas les v0.9 à v0.14. Aucune fusion dans `main` (les versions alpha restent sur la branche de travail). Les 4 derniers commits de la branche : `3d93d37` v0.14, `3bc839b` v0.13, `370df66` v0.12, `275897b` v0.11.
- Dernière release publiée et vérifiée : **v0.10.0-alpha01** (README non modifié, non publié en v0.15).

## Audit du correctif v0.14 (`EngineCore.needsSwapFade`)

Vérifié dans `app/src/main/java/com/sonicsphere/core/engine/EngineCore.kt` :

- `needsSwapFade` = `bypass` ou `loudnessMatch` uniquement. Les changements de couches/mixes ne déclenchent plus fondu vers zéro ni reset du limiteur.
- Les mixes (spatial, immersive, ambisonics, reverb, haas, widener, crossfeed, bass, tone) sont lissés et ramenés par échantillon (`blendWetRamp`, `dryRemain`).
- Les plans précédents restent traités pendant la décroissance (état des filtres/ring buffers conservé). Le limiteur n'est réinitialisé que dans `applySwapFade`.
- Compteurs : `planSwaps`, `swapFades`, `limiterResets`, `maxBlockNanos`.
- Thread audio : aucun lock, aucune I/O, aucun `new` dans `render()` (tableaux préalloués, `computePose` sans allocation, `copySources` copie champ à champ). La compilation (`compile()`) alloue sur le thread de contrôle uniquement.
- Limite de bloc : `n = min(frames, maxFrames)` ; `blockWetK` dépend de `n`.

### Failles résiduelles trouvées (corrigées en v0.15)

1. **Slots spatiaux positionnels** : le plan compilait les couches spatiales dans l'ordre de la liste (`slot = spatial.size`). Quand SMART remplaçait un type par un autre à la même position (ex. ORBIT_8D → SPATIAL_3D), `spatialPrev[slot]` était écrasé immédiatement : l'ancienne couche ne décroissait pas, et la nouvelle héritait du mix lissé de l'ancienne avec un `stereoKeep`/`hrtf`/trajectoire différents → saut mesuré **0,0897 FS** (contre 0,036 FS de pente naturelle du signal de test). `MAX_SPATIAL` = 4 alors que 5 types spatiaux existent (BINAURAL inclus).
2. **Paramètres bruts par échantillon** : `SpatialUnit` appliquait `stereoKeep` et `hrtf` sans lissage (saut de gain side / ITD si le paramètre change). `ImmersiveUnit.width/air/reflections`, `ReverbUnit.room/damping/width/preDelay`, `HaasUnit.delayMs`, `Widener.width/bassMono`, `Crossfeed.level`, `BassEnhancer.boost/harmonics` étaient affectés en bloc sans lissage.
3. **Traitement par slot** : le slot était lié à la position dans la liste. Désormais le slot est keyé par (type, occurrence) : 5 groupes de 4 slots (`MAX_SPATIAL = 20`, `SPATIAL_SLOTS_PER_TYPE = 4`), ce qui préserve les modes multicouches (4 × LAYER_16D) tout en empêchant un type de réutiliser le slot d'un autre.

## Références d'architecture (licences vérifiées, aucune dépendance ajoutée)

| Projet | Licence | Décision |
|---|---|---|
| Oboe (google/oboe) | Apache-2.0 | Référence thread audio/latence seulement ; Sonic Sphere utilise déjà AudioTrack/Media3. |
| MWEngine (igorski/MWEngine) | MIT | Référence d'architecture uniquement. |
| Nagare DSP (Raka-Saka/nagare-dsp) | **AGPL-3.0** | **Aucun code repris** (incompatible Apache-2.0). |
| AudioTrack / Media3 AudioProcessor | API Android / Apache-2.0 | Déjà utilisés par le lecteur (hors périmètre, non modifiés). |

## État des chantiers

- Lecteur musical et son interface : **non modifiés**.
- Profils, modes, migrations : conservés.
- Aucune nouvelle dépendance Gradle en v0.15.
