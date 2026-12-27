# Protocole d'écoute comparative — Sonic Sphere v0.9.0-alpha01

**Statut de cette version : AUCUNE ÉCOUTE RÉELLE N'A ÉTÉ RÉALISÉE** (aucun appareil, aucune
sortie audio dans l'environnement de travail). Ce document fixe le protocole à exécuter sur
Pixel 6a. Les tests JVM ne démontrent aucune amélioration sonore.

## 1. Conditions à comparer (à l'aveugle si possible)

| Code | Condition | Comment la produire |
|---|---|---|
| A | Son original | Bypass A/B (A · ORIGINAL) ou sortie directe de l'application source pour la capture |
| B | SMART Balanced | Personnalité Balanced active, mode #23 |
| C | SMART Immersive v0.8 | APK `v0.8.0-alpha01` (archive) ou comparaison mémorisée avant mise à jour |
| D | Nouveau SMART Immersive v0.9 | Personnalité Immersive active, mode #24 |

Écouter A puis B, C, D sur les mêmes extraits, au même volume, avec le même casque (filaire de
préférence ; noter le modèle). Faire au moins deux passes dans un ordre différent pour limiter
le biais d'ordre. Ne pas regarder l'écran pendant l'écoute (cacher l'overlay ou l'éteindre).

## 2. Styles et passages

| # | Style | Passage à isoler | Ce que l'on écoute |
|---|---|---|---|
| 1 | Classique / orchestral | montée progressive vers un climax | ampleur progressive, pas d'agressivité, pas de bouillie |
| 2 | Piano / ambient contemplatif | passage calme, long | profondeur, flottement, discrétion |
| 3 | Chanson voix + guitare | couplet intime avec voix seule | proximité de la voix, intelligibilité, pas de masquage |
| 4 | Pop / rock produit | refrain dense | largeur, relief, absence de dureté, niveau stable |
| 5 | Électronique rythmique | motif de basses + montée | mouvement lent, pas de pompage, pas de saturation |
| 6 | Jazz acoustique | solo contrebasse / cymbales | timbre préservé, air, pas de sibilance |
| 7 | Musique de film | silence → entrée massive | relâchement puis enveloppement |
| 8 | Capture externe (YouTube / Musicolet / navigateur) | lecture réelle | voir aussi AUDIT_CAPTURE_V090 : le son source s'ajoute à la copie traitée |

## 3. Grille de notation (par extrait et par condition B/C/D vs A)

Noter de −2 à +2 (ou « N/A ») :

- **Naturel** : fidélité, pas d'artifice.
- **Profondeur / enveloppement** : sensation d'espace.
- **Voix** : présence, intelligibilité, aucun masquage.
- **Largeur / relief** : ouverture sans dureté.
- **Mouvement** : fluide, lent, jamais brusque (observer aussi sur 30 s).
- **Discret quand il faut** : le système sait-il ne rien faire (passages calmes, silence) ?
- **Fatigue** : gêne après 10 min.
- **Préférence globale** : A, B, C ou D.

Relever aussi : niveau perçu, éventuels échos (surtout en capture externe), clics, pompage,
sibilance, perte de basses, canal déséquilibré, latence gênante en vidéo.

## 4. Vérifications subjectives et techniques à faire pendant l'écoute

- Vérifier que L et R sortent tous les deux (casque, morceau stéréo, balayage).
- Vérifier la stabilité du niveau entre A et B/C/D (pas de saut de volume).
- Vérifier que SMART Immersive ne change pas de caractère brutalement après un silence ou un
  changement de section.
- Vérifier que SMART Balanced reste proche de l'original.
- Noter la version, la date, le casque, le volume, la température de l'appareil et la batterie
  consommée pendant 15 min (CPU/RAM via les options développeur ou `adb shell dumpsys`).

## 5. Critères de conclusion

- **SMART Balanced naturel** : aucune dégradation nette perçue vs A sur ≥ 6 extraits sur 8.
- **SMART Immersive v0.9** : préféré à C (v0.8) sur ≥ 5 extraits sur 8, sans jamais perdre la
  voix ni devenir agressif, avec des transitions jugées progressives.
- **Savoir ne rien faire** : sur les passages calmes, D ne doit pas « sur-traiter » de façon
  audible.
- Si ces critères ne sont pas atteints, les seuils de l'ArtisticDirector devront être revus
  (confiance, pentes, plafonds) avant de présenter l'Immersive comme abouti.

## 6. Résultats

**Aucun résultat d'écoute n'est disponible pour v0.9.0-alpha01.** Les tests JVM décrivent la
sécurité numérique, pas le rendu sonore.
