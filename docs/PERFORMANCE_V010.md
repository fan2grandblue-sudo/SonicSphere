# Performance et compatibilité — Sonic Sphere v0.10.0-alpha01

**Date :** 27 décembre 2026 · **Appareil de référence visé :** Google Pixel 6a, Android 16.

## 1. Statut des mesures

**Aucune mesure sur appareil réel n'a été effectuée** : l'environnement de travail ne dispose ni
de Pixel 6a, ni d'émulateur, ni de sortie audio. Aucune valeur de RAM, CPU, GPU, latence,
température, énergie ou temps d'inférence sur appareil n'est donc rapportée ni inventée.

| Mesure demandée | Statut | Commentaire |
|---|---|---|
| RAM de l'application | **NON MESURÉ** | Aucun appareil/émulateur |
| Charge CPU (lecture locale, capture, SMART) | **NON MESURÉ** | Idem |
| Charge GPU | **NON MESURÉ** | Rendu WebView/Compose ; pas d'instrumentation GPU |
| Temps d'inférence IA | **SANS OBJET aujourd'hui** | Aucun modèle embarqué : 0 inférence, 0 ms mesurable ; architecture prête (tests JVM avec modèle factice) |
| Latence audio | **NON MESURÉ** | Buffer 48 kHz, blocs ≤ 1024 trames ; pas de mesure bout-en-bout |
| Stabilité de la lecture | **NON MESURÉ sur appareil v0.10** | Validations précédentes sur émulateur Android 15 (v0.5/v0.5.1) |
| Consommation énergétique | **NON MESURÉ** | — |
| Température en charge prolongée | **NON MESURÉ** | — |
| Comportement en arrière-plan | **NON MESURÉ en v0.10** | Service premier plan Media3 v0.5 validé sur émulateur Android 15 |
| Compatibilité Android 16 | **NON VÉRIFIÉE** | `compileSdk/targetSdk = 35` (Android 15) ; aucun test API 36 |

## 2. Choix de conception favorables aux ressources (vérifiables dans le code)

- **Thread audio** : `SignalAnalyzer` et `PcmDspStage` ne font aucune allocation après
  configuration (tampons préalloués, blocs ≤ 1024 trames) ; aucune inférence, aucun appel bloquant.
- **IA** : aucun modèle → **aucun coût** dans l'état livré. Si un modèle est attaché plus tard :
  worker daemon unique à priorité basse, une inférence à la fois, ≤ 1 / 2,5 s (≤ 1 / 7 s en mode
  économie), résultat en cache 4,5 s, snapshot copié hors thread audio ; l'utilisateur peut
  désactiver l'analyse (`aiEnabled = false`).
- **Directeur artistique** : calculs purs sur le thread de contrôle (tick toutes les secondes),
  pas d'allocation dans le thread audio ; recompilation du moteur uniquement quand la signature
  quantifiée du plan change (`artisticSignature`).
- **Capture** : tampon borné, thread dédié, aucun journal disque (anneau mémoire 160 lignes).
- **Réseau** : aucune permission `INTERNET` → 0 trafic, fonctionnement hors ligne.
- **Taille de l'APK** : Release **27 756 565 octets** (+16 380 octets par rapport à v0.9 :
  27 740 185 o), soit +0,06 % ; aucune nouvelle dépendance.

## 3. À mesurer sur Pixel 6a (protocole minimal)

1. `adb shell dumpsys meminfo com.sonicsphere` en lecture locale, en capture et en SMART.
2. `adb shell top -H -p <pid>` ou Perfetto : thread audio, thread de capture, worker IA.
3. Latence perçue/round-trip (lecture locale, capture externe) et underruns (`dumpsys media.audio_flinger`).
4. Batterie : lecture écran éteint 30 min, capture 10 min, SMART actif.
5. Température (`dumpsys thermalservice`) après 30 min de lecture + SMART.
6. Stabilité : lecture 1 h, changement de sortie (casque/Bluetooth), appels entrants.
7. Android 16 (API 36) : installation, permissions, service `mediaProjection`, overlay, MediaSession.

Tant que ces mesures ne sont pas faites, **aucune affirmation de performance sur Pixel 6a n'est
autorisée** (voir [TEST_REPORT_V010.md](TEST_REPORT_V010.md) et
[LISTENING_PROTOCOL_V010.md](LISTENING_PROTOCOL_V010.md)).
