# Recherche open source ciblée — v0.7.3.1-alpha01

Recherche web/GitHub effectuée le 26 décembre 2026. Objectif : idées de stabilisation (capture autorisée, PCM, visualisation temps réel, latence, analyse). Aucune dépendance n'a été ajoutée : les licences n'ont pas toutes pu être vérifiées dans les extraits, et l'architecture actuelle couvre déjà les besoins.

| Projet | URL | Licence / activité | Langage / architecture | Intérêt pour Sonic Sphere | Décision / risque |
|---|---|---|---|---|---|
| xklob/prism | https://github.com/xklob/prism | licence non vérifiée dans l'extrait ; actif (2026) | Android natif ; capture 48 kHz PCM16, blocs d'analyse 20 ms, FFT 2048 recouvrante, horodatages de capture et compensation du retard d'affichage pour synchroniser visuels et son ; mode Spotify via Shizuku | Confirme la démarche : analyse sur blocs courts + horodatage ; séparation cadence d'analyse / cadence d'affichage. Le mode Shizuku est hors périmètre (contournement). | Idées seulement ; pas d'intégration ; risque licence |
| rorygallagher2024/velo-visualiser | https://github.com/rorygallagher2024/velo-visualiser | licence non vérifiée ; actif (2026) | Kotlin/C++ Oboe/KissFFT, buffer partagé zéro-copie, FFT 1024 → 128 bandes, < 10 ms micro→rendu annoncé | Montre qu'un chemin zéro-copie et des horodatages par trame réduisent fortement la latence. Sonic Sphere reste en WebView ; une réécriture native serait un chantier V0.8. | Rejeté comme dépendance (taille, NDK, licence) ; cible d'architecture future |
| SOVIS-TEAM/SoundVisualizer-Android | https://github.com/SOVIS-TEAM/SoundVisualizer-Android | licence non vérifiée ; actif (2026) | `AudioPlaybackCapture` + overlay Compose, rendu sans allocation par image, lissage indépendant du frame rate, arrêt du rendu quand rien n'est visible | Confirme les bonnes pratiques de rendu (zéro allocation par image, idle-aware). Sonic Sphere a déjà l'arrêt en arrière-plan ; le lissage canvas mériterait un audit sur appareil. | Idées seulement |
| PiotrPrus/AudioCapture | https://github.com/PiotrPrus/AudioCapture | licence non vérifiée ; actif (2026) | Kotlin Multiplatform, flux PCM, niveaux 0–1, peak/RMS dBFS, pause/reprise après appels | Modèle propre de télémétrie niveaux + interruptions. Sonic Sphere calcule déjà RMS/crête dans le thread capture. | Rejeté comme dépendance (KMP, micro) |
| lb0621/PocketRTA | https://github.com/lb0621/PocketRTA | licence non vérifiée ; actif (2026) | Kotlin sans dépendance, `AudioRecord`, FFT Hann 87,5 % de recouvrement, moyenne/peak hold | Référence pour une FFT à fort recouvrement et des mesures de spectre ; coût CPU à évaluer. | Idées seulement |
| Horizon-25/Twslatencylab | https://github.com/Horizon-25/Twslatencylab | licence non vérifiée ; actif (2026) | Android, boucle acoustique micro ↔ sortie, corrélation croisée PCM | Méthode utile pour mesurer la latence réelle de sortie sur Pixel 6a (boucle acoustique). | Protocole de mesure futur ; pas de code intégré |
| heditrigui/beatsense | https://github.com/heditrigui/beatsense | open source (licence non vérifiée) ; quelques commits | BPM par micro, web + Android | Comparaison d'approche BPM ; Sonic Sphere a déjà `SignalAnalyzer`. | Non retenu |
| vectencia/Klarinet | https://github.com/vectencia/Klarinet | licence non vérifiée ; actif (2026) | SDK audio KMP, 16 effets, metering ≥ 20 Hz | SDK complet, redondant avec le moteur maison. | Non retenu |
| SOR2171/KaudioAnalyser | https://github.com/SOR2171/KaudioAnalyser | licence non vérifiée ; actif (2026) | Kotlin, FFT/YIN, RMS/peak, bandes | Utile pour pitch/notes ; hors priorité de stabilisation. | Non retenu |

## Projets déjà étudiés en V0.7.3 (rappel)

julioz/AudioCaptureSample, chabandou/poise-android (MIT), music-assistant/mobile-app (`PlaybackCapture.kt`), goken-bit/Vex (Apache-2.0), Loundess-PEQ-RootlessJamesDSP (GPLv3), ishaan-sen/AudioPipe, GenericJam/mob_audio_capture : voir `docs/ANDROID_AUDIO_CAPTURE_RESEARCH_V073.md`. Aucun n'a été intégré.

## Enseignements retenus pour Sonic Sphere

1. Horodater les trames de visualisation (fait : `sentAtMs` / `recvAtMs`) et aligner la cadence d'envoi sur la cadence de rendu (fait : 30 Hz).
2. Séparer clairement blocs d'analyse courts et fréquence d'affichage (déjà le cas : analyse ~43 ms, envoi 33 ms, rendu 33 ms).
3. Pour aller plus loin (V0.8) : rendre le lissage indépendant du frame rate, éviter toute allocation par image, envisager un chemin natif zéro-copie si la latence WebView reste trop élevée.
4. Pour mesurer la latence réelle : boucle acoustique / vidéo haute cadence, pas de simple estimation.
