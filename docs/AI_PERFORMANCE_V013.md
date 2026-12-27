# PERFORMANCES IA (V0.13)

## Statut

Aucune mesure sur appareil n'a été réalisée (pas de Pixel 6a / Android 16 disponible). Les valeurs ci-dessous sont des estimations documentées ou des cibles, jamais des mesures réelles. Les mesures PC, émulateur et téléphone sont distinguées.

## Mesures disponibles (PC / JVM)

- Tests unitaires JVM : passent (voir TEST_REPORT_V013.md). Aucune mesure de latence d'inférence réelle.
- YAMNet : ~4 Mo en mémoire (modèle chargé au démarrage via AiAnalysisHost.attach). Inférence ~0,975 s de fenêtre audio, exécutée hors thread audio sur un worker daemon à priorité basse.
- Throttling : 2,5 s normal, 7 s en mode économie. TTL des résultats : 4,5 s.

## Mesures non réalisées (appareil requis)

- Chargement du modèle et latence d'inférence YAMNet sur Pixel 6a.
- RAM, CPU, fréquence d'inférence réelles.
- Consommation énergétique.
- Latence audio et stabilité prolongée.
- Comparaison PC / émulateur / téléphone.

## Protocole prévu

1. Charger l'APK Release sur Pixel 6a Android 16.
2. Lancer SMART sur un flux audio (démo, puis capture externe).
3. Mesurer via les compteurs existants (cpuPercent, avgBlockMs, telemetry) et un profileur externe.
4. Comparer : YAMNet actif vs. désactivé, mode économie vs. normal.
5. Noter tout ANR, underrun ou surchauffe.

## Conclusion honnête

Aucune amélioration de performance n'est revendiquée. Aucune mesure réelle n'a été faite. Les chiffres ci-dessus sont des estimations issues du code et de la documentation YAMNet, pas des mesures.
