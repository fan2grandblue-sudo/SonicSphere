# Checklist de validation — Pixel 6a / Android réel

Cocher uniquement ce qui a été réellement observé. Ne jamais cocher sur la base d'une compilation ou d'un test JVM.

## A. Installation et démarrage
- [ ] APK Release v0.7.3-alpha01 s'installe (versionName 0.7.3-alpha01, versionCode 12).
- [ ] Démarrage sans crash ; interface HTML puis outils Compose accessibles.
- [ ] Paramètres → « Compatibilité audio externe » et « Analyseur musical temps réel » s'ouvrent.
- [ ] Feuille Outils (appui long sur le logo) liste les deux nouveaux écrans et la navigation retour fonctionne.

## B. Audio externe (bêta)
- [ ] Sans permission micro : l'écran affiche « Permission requise » et le motif correspondant.
- [ ] Consentement MediaProjection refusé : aucun DSP externe actif, message clair.
- [ ] Musicolet (version : ____) : lancer la lecture, activer la capture → « DSP externe actif » ; vérifier que le compteur de trames augmente.
- [ ] Application de streaming (nom/version : ____) : noter si la capture est autorisée ou refusée ; si 0 trame, marquer incompatible (ne pas contourner).
- [ ] Vérifier l'écoute avec/sans effet : documenter écho et latence perçue.
- [ ] Interrompre par un appel, verrouiller l'écran, révoquer le partage (Android 15) : la capture s'arrête proprement, la source revient sans boucle audio.
- [ ] Diagnostic : capturer le texte affiché et comparer avec l'état réel.

## C. Modes spatiaux (volume perçu équivalent, comparaison avec OFF)
- [ ] 360° : pas de saturation ni d'écrasement sur passage dense ; intensité réglable ; voix lisible ; basses centrées.
- [ ] HORIZON : sensation lointaine/douce, aigus atténués, réverbération discrète, pas d'effet cathédrale, voix compréhensible.
- [ ] AMBIENT : enveloppant, position stable, pas de rotation permanente, pas trop réverbéré.
- [ ] FOCUS : voix stable au centre, accompagnement légèrement élargi, pas d'artefact mid/side audible.
- [ ] Mono et stéréo testés sur chaque mode.

## D. SMART / Voice Anchor / Dynamic Environment
- [ ] SMART change de profil de façon audible et cohérente sur un morceau dynamique (pas à chaque battement).
- [ ] Sur « I Really Want to Stay at Your House — Cyberpunk 2077 OST » : Voice Anchor s'active sur les phrases vocales, les profils en mouvement sont bloqués, la voix ne saute pas.
- [ ] Passage calme : pas d'effet « fête foraine ».
- [ ] Analyseur : BPM/confiance/énergie/Dynamic Environment cohérents ; « Analyse insuffisante » en pause.
- [ ] « Motif du dernier changement » et « Profil précédent » renseignés après un changement.

## E. Audio, performances, stabilité
- [ ] Aucun clic aux changements de mode/preset (8D → 360°, 360 → 8D, bypass).
- [ ] Crête de sortie ne dépasse pas le plafond affiché ; pas de clipping audible.
- [ ] Volume 0–150 %, normalisation OFF/TRACK/SMART, limiteur : comportement V0.7.2 intact.
- [ ] Égaliseur 10 bandes Studio, MIX, profils, import/export, Auto EQ : non-régression.
- [ ] Six visualisations : rendu, absence de boucle synthétique ; mesurer la latence des particules (protocole `VISUALIZATION_LATENCY_V073.md`).
- [ ] Rotation écran, arrière-plan, verrouillage, veille/reprise : pas de reprise automatique non demandée.
- [ ] CPU/batterie sur 10 min de lecture spatialisée + capture externe (relever % CPU, température, consommation).
- [ ] Widget et overlay fonctionnels.

## F. Tests auditifs (cas de référence)
Morceau de référence : « I Really Want to Stay at Your House — Cyberpunk 2077 OST ». Ajouter : musique calme, musique dynamique, voix, instrumental, basses importantes, mixage dense, mono, stéréo.
- [ ] Pour chaque extrait et chaque mode (OFF, 360, HORIZON, AMBIENT, FOCUS) : noter stabilité vocale, intelligibilité, largeur, profondeur, réverbération, saturation, fatigue d'écoute.
- [ ] Comparer à volume perçu équivalent (pas au volume brut).
