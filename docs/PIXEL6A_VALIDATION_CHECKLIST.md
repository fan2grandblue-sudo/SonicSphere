# Checklist de validation physique — Pixel 6a (v0.7.2-alpha01)

Objectif : vérifier sur un vrai téléphone ce que les tests JVM ne prouvent pas (écoute, latence,
rendu, stabilité réelle). Aucun résultat n'est pré-rempli : cochez et notez ce que vous observez.

## 0. Préparation

- [ ] Télécharger `SonicSphere.apk` depuis la release `v0.7.2-alpha01` et vérifier
      `sha256sum SonicSphere.apk` = `ecb08848dcd7ba8e6e5cc71af9653afc3c5368316300ce66072711a99bda5a7c`
      (ou comparer avec `SonicSphere.apk.sha256`).
- [ ] Installer par-dessus la v0.7.1 (versionCode 11 > 10, même clé) ; noter si Android refuse.
- [ ] Importer 3 morceaux de niveaux très différents (un doux, un moyen, un fort), de préférence
      sans puis avec tags ReplayGain.
- [ ] Casque filaire ou Bluetooth + haut-parleur ; mettre le volume Android à ~50 % fixe pour
      les essais de volume logiciel.

## 1. Normalisation

- [ ] Paramètres (HTML et Compose) : mode OFF. Jouer les 3 morceaux, noter les différences de
      volume perçues (référence).
- [ ] Passer en TRACK (cible −16 LUFS). Réécouter les 3 morceaux : le doux doit monter, le fort
      baisser ; aucun saut brutal en début de piste.
- [ ] Vérifier l'affichage : gain de normalisation (dB), niveau mesuré après ~2 s, source
      (`metadata`, `cache` ou `measured`).
- [ ] Changer la cible (−20 puis −12) : le gain doit changer progressivement.
- [ ] Réduire l'intensité à 50 % : la correction doit être environ deux fois plus faible.
- [ ] Passer en SMART : le niveau doit suivre les passages doux/forts sans pompage rapide.
- [ ] Activer/désactiver la protection des crêtes sur un morceau très dynamique : pas de
      distorsion, pas de clipping.
- [ ] Changer de morceau plusieurs fois : pas de clic, pas de pic soudain.
- [ ] Couper la normalisation (OFF) : le son revient au comportement v0.7.1.
- [ ] Limite connue : aucun mode ALBUM (normal).

## 2. Volume logiciel indépendant

- [ ] Depuis l'accueil HTML : bouton −, curseur, bouton +, MUTE ; vérifier la valeur `% · dB`.
- [ ] Même chose depuis Paramètres (HTML) et Accueil/Settings Compose : les valeurs sont
      identiques partout.
- [ ] À 50 % : le son baisse d'environ 6 dB ; à 150 % : monte d'environ 3,5 dB.
- [ ] Mute : silence total ; Unmute ou + : le niveau choisi revient.
- [ ] Bouger le curseur rapidement pendant la lecture : pas de clic, pas de coupure.
- [ ] Volume Android à 30 % puis 80 % : le volume logiciel reste indépendant (pas de saut).
- [ ] À 150 % sur un morceau fort : le son ne sature pas ; l'avertissement limiteur s'affiche
      si des crêtes sont réduites.
- [ ] Activer le bypass puis régler le volume : le volume agit toujours ; revenir à 100 % puis
      quitter le bypass : pas de clic.
- [ ] Quitter et relancer l'application : volume, mute et mode de normalisation restaurés,
      **sans lecture automatique**.

## 3. Paramètres depuis tous les écrans

- [ ] Depuis Accueil, Modes, Studio, Préréglages, Visualiseur, Widget : toucher l'icône
      Paramètres → l'écran Paramètres réel s'ouvre (une seule page, pas de doublon).
- [ ] Depuis chaque page : flèche retour de Settings → revient à la page précédente exacte.
- [ ] Depuis le Widget ou Accueil → Modes → Paramètres : bouton Retour Android → Modes ;
      Retour → Accueil ; Retour → quitte (ou comportement Android normal).
- [ ] Paramètres depuis les outils Compose (appui long sur le logo → MIX, SMART, Diagnostic,
      Guide, etc.) : icône Paramètres dans la barre supérieure fonctionnelle ; Retour Android
      revient à l'écran précédent.
- [ ] Ouvrir puis fermer le sheet Musique : la page HTML reste sur son état précédent.
- [ ] Rotation de l'écran : la page et l'historique sont conservés.

## 4. Visualisations

- [ ] Visualiseur HTML : les 6 boutons (Harmonic Plasma, Particle Sphere, Radial Spectrum,
      Sonar Rings, Waveform, Neural Field) changent réellement le rendu.
- [ ] Chaque style réagit au son ; Waveform suit la forme d'onde ; Neural réagit au spectre ;
      aucun mouvement si le son est en pause (état « EN VEILLE »).
- [ ] Activer le bypass : les visualisations continuent de réagir au flux réel.
- [ ] Pause puis reprise : pas de données figées, reprise immédiate.
- [ ] Quitter le visualiseur pour les Paramètres : plus d'animation en arrière-plan ; revenir :
      le rendu reprend.
- [ ] Accueil HTML (Sonic Core), Modes (mini), Widget (canvas) : réaction réelle, pas
      d'animation décorative hors lecture.
- [ ] Visualiseur Compose (outils legacy) : 6 styles, sélection synchronisée avec le défaut.
- [ ] Laisser tourner 10 min : chauffe/batterie normales, pas de ralentissement de l'audio.

## 5. Spatialisation, MIX, SMART, effets

- [ ] 3D / 4D / 8D / 16D / 360 : différences audibles, pas de coupure au changement de mode.
- [ ] MIX actif : scènes et fondus fonctionnent ; changer le mode spatial ne coupe pas MIX.
- [ ] SMART actif : le profil adapté reste actif ; changer le mode spatial ne coupe pas SMART.
- [ ] EQ Studio, Bass, Clarity, Widener, Warmth, Reverb, Compresseur : toujours audibles et
      cohérents ; le volume logiciel ne modifie pas leur équilibre.
- [ ] A/B : bascule sans clic ; loudness match actif reste équilibré ; en bypass + volume actif
      pas de double latence perceptible.

## 6. Coupures, artefacts, stabilité

- [ ] Enchaîner 10 changements de piste et 20 réglages volume/normalisation : aucun clic, aucun
      grésillement, aucun NaN (son muet surprise).
- [ ] Passer en arrière-plan / verrouiller / déverrouiller : lecture stable, notification OK.
- [ ] Bluetooth : connexion/déconnexion, volume et normalisation inchangés.
- [ ] Aucun crash sur 15 min d'utilisation mixte.

## 7. À rapporter

Pour chaque case non cochée : écran, action, morceau, mode, valeur affichée, comportement
attendu/observé, modèle d'appareil et version Android. Les points non testés restent
**NOT VERIFIED** jusqu'à votre retour.
