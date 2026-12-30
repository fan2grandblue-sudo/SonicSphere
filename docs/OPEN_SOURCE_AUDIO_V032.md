# Recherche open source audio V0.32

## État de la recherche

La recherche web **n'a pas pu être menée le 30 décembre 2026** (outil de recherche en ligne indisponible pendant la session, comme lors de l'audit V030/V031). Aucune source nouvelle n'a donc été consultée pour V032 et **aucune licence n'a été revérifiée**.

En conséquence :

- **aucune dépendance, bibliothèque, modèle ou poids n'a été ajouté** au dépôt (0 Mo, 0 paramètre, 0 licence nouvelle) ;
- le code V032 est écrit uniquement avec les API Kotlin/JVM standard et le code existant du projet (`Biquad`, `ReverbUnit`, `ImmersiveUnit`, `DspMath`) ;
- aucune ressource externe n'est téléchargée ni requise à l'exécution ; aucune permission Internet n'est ajoutée.

## Références déjà consignées dans le dépôt (non revérifiées)

Les audits antérieurs documentent les pistes étudiées ; elles restent **non intégrées** et leurs licences (code et poids séparés) sont à revérifier avant tout usage :

| Piste | Audit de référence | Statut dans V032 |
|---|---|---|
| Essentia, YAMNet, MERT, Music2Emo, CLAP, EfficientAT | `docs/OPEN_SOURCE_MUSIC_AI_V030.md` | non intégrés |
| Open-Unmix, Demucs, Spleeter (séparation de sources) | `docs/OPEN_SOURCE_MUSIC_AI_V030.md` | non intégrés — V032 ne revendique aucune séparation de sources |
| Basic Pitch, CREPE (transcription / pitch) | `docs/OPEN_SOURCE_MUSIC_AI_V030.md` | non intégrés |
| Unités DSP existantes du projet (Biquad, ReverbUnit, ImmersiveUnit, DspMath) | code du dépôt | réutilisées |

## Principes appliqués sans dépendance externe

- **Protection des crêtes** : le protecteur look-ahead du bus reste (32 échantillons, relâche 30 ms, gain stéréo partagé) et le power matching borné du profil porteur voix sont des algorithmes écrits dans le projet, sans bibliothèque tierce.
- **Hiérarchie voix > basses > reste > wet** : implémentée dans `MusicSpatialStageV032` et `ProtectionCoordinatorV032`, sans modèle d'apprentissage.
- **Conformité licences** : aucune licence tierce n'a été introduite ; les mentions existantes du dépôt (`docs/AI_LICENSES*.md`, `docs/OPEN_SOURCE_*`) restent valables pour les versions antérieures et devront être revérifiées en ligne lors d'une prochaine session connectée.

## Recommandation

Lors d'une prochaine session avec accès réseau : revérifier les licences des poids et codes listés ci-dessus avant toute intégration, et ne rien ajouter sans test de latence, de mémoire et de qualité sur appareil réel.
