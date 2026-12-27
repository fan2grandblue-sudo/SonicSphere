# RAPPORT DE TESTS DE CAPTURE AUDIO (V0.12)

## Statut

Aucun test sur appareil physique n'a été réalisé (pas de Pixel 6a). Ce rapport documente le protocole et les résultats attendus, sans inventer de mesures.

## Protocole prévu (sur Pixel 6a, Android 16)

1. Application source dont la politique autorise la capture.
2. Musicolet.
3. YouTube.

Pour chaque application, vérifier :

| Vérification | Résultat attendu |
|---|---|
| Application source en lecture | Lecture active |
| Capture autorisée | Flux accessible |
| AudioRecord PCM réellement reçu | Signal reçu, non silencieux |
| Passage dans EngineCore | Confirmé |
| Sortie AudioTrack | Son traité audible |
| Son original | Non entendu en parallèle (si remplacement possible) |
| Arrêt de Sonic Sphere | État original restauré |
| Redémarrage / interruption | Aucun état système bloqué |

## Mesures à enregistrer

- RMS, pic, détection de silence.
- Continuité du flux, latence, pertes de buffers.
- Trames capturées vs non silencieuses.

## Résultats

Non réalisés. Aucune mesure inventée. Les résultats seront consignés lors des tests sur appareil.