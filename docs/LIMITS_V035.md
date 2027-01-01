# Limites connues V0.35

## Validation
- **Aucune écoute humaine** n'a été réalisée ; aucune validation sur **Pixel 6a / Android 16**,
  aucun émulateur, aucun test instrumenté. Tous les résultats audio sont des mesures JVM
  (desktop) sur signaux synthétiques et fixtures générées.
- **UI non vue** : la carte « Prélecture & préanalyse » de `SmartScreen` compile, mais n'a pas
  été affichée ni testée sur appareil.
- **APK non installé** : build Release signé et vérifié statiquement (package, version,
  signature, ARM64, SHA-256), pas exécuté.
- Les morceaux commerciaux cités (« I Really Want to Stay at Your House », « Hikaru Nara »,
  « Black Sorrow ») ne sont pas testés (non disponibles) ; les tests utilisent des substituts
  synthétiques et des fixtures WAV/MP3/M4A générées par `scripts/gen_v035_fixtures.py`.

## Formats et décodage
- **Android** : le décodeur média (`AndroidMediaPcmSourceV035`, MediaExtractor + MediaCodec)
  gère MP3 (`audio/mpeg`) et M4A AAC-LC (`audio/mp4a-latm`) ; il **compile** mais n'a pas pu
  être exécuté sans appareil. Les tests réels MP3/M4A sont JVM via **JLayer 1.0.1.4** et
  **JAAD 0.8.7** (fixtures générées par ffmpeg), pas via le chemin Android.
- M4A avec un autre codec (ALAC, Opus, etc.) : rejeté avec un message nommant le codec ;
  non pris en charge en analyse approfondie.
- Le décodage JAAD de test exige le `moov` en tête (`-movflags +faststart`) pour le fichier
  M4A ; le chemin Android (`MediaExtractor`) n'a pas cette contrainte. Des M4A sans
  faststart n'ont pas été testés côté JVM.
- Les délais d'encodeur/décodeur (`encoder-delay`/`encoder-padding` MediaFormat, `edts`)
  sont lus/compensés dans le décodeur Android et dans le chemin de test JAAD de façon
  déclarative ; l'alignement temporel n'a pas été vérifié contre un appareil ou un fichier
  réel étalonné.
- WAV : PCM 8/16/24/32 bits et float 32 pris en charge (WAV de test : 16 bits stéréo 44,1 kHz,
  24 bits mono 48 kHz, float 32 stéréo 48 kHz). Pas de test de fichier > 6 Mo en mémoire
  (traitement par blocs, cache 32 entrées).
- Les MP3 testés : CBR 128 kbps 44,1 kHz stéréo avec ID3v2, VBR mono 44,1 kHz, CBR 96 kbps
  48 kHz stéréo court, VBR 120 s. Pas de test de toutes les combinaisons bitrate/fréquence.
- **Synchronisation** : la timeline est construite sur les trames PCM décodées (durées
  mesurées réelles), pas sur un débit moyen ; la correspondance avec la lecture via
  `MediaPlayer`/`AudioTrack` n'est pas vérifiée sur appareil, ni après un seek utilisateur.

## Balance stéréo
- Les tests de balance utilisent 10 signaux synthétiques ; un panoramique dur (canal muet)
  n'est pas un cas de biais significatif et est évalué séparément.
- La correction reste bornée (±2,4 dB par bande basse/haute, 0,60 dB/s) : elle ne recentre
  pas un morceau mixé volontairement asymétrique.
- Les mesures finales sont JVM ; aucune écoute n'a validé l'absence de coloration.

## Spatialisation
- Profondeur et élévation sont des **simulations paramétriques** (filtres, ITD, délai
  décorrélant, indices spectraux pinna) ; **pas de HRTF mesurée**, pas de rendu vertical réel,
  pas de séparation de sources.
- Les métriques (excursion, side, corrélation, gestes) ne remplacent pas une écoute.
- L'immersion perçue dans les trois modes n'est pas validée subjectivement.

## Voix, basses, true peak
- Le garde true-peak est un estimateur 4× (12 taps, 3 phases) ; il borne la mesure de test
  ≤ 1,000 FS mais n'est pas une certification BS.1770 ni un suréchantillonnage 8×/16×.
- Il ajoute 135 échantillons de latence (2,81 ms à 48 kHz).
- Les variations vocales maximales restent mesurées sur 16 items synthétiques ; voir
  `docs/AUDIO_PROTECTION_V035.md` pour le résultat exact et les items résiduels.
- Aucune écoute n'a vérifié l'absence de pompage/coloration.

## Prélecture externe
- Retard maximal 3 s (buffer 2 MiB à 48 kHz) ; sources **non capturables** (DRM, sorties
  protégées) : temps réel uniquement, aucun contournement.
- Le repli automatique réagit aux underruns de buffer ; une panne de capture sans underrun
  n'est pas détectée.
- La détection de seek repose sur un saut de position > 2,5 s.
- La capture externe réelle (YouTube/Musicolet via MediaProjection) et le chemin AudioTrack
  ne sont pas testés sur appareil ; seuls le buffer, la politique de repli, l'UI textuelle et
  le directeur sont couverts en JVM.
- La prélecture n'ajoute aucune capacité de prédiction des échantillons non encore capturés.

## Recherche open source et dépendances
- Aucune bibliothèque native ou modèle ajouté à l'APK ; seules deux dépendances **de test**
  (`jlayer`, `jaad`) sont ajoutées, non embarquées dans l'APK. Licences et dates vérifiées
  lors de la recherche (`docs/OPEN_SOURCE_RESEARCH_V035.md`), à revérifier avant toute
  promotion en dépendance applicative.

## Publication
- La Pull Request GitHub est impossible avec le jeton disponible (HTTP 403 « Resource not
  accessible by personal access token ») : fusion `--no-ff` sur `main` documentée.
- Pré-release uniquement (`prerelease=true`, `make_latest=false`) ; aucune release stable
  sans autorisation explicite.
