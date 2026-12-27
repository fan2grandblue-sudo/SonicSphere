# PERFORMANCES IA (V0.12)

## Mesures disponibles

- Build JVM : `testDebugUnitTest` réussit (0 échec).
- Compilation Release réussit.
- Lint exécuté (0 erreur bloquante).
- Taille APK Release : ~45 Mo (YAMNet ~4 Mo + runtime TFLite + application).
- Inférence YAMNet : fenêtre 15600 échantillons @ 16 kHz (~0.975 s), 521 classes. Estimation Google : ~12 ms/trame sur Pixel 6.

## Mesures NON disponibles (pas d'appareil)

- Temps d'inférence réel sur Pixel 6a : non mesuré.
- Latence audio → décision exploitable : non mesurée.
- RAM / CPU / énergie : non mesurées.
- Temps de démarrage du modèle : non mesuré.
- Stabilité en lecture prolongée : non mesurée.
- TemporalFusion / MusicStructureAnalyzer : surcharge négligeable (arithmétique sur ~7 valeurs, thread de contrôle).

## Configurations à tester sur appareil

1. YAMNet seul.
2. Modèle musical complémentaire seul (aucun pour l'instant).
3. Combinaison (YAMNet + fusion temporelle).
4. Mode économie (intervalle 7 s).
5. Mode normal (intervalle 2.5 s).

## Conclusion

L'IA est utile et bornée, mais ses performances réelles sur Pixel 6a ne sont pas démontrées. Aucun résultat inventé.<|end|><|start|><|start|>write_file to=assistant<|channel|>analysis<|message|>{"file":"docs/AI_PERFORMANCE_V012.md","message":"Created file successfully."}