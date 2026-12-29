# Validation Pixel 6a / Android 16 — v0.25

**Statut : NON RÉALISÉE.** Aucun test sur appareil physique, aucun test instrumenté, aucun émulateur n'a été exécuté pour la v0.25. Ce document dit ce qui a été fait à la place, ce qui reste à vérifier sur l'appareil, et le protocole à suivre.

## 1. Ce qui a été fait (et ne remplace pas l'appareil)

- Tests JVM hors ligne (voir [TEST_REPORT_V025.md](TEST_REPORT_V025.md)) : logique, DSP, intégration `EngineCore` / `SmartEngine` / `AutomationStack`, banc A/B 24 kHz, banc mouvements / focus et performances 48 kHz **sur VM cloud**.
- Build Release signé (`assembleRelease`), APK vérifié par `apksigner verify`, `aapt2 dump badging`, `sha256sum`.
- **Rien de tout cela ne prouve** le comportement sur un Pixel 6a sous Android 16 : latence audio réelle, charge CPU réelle, chauffe, autonomie, compatibilité des pages mémoire 16 Ko, rendu du panneau SMART, comportement du service en arrière-plan, sortie casque / haut-parleur / Bluetooth.

## 2. Risques spécifiques à vérifier sur l'appareil

| Risque | Pourquoi | À vérifier |
|---|---|---|
| Latence audio | L'étage v0.25 ajoute 0 échantillon sur le chemin direct (mesuré JVM), mais le limiteur d'`EngineCore` retarde déjà de 64 échantillons et la chaîne Android (AudioTrack, AAudio, Bluetooth) ajoute sa propre latence | mode « temps réel » / faible latence, absence de glissement (underrun) |
| CPU / chauffe | Banc JVM : 40–400 µs par bloc de 256 éch. à 48 kHz selon le style et la charge de la VM partagée (dernier run : 40–76 µs) — **pas** une mesure mobile | surveiller % CPU, throttling, température sur 10 min de lecture DREAMSCAPE |
| Allocations | Étages audio : ~0 octet/bloc mesuré (hors `quick_*`/global/focus : quelques octets) ; thread de contrôle : ~18–19 Ko/tick à 20 Hz (instantané + textes) | pas de pic de GC audible, mémoire stable |
| Pages 16 Ko | `libtensorflowlite_jni.so` non aligné 16 Ko (limite connue depuis v0.17) | installation et lancement sur Android 16 (Pixel 6a) |
| UI | Le panneau SMART ajoute une section « Identités musicales (v0.25) » (textes, valeurs) ; **jamais vue** | lisibilité, absence de troncature, boutons de style réactifs, JSON `smartV025*` |
| Service / arrière-plan | `EngineHub.tick()` pousse la directive à ~20 Hz | pas de coupure, pas de surconsommation écran éteint |
| Casque / haut-parleur / Bluetooth | Largeur, focus, réverb et basses sont perçus très différemment selon le transducteur | écoute comparée A/B (original / DIRECTOR / CINEMATIC / DREAMSCAPE) |
| Mono / enceinte unique | La largeur et le focus modifient la compatibilité mono | vérifier qu'aucune annulation ni perte de voix n'apparaît |

## 3. Protocole minimal sur Pixel 6a (Android 16)

1. Installer l'APK Release `SonicSphere.apk` (SHA-256 ci-dessous), vérifier la version affichée `0.25.0-alpha01` (versionCode 32).
2. Lancer un morceau électro dense et un morceau voix + basses ; activer SMART Immersive, puis successivement DIRECTOR, CINEMATIC, DREAMSCAPE.
3. Pour chaque style : vérifier que la musique change (largeur, profondeur, mouvement perceptible en DREAMSCAPE), **sans aucun son ajouté** (pas de cloche, de nappe, de bruitage), et que la voix reste centrée et intelligible.
4. Consulter la section technique des diagnostics : phase (arrêt / analyse / neutre / traitement), moment, mouvement, paramètres demandés / appliqués, réductions du gardien, compteurs.
5. Écouter au casque **et** au haut-parleur ; comparer avec SMART Immersive désactivé (doit être identique à l'original).
6. Mesurer : CPU moyen, mémoire, température, autonomie sur 10 min de DREAMSCAPE ; noter tout craquement, clic, latence gênante.
7. Enregistrer les observations (date, appareil, version Android, morceau, style, résultat) dans ce document.

## 4. Résultat

| Élément | Statut |
|---|---|
| Écoute humaine (casque / haut-parleur) | **NON FAITE** |
| Pixel 6a / Android 16 physique | **NON FAIT** |
| Tests instrumentés / émulateur | **NON FAITS** |
| UI v0.25 vue à l'écran | **NON VUE** |
| Mesures CPU / mémoire / chauffe sur appareil | **NON FAITES** |

L'APK publié est donc une **pré-release de test** : il ne doit pas être considéré comme validé pour un usage quotidien avant la campagne d'écoute et le test appareil ci-dessus.
