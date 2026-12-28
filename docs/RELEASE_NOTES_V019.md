# Notes de version — Sonic Sphere v0.19.0-alpha01 (SMART Immersive 2.0)

**Pré-release de test — 28 décembre 2026** · versionCode 26 · APK `SonicSphere.apk`
**SHA-256 :** `2980e8ad338be3321c47ad6b5a04950b0ac235084712e7554a17820fdc220d3b` · **144 171 179 octets**
**Ce n'est pas une release stable.** Aucune écoute réelle, aucune validation sur Pixel 6a / Android 16 n'a été faite.

## Ce qui change

SMART Immersive devient **SMART Immersive 2.0 — Direction sonore** : trois styles réels, visibles, persistants et appliqués par le moteur, même sans modèle IA avancé.

### 1. Interface — trois boutons visibles et compréhensibles

- Nouvelle carte **« SMART Immersive 2.0 — Direction sonore »** placée en haut de l'écran SMART, juste après Démarrer/Arrêter SMART.
- Trois boutons : **DIRECTOR**, **CINEMATIC**, **DREAMSCAPE**, avec description courte de chaque intention.
- Un clic sur un style active SMART Immersive, démarre SMART s'il est arrêté, mémorise le choix et l'applique progressivement.
- Badges : « Sélection », « ACTIF dans le moteur », « Actif — aucun ajout », « Non appliqué ».
- Statuts honnêtes : **Analyse en cours…**, **Direction sonore appliquée**, **Mode local de secours utilisé**, **Aucun enrichissement nécessaire**.
- Détail affiché : style moteur + plafond, section estimée + confiance, source d'analyse + confiance, tempo estimé, textures actives + niveau FS, événement synchronisé, justification.
- Ancienne carte de styles dupliquée supprimée.

### 2. Trois styles réellement distincts

| Style | Intention | Plafond | Textures | Espace / mouvement | Événements |
|---|---|---:|---:|---|---|
| **DIRECTOR** | Subtil, respect du morceau, sans masquer | 10 % FS | 1 | sec, centré | aucun ; NO_OP si le morceau est déjà riche |
| **CINEMATIC** | Narration, tension, montée, impact | 22 % FS | 2 | espace court 0,21 s | impact doux (drop), montée cinématographique, riser, marque de fin de phrase |
| **DREAMSCAPE** | Onirique, cristallin, flottant | 27 % FS | 3 | espace long 0,43 s + lent mouvement panoramique symétrique | pluie de cristaux, balayage onirique, éclosion organique |

- 12 textures procédurales originales (dont les 4 historiques) et 10 événements (dont 3 historiques), tous synthétisés en temps réel, sans fichier audio tiers.
- Changement de style progressif (fondu) et plafond lissé ; aucun clic.
- Headroom préservé : sortie bornée à 0,985 FS, limiteur doux, ducking 10 ms / 140 ms.

### 3. Analyse multicouche et repli local obligatoire

- **Niveau 1 — local, toujours actif :** `LocalMusicAnalyzer` détecte tempo, énergie, brillance, densité, tension, largeur stéréo, voix (heuristique) et événements musicaux : INTRO, VERSE, CHORUS, BUILD, BREAK, DROP, BRIDGE, OUTRO, TRANSITION, SILENCE, RESUME, PHRASE_END, TRACK_START.
- **Niveau 2 — optionnel :** CLAP2-M int8 + emotion42 (déjà embarqués) fournissent valence, arousal, 40 émotions et confiance ; utilisés s'ils sont frais (confiance ≥ 0,25).
- **Niveau 3 — décision :** `SoundDirectionEngine` combine les deux, choisit les textures et les événements, applique Voice Anchor, hystérésis, NO_OP, cooldowns (8 s Cinematic / 10 s Dreamscape) et anti-répétition. Chaque décision contient style, entrée, durée, intensité, position, filtre, enveloppe, transition, confiance et justification.
- **Sans prédiction IA avancée**, le repli local prend le relais dès que SMART Immersive est activé : **plus de silence dû à l'absence de modèle**. Sans activation, le comportement de prévisualisation modèle seul de la v0.16 est conservé.
- **Événements liés à la musique** : jamais de déclenchement sur minuterie arbitraire ; un événement nécessite un événement musical détecté.
- **Arrêt immédiat** sur silence, saturation ou analyse invalide.

### 4. Corrections v0.18 et fonctions existantes préservées

- Biais oreille droite : aucune modification de `Spatial.kt` / `Modes.kt` ; les tests v0.18 de centrage, Ambisonics, orbites et atmosphère passent toujours.
- Mixage, ducking, limiteur, presets, MIX, SMART Balanced, ArtisticDirector, lecteur, Studio, visualiseurs, overlay, widgets : inchangés.

## Documentation et ressources

- `docs/AUDIT_V019.md` — audit de l'existant, diagnostic, architecture, identités, limites.
- `docs/OPEN_SOURCE_V019.md` — 16 ressources open source examinées (existence, activité, licences code/poids/données/sons, décisions).
- `docs/SOUND_LIBRARY_V019.md` — inventaire des 12 textures et 10 événements, licences, niveaux, crêtes.
- `docs/AB_COMPARISONS_V019.md` — banc A/B sur 5 extraits synthétiques, 15 rendus, tableau complet.
- `docs/TEST_REPORT_V019.md` — 516 tests JVM, mesures, APK, vérifications non faites.
- `docs/TEST_PROTOCOL_V019.md` — protocole de validation Pixel 6a / Android 16 (non exécuté).
- `docs/releases/v0.19.0-alpha01.md` — fiche de release.

## Validation technique

- **516 tests JVM, 0 échec** (500 antérieurs + 15 `V019SmartImmersiveTest` + 1 `V019AbComparisonTest`).
- Lits mesurés (musique 0,85 FS) : DIRECTOR −38,7 dBFS RMS, CINEMATIC −24,1, DREAMSCAPE −27,2 ; pics musique + lit 0,811 / 0,831 / 0,917 FS.
- Biais L/R plein cycle des lits : −0,006 / −0,114 / +0,086 dB.
- A/B : 15 rendus, aucun dépassement 0 dBFS ; pire headroom brut 0,0 dB (CINEMATIC sur extrait à transitions, limiteur doux).
- APK Release signé v2 (RSA 4096, `CN=Sonic Sphere`), `com.sonicsphere`, versionCode 26, versionName `0.19.0-alpha01`, minSdk 29, targetSdk 35, `arm64-v8a`, 144 171 179 octets, SHA-256 `2980e8ad338be3321c47ad6b5a04950b0ac235084712e7554a17820fdc220d3b`.

## Limites de cette alpha

- **Aucune écoute réelle** ni validation sur **Pixel 6a / Android 16** : la distinction perçue des styles, le naturel des événements, le confort du mouvement Dreamscape et les performances réelles restent à vérifier (protocole fourni).
- Pas de détection d'accords, de tonalité ou d'instruments (aucun modèle léger au cadre de licence compatible) ; sections et événements sont heuristiques.
- Le repli local n'est pas une reconnaissance d'émotion : valence/arousal locaux heuristiques, confiance bornée.
- `lintDebug` non relancé ; tests instrumentés Android non exécutés ; APK signé localement (pas de reconstruction par GitHub Actions).
