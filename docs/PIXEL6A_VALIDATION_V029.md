# Validation Pixel 6a / Android 16 — v0.29.0-alpha01

**État : NON RÉALISÉE.** Aucun appareil Pixel 6a, aucun Android 16, aucun émulateur, aucun test instrumenté n'était disponible pendant cette session. Ce document est le protocole à suivre ; il n'apporte aucune preuve.

## 1. Pourquoi c'est indispensable

- Les mesures v0.29 sont **JVM desktop** (VM partagée) : elles ne disent rien du temps réel, de la latence, de la charge CPU, de la chauffe ni de l'autonomie sur un téléphone.
- **Personne n'a écouté** les rendus : les craquements décrits sur « Hikaru Nara » (Your Lie in April OP1), « Black Sorrow » et « Cyberpunk OST » ne peuvent être déclarés corrigés sans écoute sur ces morceaux (non disponibles ici).
- La stabilité de la Reverb Room, l'absence de alternance voix/basses et le rendu des gestes (DIRECTOR / CINEMATIC / DREAMSCAPE) sont mesurés, pas entendus.

## 2. Préparation

1. Installer l'APK Release v0.29.0-alpha01 (versionCode 36) sur Pixel 6a ; vérifier `sha256sum` (voir [RELEASE_NOTES_V029.md](RELEASE_NOTES_V029.md)).
2. Importer dans Sonic Sphere : « Hikaru Nara » (Goose house), « Black Sorrow », un extrait de la bande originale de Cyberpunk (morceaux de l'utilisateur, non fournis avec le dépôt), + 2 morceaux calmes (piano) et 1 morceau très chargé en basses.
3. Casque filaire ou Bluetooth (noter le modèle), volume à 50–70 %.

## 3. Grille d'écoute (à remplir pour chaque morceau × style)

| # | Critère | DIRECTOR | CINEMATIC | DREAMSCAPE | Commentaire |
|---|---|---|---|---|---|
| 1 | **Craquements / micro-coupures** sur les kicks et les montées de basses (0 = aucun, 5 = permanent) | | | | comparer avec v0.28 |
| 2 | **Alternance voix/basses** : la voix baisse-t-elle quand la basse frappe ? | | | | |
| 3 | **Voix** : intelligible, stable, non écrasée, non étouffée | | | | |
| 4 | **Basses** : ni gonflées, ni coupées, impact conservé | | | | |
| 5 | **Dynamique** : les nuances calme → fort sont-elles conservées ? (pompage ?) | | | | |
| 6 | **Reverb Room** : reste-t-elle présente, naturelle, sans disparition ni coupure de queue sur les pauses ? | | | | style DREAMSCAPE surtout |
| 7 | **Gestes** : balayages, convergences/divergences, cercles (huit, spirale), profondeur, changements d'orientation — synchronisés à la musique ou mécaniques ? | | | | |
| 8 | **Identité des styles** : DIRECTOR naturel / CINEMATIC ample et théâtral / DREAMSCAPE libre et organique — différences audibles ? | | | | |
| 9 | **Sons ajoutés** : aucun bruit, souffle, artefact, écho parasite ? | | | | |
| 10 | **Ressenti global** vs v0.28 (mieux / pareil / moins bien) | | | | |

## 4. Vérifications techniques sur appareil

- [ ] Lecture en continu 10 min sur un morceau à basses lourdes sans coupure ni craquement (écran allumé, puis éteint).
- [ ] Stabilité de la lecture après changement de style en cours de lecture (DIRECTOR → CINEMATIC → DREAMSCAPE) : pas de clic, pas de silence.
- [ ] Pause / reprise : la queue de réverbération dure naturellement, sans coupure sèche ; pas de « bouffée » de réverb au redémarrage.
- [ ] Changement d'application / verrouillage d'écran / notification : pas de glitch.
- [ ] Charges CPU / mémoire / chauffe / autonomie : relever avec `adb shell dumpsys cpuinfo`, `adb shell dumpsys meminfo com.sonicsphere` et la batterie (30 min de lecture), comparer avec la v0.28.
- [ ] `adb logcat` : aucune exception, aucun `AudioTrack underrun` répété.
- [ ] Pages mémoire 16 Ko : non vérifié spécifiquement pour la v0.29 (héritées de la v0.28).

## 5. Critères d'acceptation de la mission (statut)

| Critère | Statut |
|---|---|
| 1. Plus de craquements sur les morceaux à basses lourdes | **Non validé** (pas d'écoute ; non testé sur les morceaux cités) |
| 2. Reverb Room stable et queue naturelle | **Mesuré** (0 coupure, queue −41,6 / −54,9 / −79,7 dBFS) ; **non écouté** |
| 3. Voix, basses, dynamique préservées | **Mesuré** sur panel synthétique/brut (voix p05 +0,12…+0,22 dB, Δsub −0,64…−0,92 dB, Δ dyn. −0,67 dB) ; **moins bon** sur masters denses (−0,75 dB de dyn. en moyenne, voix p05 −4,1 sur `electronic_dense`) ; **non écouté** |
| 4. Gestes expressifs synchronisés, non mécaniques | **Mesuré** (gestes 3,1–4,5 s, suivi DROP/BREAK) ; **non écouté** |
| 5. Identités DIRECTOR / CINEMATIC / DREAMSCAPE distinctes | **Mesuré** (side, azimut, réverb.) ; **non écouté** |
| 6. Aucun son ajouté | **Mesuré** (passthrough bit-exact à l'arrêt ; aucun générateur dans l'étage) ; **non écouté** |

**Aucun critère n'est déclaré validé à l'écoute.** Le tableau ci-dessus doit être rempli sur appareil avant toute release stable.
