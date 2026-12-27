# Sonic Sphere v0.18.0-alpha01 — notes de version (non publiée)

Branche `v0.18.0-alpha01`, versionCode 25, base `v0.17.0-alpha01` (`b6ed48d`).

## Corrigé — retour vers l'oreille droite

- **3D Spatial** : suppression du `focus 0.25` statique qui panait en permanence à droite
  (+5,6 dB mesuré sur signal centré) ; remplacé par un étage d'enveloppement symétrique
  (`IMMERSIVE` + `REVERB` 10 %) centré (0,00 dB mesuré).
- **Horizon** : suppression du `focus 0.1` (+3,6 dB → +0,01 dB).
- **Ambisonics FOA** : décodage corrigé (plus de double gain W) et décodage large
  `DECODE_WIDTH 0.30` : ±16–18 dB de pan dur → ±2,2 dB, moyenne 0,04 dB sur un tour complet.
- Vérifié sur tous les préréglages statiques (≤ 0,03 dB de biais moyen) et sur les transitions
  (8D → 3D : biais résiduel 0,00 dB). Le bypass reste bit-à-bit identique à l'entrée.
- SMART ne démarre plus sur un profil biaisé à droite (`SPATIAL_3D` corrigé).

## Restauré — trois modes SMART Immersive (Artistic Atmosphere)

- **Director** : 1 texture, plafond 10 %, sans bruitage.
- **Cinematic** : 2 textures, plafond 18 %, bruitages sur transitions.
- **Dreamscape** : 3 textures, plafond 26 %, bruitages sur transitions.
- Interface renommée « SMART Immersive — Artistic Atmosphere (3 modes) » avec description.

## Corrigé — bruitages et ambiances inaudibles

- Le lit n'est plus coupé par la marge calculée sur le pic musique post-limiteur (0,97 FS).
  Il est rendu à son propre niveau (calibration ×2,2), plafonné au plafond du style, et la
  musique est duckée (10 ms / 140 ms) pour que musique + lit reste ≤ 0,97 FS.
- Nouveaux **bruitages** procéduraux (2,6 s, pic 0,16 FS, centrés) déclenchés par les
  transitions en Cinematic et Dreamscape.
- Arrêt automatique propre du mixeur après fondu ou fin d'événement.

## Tests

- 500 tests JVM, 0 échec (`testDebugUnitTest`).
- Nouveaux : `V018StereoBalanceTest` (7), `V018AtmosphereAudibleTest` (4),
  `V018SmartImmersiveStylesTest` (2).
- `AtmosphereArchitectureTest` adapté au nouveau contrat de plafond du lit.
- `assembleDebug` et `assembleRelease` réussis.

## Non validé

- Écoute réelle sur Pixel 6a / Android 16 (appareil indisponible).
- Aucune release officielle publiée ; pas de mise à jour du README.
