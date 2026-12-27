# Presets personnalisables — v0.7.3-alpha01

## État livré

Le système de profils V0.7.2 est conservé sans régression :
- Profils système par mode (30 modes depuis l'ajout de HORIZON), profils audio et démos, profils casque ; les profils intégrés sont marqués `builtIn = true` et protégés de la suppression.
- Profils utilisateur : création, modification, renommage, duplication via copie, suppression, favoris, réinitialisation des réglages, import/export JSON versionné (`sonicsphere.profile` / `sonicsphere.profile-store`, `formatVersion = 1`), persistance sur fichier privé, restauration. Champs : nom, description, mode, couches (type, mix, gain, paramètres), `masterIntensity`, `masterGainDb`, tags, MIX, SMART.
- Les couches permettent déjà de porter égalisation, profondeur/largeur/diffusion/réverbération/mouvement via les paramètres des effets (`EffectSpecs`).

## Non réalisé dans cette version

- Champs dédiés de haut niveau « profondeur / largeur / diffusion / réverbération / mouvement » dans l'éditeur de profil (ils restent accessibles via les couches et l'écran Studio).
- Nouvelle interface dédiée de gestion des presets au-delà de `ProfilesScreen` existant.
- Migration de format au-delà de la version 1 (la structure versionnée est prête pour une migration future).

## Validation

Tests JVM existants `ProfilesTest` mis à jour pour le 30e mode (49 profils système au total) ; aucune validation tactile sur appareil.
