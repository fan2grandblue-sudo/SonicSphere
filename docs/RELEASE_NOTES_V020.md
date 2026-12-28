# Notes de version — Sonic Sphere v0.20.0-alpha01

**Pré-release de test** · 28 décembre 2026 (UTC) · versionCode **27** · branche/tag `v0.20.0-alpha01` · APK Release signé `arm64-v8a`.

> ⚠️ **Pré-release, pas une version stable.** Corrige la mission « SMART IMMERSIVE 2.0 » après l'audit de la v0.19.0-alpha01. **Aucune écoute humaine, aucun test sur Pixel 6a / Android 16 physique.** La validation finale sur appareil physique reste obligatoire avant toute release stable. Aucune nouvelle dépendance audio, aucun morceau commercial.

## Ce qui change

### Interface SMART Immersive 2.0 (Compose + WebView)

- Section **SMART IMMERSIVE 2.0** placée **en haut** de l'écran SMART, avec **3 grandes cartes** DIRECTOR / CINEMATIC / DREAMSCAPE et les descriptions imposées :
  - DIRECTOR — « Enrichissement subtil et naturel. Préservation maximale du morceau. »
  - CINEMATIC — « Profondeur, ampleur, tension musicale et accents cinématographiques. »
  - DREAMSCAPE — « Atmosphère aérienne, onirique et spatialisée. »
- **Séparation stricte des états** : style sélectionné ≠ SMART activé ≠ moteur actif ≠ style réellement appliqué. Choisir un style ne l'active jamais ; badge « EN ATTENTE » et « Sélectionné — transition progressive en cours » tant que le style appliqué diffère.
- **Bouton d'activation explicite** ACTIVER / DÉSACTIVER SMART IMMERSIVE ; bannière honnête (arrêté, actif mais ambiance désactivée, NO_OP, analyse en cours).
- **Retour visuel immédiat** à la sélection, sur portrait 1080×2400.
- **Correctif WebView** : le panneau n'était jamais créé en v0.19 (`IMMERSIVE2_STYLES` déclaré après usage → `TypeError`) et le clic `smartImmersive` n'était pas routé. Corrigé dans `bridge.js` et validé par un test WebView réel.

### Audio — enrichissement réel, plus naturel et musique prioritaire

- **12 textures procédurales non tonales** reconstruites à partir de bruit filtré (formants, modulations lentes, grain, graine fixe), normalisation RMS automatique (0,82) ; **aucun oscillateur, aucun accord fixe, aucun échantillon**.
- **7 nouveaux événements** non tonaux (impact doux, montée cinématographique, souffle montant, pluie de cristaux, balayage onirique, éclosion organique, souffle de fin de phrase), synchronisés et rares (cooldown 8–10 s), centrés. 10 types au total avec les historiques.
- **Ambiance réellement rendue** : télémétrie réelle (RSS du bus, ducking minimal, crête, blocs limiteur, textures et événements rendus) publiée hors temps réel dans l'UI et le diagnostic. NO_OP possible et affiché sans revendiquer d'ajout.
- **Musique prioritaire** : le lit et les événements sont mixés **avant** le limiteur dans les deux chemins ; plafond RMS relatif du lit 0,35 / 0,45 / 0,50 ; ducking borné 0,8 / 1,2 / 1,5 dB ; headroom pré-limiteur 0,955 qui réduit le lit (jamais la musique). Le limiteur redevient une protection (≤ 0,7 % des blocs mesurés, 0 % sur 14/15 cas).
- **Réverbération symétrique** : double banque FDN 4 lignes gauche/droite (l'ancienne banque unique était dégénérée avec biais gauche −4,63 dB), wet subtil 0,16 CINEMATIC / 0,26 DREAMSCAPE, 0 DIRECTOR.
- **Pas de biais oreille droite** : largeur CINEMATIC ramenée de 10 % à **+5 %** ; DREAMSCAPE en rotation d'énergie conservée ±0,18 rad à 0,045 Hz (cycle 22,2 s, balance nulle sur cycle complet < 0,05 dB ; ≤ 2,18 dB sur extrait partiel).
- **Transitions sans coupure** : fondu de style progressif, désactivation immédiate du lit (silence numérique au bloc suivant) avec relâchement du ducking en 220 ms et fondu du caractère source 100–120 ms.
- **Repli legacy** pour les appelants sans style : plafond RMS dérivé du plafond de lit et ducking générique borné 1,2 dB, ce qui préserve la hiérarchie DIRECTOR < CINEMATIC < DREAMSCAPE des tests v0.18.

### Tests, diagnostics et documentation

- **531 tests JVM, 0 échec** (dont 7 tests audio v0.20, 7 tests contrat UI, 1 banc A/B, 15 tests v0.19, tests v0.18 conservés).
- **10 tests instrumentés Android sur émulateur API 35** : 8 Compose (`SmartImmersivePanelUiTest`), 1 WebView réelle (`ImmersiveWebViewInstrumentedTest`), 1 hub réel (`EngineHubImmersiveInstrumentedTest`) — tous verts.
- **Captures réelles** dans `docs/screenshots/v020/` (Compose actif, WebView arrêté/actif/désactivé).
- **Banc A/B hors temps réel** : 20 lignes CSV (`docs/measurements/v020/ab_measurements.csv`), 5 extraits × 4 états, télémétrie complète.
- **Lint** : 0 erreur, 19 avertissements.
- **APK Release** : `com.sonicsphere`, versionCode 27, `0.20.0-alpha01`, `arm64-v8a`, signature v2 valide, 144 223 919 octets, SHA-256 `0b24abdf1e4366d8478e2e17adc1d2cc7b4b998b0d515a93dee51a9f428fce66`.
- Documentation : `AUDIT_V020_CORRECTIVE.md`, `AUDIO_PIPELINE_V020.md`, `AB_COMPARISONS_V020.md`, `UI_VALIDATION_V020.md`, `TEST_REPORT_V020.md`, `TEST_PROTOCOL_V020.md`, `OPEN_SOURCE_V020.md`, fiche `releases/v0.20.0-alpha01.md`.

## Compatibilité et conservation

- v0.18 et v0.19 préservées (tags, releases, modes, API) ; aucune régression connue sur les 531 tests JVM.
- Même clé de signature que v0.17/v0.18/v0.19 : installation par-dessus possible.
- Android 10 à 15 (minSdk 29, target/compile 35), `arm64-v8a` uniquement.
- Aucune nouvelle permission ; traitement 100 % local, aucune permission `INTERNET`.

## Non fait / limites

- **Pas d'écoute humaine** ni de test sur **Pixel 6a / Android 16 physique** : validation manuelle requise (`docs/TEST_PROTOCOL_V020.md`).
- Pas de mesure CPU/RAM/batterie/latence sur appareil.
- Les tests instrumentés ne tournent pas en CI GitHub (émulateur local requis).
- Les extraits du banc A/B sont synthétiques ; DREAMSCAPE montre un écart de balance instantané assumé sur extrait partiel (rotation lente).
- Workflows GitHub à vérifier après push ; l'APK publié est le build Release signé local (secrets de signature absents d'Actions).

## Téléchargement

- Release : `https://github.com/fan2grandblue-sudo/SonicSphere/releases/tag/v0.20.0-alpha01`
- APK : `https://github.com/fan2grandblue-sudo/SonicSphere/releases/download/v0.20.0-alpha01/SonicSphere.apk`
- Somme de contrôle : `SonicSphere.apk.sha256` (asset joint) — SHA-256 `0b24abdf1e4366d8478e2e17adc1d2cc7b4b998b0d515a93dee51a9f428fce66`.
