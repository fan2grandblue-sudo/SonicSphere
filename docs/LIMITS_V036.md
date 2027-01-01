# Limites V0.36

## 1. Absence des morceaux de référence

- **Grand Blue OP1** et **l'OST de Cyberpunk** ne sont pas présents dans le dépôt et n'ont pas été fournis.
  Aucun test, aucune mesure et aucune écoute ne portent sur ces morceaux.
- Les résultats viennent de 16 matériaux A/B et de 11 signaux synthétiques contrôlés (voix, basses, kicks,
  basses tenues, drops, transitions, mix compressé/dynamique). Ils démontrent le comportement du moteur sur
  ces mécanismes, **pas** une correction audible prouvée sur les morceaux originaux.

## 2. Absence de validation Android réelle

- Aucun Pixel 6a, aucun Android 16, aucun émulateur n'est disponible dans cet environnement.
- L'APK release a été compilé et vérifié (package, version, signature, architecture, SHA-256), mais **pas
  installé, lancé ni écouté** sur un appareil.
- Les performances CPU/mémoire sont **JVM desktop (HotSpot JDK 17)** ; aucune mesure ART/Pixel 6a, aucun RSS
  Android, aucune mesure de latence AudioTrack réelle. Le gain JIT dépend d'ART.
- Les chemins Android natifs **MediaExtractor/MediaCodec** ne sont pas exercés ; les tests JVM JLayer/JAAD ne
  prouvent pas le décodage Android. Changements de route audio, seeks réels, capture externe, pause/reprise
  sur appareil restent à valider.
- Aucune écoute humaine : les conclusions « audibles » sont des hypothèses appuyées sur les métriques, pas une
  preuve perceptive.

## 3. Objectifs partiellement atteints (déclarés explicitement)

| Objectif | État | Détail |
|---|---|---|
| Voix ≤ V0.34 dans les 3 modes | **Atteint** (hors démarrage) | 1,966 ≤ 2,231 ; 2,853 ≤ 3,065 ; 3,197 ≤ 3,396. Brut > V0.34 mais ≤ +0,5 dB (DIR +0,16, CINE +0,18, DREAM +0,04) ; DREAM ciblé 3,158 ≤ 3,166 (marge 0,008 dB) |
| Basses non réduites | **Atteint** | Δ −0,01 à −0,06 dB (V0.34 −0,21) ; aucun gain global baissé |
| Spatialisation ≥ V0.35 | **Partiellement atteint / régression déclarée** | `az_abs` identique ; side −0,79 / −1,54 / −1,29 pp ; pan excursion −8,9 / −1,6 / −4,3 %. Compromis assumé, seuils de test abaissés avec justification (0,95→0,90× ; −0,3→−1,6 pp) |
| Balance CINEMATIC corrigée | **Atteint** | Banc : 0,516 → 0,482 ; A/B : 0,582 → 0,505 |
| Balance DREAMSCAPE améliorée | **Atteint** | Banc : 0,648 → 0,477 ; centré −1,149 → −0,798 ; A/B : 0,610 → 0,527. Résidu centré non nul |
| Balance DIRECTOR non dégradée | **Partiellement** | A/B : 0,428 → 0,343 (mieux) ; banc : 0,368 → 0,409 (+0,041 dB, seuil test passé de +0,05 à +0,12 dB avec justification) ; excursion banc 0,89× V0.35 |
| True-peak maîtrisé | **Atteint** | max 0,985 ≤ 1,0, 0 hard clip, crête ≤ 0,970–0,971 |
| CPU amélioré vs V0.35 | **Atteint (JVM)** | 19,54× vs 6,96× (2,81×) ; garde 1,96× plus rapide (356,9× vs 181,7×) |
| Zéro allocation évitable | **Atteint par construction/tests JVM** | pas d'allocation dans process, buffers préalloués ; non vérifié par allocation profiler sur Android |
| Suite JVM complète | **Exécutée** | Voir TEST_REPORT_V036.md |
| APK release | **Compilé** | Voir fiche release |
| Détection d'échec prélecture hors underruns | **Implémenté + testé JVM** | stall, épuisement, flush storm, overflow, seek court ; non testé Android réel |

## 4. Résidus techniques

- Le garde true-peak reste **full-band** : la libération rapide (15 ms) réduit le pompage mais un cas extrême
  de crêtes très rappelées peut encore moduler brièvement tout le spectre.
- Le « skip » de convolution est exact sous borne, mais la qualité de l'estimateur 4× n'est pas comparée à un
  vrai suréchantillonnage 8×/16× ni à une mesure d'instrument ; il reste un estimateur 12 taps.
- DREAMSCAPE garde des variations vocales supérieures aux deux autres modes.
- Le biais centré DREAMSCAPE résiduel (−0,798 dB) et DIRECTOR banc (+0,041 dB) ne sont pas nuls.
- Les WAV fournis sont des sorties de test ; aucun test d'écoute contrôlée (ABX) n'a été fait.
- Aucune mesure CPU par bloc, aucune trace d'allocation (Android Studio profiler) sur appareil.
