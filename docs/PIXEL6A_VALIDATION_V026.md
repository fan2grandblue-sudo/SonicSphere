# Validation Pixel 6a / Android 16 et protocole d'écoute humaine — v0.26

**Statut : NON RÉALISÉE.** Aucun test sur appareil physique, aucun test instrumenté, aucun émulateur, **aucune écoute humaine** n'ont été exécutés pour la v0.26. Ce document dit ce qui a été fait à la place, ce qui reste à vérifier sur l'appareil, et le protocole d'écoute à suivre. **« Hikaru Nara » et « I Really Want to Stay at Your House » n'ont pas été testés** (fichiers non disponibles dans l'environnement) ; s'ils sont disponibles sur l'appareil de test, ils sont inclus dans la grille ci-dessous (§3.2).

## 1. Ce qui a été fait (et ne remplace pas l'appareil)

- Tests JVM hors ligne : **624 tests, 0 échec** (voir [TEST_REPORT_V026.md](TEST_REPORT_V026.md)) : étage seul (`V026StageTest` 11), contrôle des CSV livrés (`V026BenchQcTest` 8), banc A/B 14 matériaux × 8 configs (`V026AbComparisonTest` 1), non-régression v0.25 / v0.24 / v0.23 / UI (`V021UiContractTest` 7).
- Build Release signé : `assembleRelease` → APK 144 771 037 octets, `arm64-v8a`, versionCode 33, signature v2, SHA-256 `9a79e9d2959406fb20a77c91c455e599338c3c16cfce46b5fa85cf7e9bd061b1` (vérifié par `apksigner verify`, `aapt2 dump badging`, `sha256sum`).
- **Rien de tout cela ne prouve** la perception auditive ni le comportement sur un Pixel 6a sous Android 16 : latence audio réelle, charge CPU réelle, chauffe, autonomie, compatibilité des pages mémoire 16 Ko, rendu du panneau SMART, comportement du service en arrière-plan, sortie casque / haut-parleur / Bluetooth.

## 2. Risques spécifiques à vérifier sur l'appareil

| Risque | Pourquoi | À vérifier |
|---|---|---|
| Latence audio | L'étage v0.26 ajoute 0 échantillon sur le chemin direct (mesuré JVM), mais le limiteur d'`EngineCore` retarde déjà de 64 échantillons et la chaîne Android (AudioTrack, AAudio, Bluetooth) ajoute sa propre latence | mode « temps réel » / faible latence, absence de glissement (underrun) |
| CPU / chauffe | Banc JVM : 90,9 µs/bloc (256 éch., 48 kHz) pour l'étage seul ce run (43–91 µs selon le run) ; 54–174 µs/bloc à 24 kHz pour les modes dans le banc A/B — **pas** une mesure mobile | % CPU, throttling, température sur 10 min de lecture DREAMSCAPE |
| Allocations | Étages audio : aucune allocation par bloc (buffers préalloués dans le constructeur) ; thread de contrôle : instantané + textes par tick (hors thread audio) | pas de pic de GC audible, mémoire stable |
| Pages 16 Ko | `libtensorflowlite_jni.so` non aligné 16 Ko (limite connue depuis v0.17) | installation et lancement sur Android 16 (Pixel 6a) |
| UI | Le panneau SMART garde la section « Identités musicales » avec le texte v0.26 (azimut, ITD, ILD 1,2 dB + ombre de tête) ; **jamais vue** | lisibilité, absence de troncature, JSON `smartV025*` (champs réutilisés : `v025FocusRequested` = azimut) |
| Casque / haut-parleur / Bluetooth | Largeur, profondeur, ITD/ILD et réverbération sont perçus très différemment selon le transducteur ; l'ITD de 0,42 ms et l'ombre de tête n'existent qu'au casque | écoute comparée A/B (§3) au casque **et** au haut-parleur |
| Mono / enceinte unique | L'ITD et l'ombre de tête disparaissent en mono ; la largeur du side reste | vérifier qu'aucune annulation ni perte de voix n'apparaît en mono |
| Voix | La voix doit rester centrée et intelligible dans les 3 modes, y compris en DREAMSCAPE | écoute sur morceaux vocaux (pop, chanson, chœur) |

## 3. Protocole d'écoute humaine (à exécuter sur Pixel 6a / Android 16)

### 3.1 Matériel et préparation

1. Installer l'APK `SonicSphere.apk` (SHA-256 `9a79e9d2959406fb20a77c91c455e599338c3c16cfce46b5fa85cf7e9bd061b1`), vérifier la version affichée `0.26.0-alpha01` (versionCode 33).
2. Deux conditions d'écoute minimum : **casque filaire** (ou Bluetooth, noté) et **haut-parleur** ; si possible, une écoute **mono** (un seul écouteur ou enceinte unique). Volume confortable constant, niveau comparable entre configurations (ne pas monter le volume pour compenser la largeur).
3. Activer SMART Immersive ; sélectionner successivement **DIRECTOR**, **CINEMATIC**, **DREAMSCAPE** (attendre ~2 s après chaque changement de style : observation initiale de 0,8 s + rampes). Comparer avec **SMART Immersive désactivé** (= original).
4. Écouter par extraits de 20–30 s, au même endroit du morceau pour chaque mode. Si possible à l'aveugle : une seconde personne change de mode sans dire lequel (A / B / C / X), l'auditeur note.
5. Fichiers WAV de référence du banc (mêmes extraits, 8 configurations, 24 kHz 16 bits) : `docs/measurements/v026/wav/` (`pop_voice_stereo_*`, `calm_piano_*`) — écoutables sur l'appareil ou sur PC ; ils isolent `width_only`, `depth_only`, `focus_only`, `bass_only` en plus des 3 modes.

### 3.2 Matériaux d'écoute

| Priorité | Matériau | Pourquoi |
|---|---|---|
| Obligatoire | 1 morceau pop/rock **avec voix** (le même pour tous les modes) | voix centrée, largeur, basses, comparaison DIRECTEUR/CINÉMATIQUE/DREAMSCAPE |
| Obligatoire | 1 morceau électro dense avec basses | basses (jamais plus fortes en DREAMSCAPE), largeur, mouvement |
| Obligatoire | 1 morceau calme (piano seul) | naturel, profondeur, aucun mouvement attendu en DIRECTOR/CINÉMATIQUE |
| Recommandé | 1 morceau orchestral ou chœur | équilibre, profondeur, réverbération |
| Recommandé | **« Hikaru Nara »** (si vous en possédez une copie) | cas cité dans la mission : la v0.25 « ajoutait des basses » en DREAMSCAPE ; vérifier que la v0.26 ne le fait plus et que DREAMSCAPE se distingue par le mouvement |
| Recommandé | **« I Really Want to Stay at Your House »** (si vous en possédez une copie) | cas cité dans la mission : voix, basses, largeur |
| Optionnel | 1 morceau dont vous connaissez la stéréo d'origine très large / très mono | tester le gardien (aucune dégradation d'un master déjà large ; ouverture d'un master mono) |

### 3.3 Grille de notation (par matériau × mode × transducteur)

Noter de 0 (non) à 5 (très net) ; **0 = aucun changement perceptible** est une réponse utile et valable.

| Question | DIRECTOR | CINEMATIC | DREAMSCAPE | Original |
|---|---|---|---|---|
| La musique change-t-elle par rapport à l'original ? | | | | — |
| **Largeur** perçue (scène plus large, sans voix étalée) | | | | |
| **Profondeur** perçue (scène plus profonde / plus diffuse, sans perte de clarté) | | | | |
| **Position binaurale** perçue (champ qui se déplace à gauche / à droite autour de la voix) | | | | — |
| **Mouvement** perçu (lent, naturel, lié à la musique ; pas de pompage, pas de saut) | | | | — |
| **Voix** : reste centrée, stable, intelligible | | | | |
| **Basses** : ni plus fortes, ni boueuses, ni absentes (comparées à l'original) | | | | |
| **Naturel** : aucune fatigue, aucun effet « chambre », aucun sifflement, aucun clic | | | | |
| Différence audible vs DIRECTOR (O/N + description) | — | | | — |
| Préférence générale (classez 4) | | | | |

Questions ouvertes à noter : *décrivez en une phrase ce que vous entendez* ; *le mouvement de DREAMSCAPE est-il perceptible au casque ? au haut-parleur ?* ; *la voix bouge-t-elle en DREAMSCAPE ?* ; *CINÉMATIQUE est-il clairement plus large et plus profond que DIRECTOR ?* ; *les 3 modes vous semblent-ils trois identités distinctes ?*.

### 3.4 Critères de réussite de la campagne (à trancher à l'écoute)

- **Critère C1 — les modes diffèrent** : sur au moins 2 matériaux vocaux, l'auditeur distingue DIRECTOR, CINÉMATIQUE et DREAMSCAPE à l'aveugle (3 identités reconnues ≥ 2 fois sur 3 essais).
- **Critère C2 — CINÉMATIQUE audible** : CINÉMATIQUE est jugé plus large et plus profond que DIRECTOR sur ≥ 2 matériaux.
- **Critère C3 — DREAMSCAPE en mouvement** : le mouvement du champ est perçu au casque sur ≥ 2 matériaux, et la voix reste centrée (note voix ≥ 4).
- **Critère C4 — basses intactes** : la note basses est ≥ 4 pour les 3 modes sur le morceau électro et sur « Hikaru Nara » si testé (pas de « plus de basses » en DREAMSCAPE).
- **Critère C5 — naturel** : note naturel ≥ 3 partout, aucun clic / pompage / fatigue signalé.
- **Échec** : si C1, C2 ou C3 échoue, la v0.26 reste une alpha non validée perceptuellement : noter précisément le mode, le matériau, le transducteur et l'observation, et ajuster les demandes du directeur (largeur/profondeur/azimut) avant toute version suivante.

### 3.5 Mesures appareil

- Lancer `scripts/measure_android_v026.sh [dossier] [durée_s]` (voir l'en-tête du script) pendant la session d'écoute : relève batterie, température, PSS mémoire, CPU du processus, underruns, journaux AudioTrack / audio_flinger. Ces compteurs ne remplacent pas la grille d'écoute.
- Consigner dans ce document : date, modèle, version Android, morceau, mode, transducteur, notes de la grille, résultat des critères C1–C5, et le dossier de mesures.

## 4. Résultat

| Élément | Statut |
|---|---|
| Écoute humaine (casque / haut-parleur / mono) | **NON FAITE** |
| Pixel 6a / Android 16 physique | **NON FAIT** |
| Tests instrumentés / émulateur | **NON FAITS** |
| UI v0.26 vue à l'écran | **NON VUE** |
| Mesures CPU / mémoire / chauffe sur appareil | **NON FAITES** |
| « Hikaru Nara » / « I Really Want to Stay at Your House » | **NON TESTÉS** |

L'APK publié est donc une **pré-release de test** : il ne doit pas être considéré comme validé pour un usage quotidien avant la campagne d'écoute et le test appareil ci-dessus.
