# NOTES DE VERSION — V0.15.0-alpha01

**Non publiée.** Dernière release publiée et vérifiée : v0.10.0-alpha01 (README inchangé). Version non validée sur appareil.

## 1. SMART Immersive — stabilité renforcée

- Slots spatiaux keyés par (type, occurrence) : une bascule ORBIT_8D ↔ SPATIAL_3D ne saute plus (pas max **0,0897 → 0,0360 FS** en JVM) ; les modes 4 × 16D gardent leurs 4 unités.
- Lissage des paramètres : `stereoKeep`/`hrtf` par échantillon, `immersion width/air/reflections`, `reverb room/damping/width/preDelay`, `haas delay`, `widener width/bassMono`, `crossfeed level`, `bass boost/harmonics`.
- 2400 blocs de changements extrêmes : 0 swap fade, 0 reset limiteur, 0 bloc silencieux, pas max 0,0364 FS.
- Protocole de validation Pixel 6a fourni ; **non exécuté**.

## 2. Music2Emo — inférence réelle PC + ONNX + blocage juridique démontré

- Inférence réelle sur 8 extraits (1,02–1,35 s/extrait, pic RSS ~1,5 Go).
- Tête Music2Emo (Apache-2.0) exportée ONNX 4,33 Mo, parité vérifiée, versionnée (`training/music2emo/artifacts/music2emo_head.onnx`).
- MERT-v1-95M : **CC-BY-NC-4.0** → non embarquable dans l'APK Apache-2.0 ; graphe ONNX 236 Mo testé hors dépôt (int8 rejeté).
- **Pas d'intégration Android** ; alternatives documentées (bundle MERT importé par l'utilisateur, ou CLAP2-M Apache-2.0 + têtes emotion42 CC-BY-4.0).

## 3. VibeNet — évaluation

- ONNX 18,5 Mo, GPL-3.0-or-later → **non intégré**, référence externe.
- 8 prédictions comparées à Music2Emo : désaccord (valence Spearman −0,167 sur n = 8, un morceau) ; non généralisable.

## 4. SMART Artistic Atmosphere — architecture préparée

- Nouveau paquet `core/atmosphere` : `AtmosphereStyle` (Director / Cinematic / Dreamscape), `AtmosphereCue`, `AtmosphereLibrary` (4 textures procédurales Apache-2.0), `AtmosphereDirector` (hystérésis, confiance, protection voix), `AtmosphereMixer` (bus indépendant, crossfade 0,8 s, headroom, arrêt immédiat).
- **Non activé** dans la lecture ; 10 tests JVM.

## 5. Capture audio externe

- Audit Android 16 / AppOps / Shizuku : aucun code modifié, aucune API cachée, aucun contournement ; remplacement non démontré, capture additive uniquement.

## 6. Build

- 446 tests JVM, 0 échec ; Debug/Release OK ; lint 0 erreur / 15 avertissements.
- APK Release 46 663 833 o, SHA-256 `18aad9a0c9e0e8c39dd2829cabbc5524c40da5f223d02f9964919fbbbfa2349c`.
- versionCode 22, versionName 0.15.0-alpha01. Aucune nouvelle dépendance.

## Limites

Aucune validation Pixel 6a / Android 16, aucune écoute, aucune mesure matérielle, aucune IA embarquée nouvelle, aucun remplacement audio externe.
