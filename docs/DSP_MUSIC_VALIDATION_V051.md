# Validation audio sur musique réelle — Sonic Sphere v0.5.1-alpha01

Date : 26/12/2026. Ce document sépare strictement :

- les **mesures numériques** (hôte / tests JVM / fichiers) ;
- les **vérifications sur émulateur Android 15** (sans sortie audio, `-no-audio`) ;
- les **tests d'écoute réels** (casque / Pixel 6a physique) : **NON VÉRIFIÉS** ;
- les **mesures sur Pixel 6a** : **EN ATTENTE**.

Statuts : **VERIFIED** (testé et confirmé) · **PARTIALLY VERIFIED** (une partie testée, le reste
en attente) · **NOT VERIFIED** (non testé).

## 1. Piste de référence fournie par le propriétaire

Lien fourni : `https://youtu.be/E9o_M83c5tg?is=fSON6cTRoXh45YD-` (vidéo tierce « Alien Stage —
Black Sorrow », contenu sous droits).

- Téléchargement impossible : YouTube renvoie un contrôle anti-robot (« Sign in to confirm you're
  not a bot »).
- Contenu tiers protégé par droits d'auteur : il n'a **pas** été téléchargé, converti, copié ni
  redistribué.
- **Statut : NOT VERIFIED.** La validation utilise à la place une piste légale (voir §2).

## 2. Piste MP3 de référence légale (CC0)

`reference_cc0_medley.mp3` — médley assemblé à partir des 7 pistes WAV originales CC0 du projet
(`tools/gen_test_music.py`, `app/src/test/resources/music/`). Matériel de test, non redistribué
avec l'APK ; le fichier reste hors du dépôt.

| Propriété | Valeur mesurée |
|---|---|
| Taille | 3 001 206 octets |
| SHA-256 | `81a200714ef0d7f86f879f701fe3395785d944ddfdabc7aa8da69d4e6bf81e41` |
| Format | MP3 (MPEG-1 Layer III), VBR, ~114 kbps moyen |
| Durée | 210,05 s (3:30) |
| Fréquence / canaux | 44 100 Hz, stéréo |
| Métadonnées | Titre « SonicSphere Validation Medley (CC0) », artiste « SonicSphere Test Lab », album « CC0 Validation Set », pochette intégrée (JPEG 512 px) |
| Décodage hôte (ffmpeg) | 0 erreur ; 210,05 s → 10 080 000 trames à 48 kHz |
| Niveau | 70 fenêtres de 3 s entre −25,3 et −11,6 dBFS RMS, aucune coupure silencieuse |

### Vérifications émulateur (Android 15, APK Release 0.5.1-alpha01, `-no-audio`)

| Vérification | Résultat | Statut |
|---|---|---|
| Import SAF sans copie, lecture du fichier | « 1 morceau importé », 2 morceaux dans la bibliothèque | VERIFIED |
| Métadonnées réelles | Titre, artiste, album, durée 3:30, pochette cyan affichée dans la fiche | VERIFIED |
| Décodeur | `c2.android.mp3.decoder` créé (logcat), lecture `PLAYING` | VERIFIED |
| Format négocié | « DSP : 44100 Hz · 2 canaux · PCM 16 bits » | VERIFIED |
| Lecture complète | Position 0 → 207,9 s puis auto-avance sur la piste 2 | VERIFIED |
| Seek | 1:56 puis 2:23 après appui sur la barre, position cohérente | VERIFIED |
| Pause / reprise | Bouton Pause puis Lecture, position conservée | VERIFIED |
| PCM décodé réellement traité | SMART (analyse du PCM pré-DSP) produit une décision réelle « 3D Spatial · Musique calme · Confiance 80 % · Intensité 65 % » ; niveau `LIVE` ; spectre/position alimentés | PARTIALLY VERIFIED (preuve indirecte : pas de capture PCM côté appareil) |
| Décodage intégral sans erreur sur l'appareil | Lecture jusqu'à 207,9 s sans erreur ; 0 erreur de décodage journalisée | VERIFIED (émulateur) |
| Écoute réelle du rendu | Aucune sortie audio sur l'émulateur | **NOT VERIFIED** |

> Note : la capture du PCM de sortie de l'appareil (preuve échantillon par échantillon) n'a pas
> été faite ; le fait que le DSP reçoive le PCM décodé est établi par le logcat du décodeur, par
> le format négocié, par la progression, et par l'analyse SMART qui réagit au contenu réel.

## 3. Tests d'écoute requis — statut par mode

Tous les tests d'écoute sur appareil physique sont **NOT VERIFIED** (pas de Pixel 6a, pas de
casque, émulateur sans audio). Le tableau donne, à côté, la **preuve numérique** que chaque effet
modifie réellement le PCM décodé (mesures JVM sur 7 pistes réelles décodées, `RealMusicDspTest`,
v0.5.0 + vérifications v0.5.1). Une mesure numérique ne remplace pas une écoute.

| # | Mode | Écoute physique | Preuve numérique (JVM) |
|---|---|---|---|
| 1 | Original / DSP bypass | NOT VERIFIED | Bit-exact : 1 680 000 trames bypass identiques au PCM décodé retardé de 64 trames (test 120 s) |
| 2 | EQ | NOT VERIFIED | +6 dB à 62 Hz → +3,5 à +4,8 dB mesurés en 40–100 Hz ; −4/−6 dB à 4 kHz → −1,9 à −4,0 dB en 3,5–8 kHz ; 0 écrêtage |
| 3 | Bass enhancement | NOT VERIFIED | +6 dB → +4,0 à +4,1 dB en 40–100 Hz |
| 4 | Sub-harmonic bass | NOT VERIFIED | ENHANCE → +3,5 dB (40–100 Hz), +1,7 dB (100–250 Hz) sur piste électronique |
| 5 | Vocal clarity | NOT VERIFIED | +1,4 dB (voix) et +2,3 dB (acoustique) en 1,5–3,5 kHz |
| 6 | Spatial widener | NOT VERIFIED | side/mid +4,5 dB, corrélation L/R en baisse ; mono inchangé |
| 7 | Warmth | NOT VERIFIED | +2,5 à +2,8 dB (40–100 Hz), −1,3 à −1,8 dB (3,5–8 kHz) |
| 8 | 3D | NOT VERIFIED | 5 modes distincts deux à deux, 0 écrêtage, sortie audible |
| 9 | 4D | NOT VERIFIED | balance L/R > 0,5 (mesuré 1,8–1,9), 0 écrêtage |
| 10 | 8D | NOT VERIFIED | balance L/R 1,8–1,9 ; décorrélation voix mono (corrélation 0,25) |
| 11 | 16D | NOT VERIFIED | balance L/R > 0,25, distinct des autres modes |
| 12 | 360 | NOT VERIFIED | élargit l'image, distinct des autres modes ; changement 8D→360 pendant lecture sur émulateur sans arrêt (UI) |
| 13 | SMART | NOT VERIFIED | Décision réelle sur PCM : électronique → 4D Motion 0,75 ; voix → confiance 0,25 (BPM masqué) ; voir §5 |
| 14 | MIX | NOT VERIFIED | Couvert par `DspProofTest`/`RealMusicDspTest` (couches MIX appliquées au PCM) |
| 15 | A/B comparison | NOT VERIFIED (écoute) | Voir §4 : A bit-exact aligné, fondu 4 ms, écarts mesurés |

## 4. A/B — résultats

### Numérique (JVM)

- A = PCM décodé bit-exact, retardé de 64 trames (1,33 ms) pour être aligné sur B (avance du
  limiteur de sécurité). Un seul flux, un seul moteur, pas de second lecteur.
- Mode « A/B égalisé » : |RMS(B égalisé) − RMS(A)| ≤ 0,27 dB ; A égalisé vs B égalisé 0,18 dB ;
  signal toujours traité.
- **Correctif v0.5.1** : `EngineHub` transmet désormais `abLoudnessMatch` au chemin ORIGINAL ;
  auparavant, basculer en A avec « A/B égalisé » actif perdait l'appariement de niveau.
- **Correctif v0.5.1 (fondu de changement de plan)** : sortie en fondu 4 ms, application du
  nouveau plan à zéro, remise à zéro de l'avance du limiteur (64 trames), fondu d'entrée 4 ms.
  Plus grand saut d'échantillon sur sinusoïde 220 Hz (raccord sans fondu → avec fondu) :
  8D→360 : 0,07 → 0,02 FS ; 8D→bypass : 0,07 → 0,01 FS ; 360→8D+widener : 0,19 → 0,01 FS.
- Bascule A/B en cours de lecture sur musique réelle (`RealMusicDspTest`) : A bit-exact aligné
  après bascule, retour à B effectif, aucun échantillon écrêté.
- 6 tours rapides A/B + A/B égalisé sur 120 ms chacun : 0 écrêté, crête 29 396, retour final en
  bypass bit-exact (48 000 trames vérifiées après stabilisation). Le plus grand pas
  échantillon-à-échantillon sur cette musique percutante (0,70 FS) provient du contenu
  (charleston/caisse claire), pas d'un clic de bascule.

### Émulateur (sans audio)

- Studio : « B · TRAITÉ » → « A · ORIGINAL » → « B · TRAITÉ » pendant la lecture MP3, session
  toujours `PLAYING`, position continue.
- « A/B égalisé » activé → badge « A/B ⚖ » ; désactivé → badge retiré ; lecture continue.
- **Écoute réelle (clics, trous, volume) : NOT VERIFIED.**

## 5. SMART — résultats

- Correctif vérifié : voix seule (score voix ≥ 0,70 et aucune énergie basse < 250 Hz) → la
  confiance de tempo est multipliée par 0,35.
- Mesures JVM (`V051RegressionTest`) : voix 180,07 BPM → confiance **0,25** (masqué) ;
  acoustique 179,90 → **0,34** (masqué, plus de double temps affiché) ; électronique 128,02 →
  **0,74** (affiché) ; basses 100,02 → **0,74** (inchangé) ; dynamique 120,40 / 0,74 (inchangé).
  Seuil d'affichage inchangé : confiance ≥ 0,60 ; aucun BPM inventé.
- Classification : la voix seule est classée `SPEECH`, jamais rythmique.
- Émulateur : SMART arrêté → « Le mode statique « Immersive 360 » reste appliqué » (les réglages
  manuels ne sont pas écrasés) ; SMART démarré → décision réelle sur le MP3 « 3D Spatial ·
  Musique calme · Confiance 80 % · Intensité 65 % » ; SMART arrêté → mode statique restauré.

## 6. Tests de régression ajoutés (JVM)

`V051RegressionTest` (7 tests) et `PlaybackErrorPolicyTest` (7 tests) — tous verts :

| Scénario | Ce qui est vérifié | Résultat mesuré |
|---|---|---|
| Session longue (120 s) | 5 760 000 trames, modes changés en lecture, segments bypass | 1 680 000 trames bypass bit-exact, 0 écrêté, crête 31 785 (0,97 FS), pas max 0,81 FS (contenu percutant) |
| Changements de piste / seek répétés | 40 cycles de reset (48 kHz), 12 cycles en 44,1 kHz stéréo et mono, 96 kHz float | redémarrage bit-exact aligné (0 écart), 0 écrêté, sortie 96 kHz downsamplée ≈ 4 800 trames/cycle |
| Pause / reprise / changement de flux | flush puis reset puis lecture complète vs session neuve | 0 échantillon différent (identique) |
| A/B rapides + A/B égalisé | 6 tours × 4 états de 120 ms, puis 2 s de bypass | 0 écrêté, bypass final bit-exact (48 000 trames contrôlées) |
| Fondu de changement de plan | sinusoïde 220 Hz, 3 bascules de chemin | pas max 0,01–0,02 FS (contre 0,07–0,19 FS sans fondu) |
| Empilement DSP extrême (30 s) | EQ +12 dB ×10, basses +9 dB, compresseur, 8D, master +12 dB | 0 écrêté, crête 29 164 (0,89 FS) ; sinusoïde pleine échelle : 29 164 (0,89 FS) |
| Confiance SMART | voix, acoustique, électronique, basses | voix 0,25 ; acoustique 0,34 ; électronique 0,74 ; basses 0,74 |
| Erreurs / fichiers supprimés | file de 2, 3, 4 éléments ; répétition non/fichier/tous ; file vide ; index hors bornes ; reset/forget | suivi correct, aucun bouclage infini, arrêt propre si tout échoue |

## 7. Mesures Pixel 6a — EN ATTENTE

Aucun Pixel 6a physique n'était disponible. **Non mesurés** : usage CPU, mémoire, consommation
batterie, latence audio, underruns, temps de traitement DSP, performances WebView en lecture,
température et throttling, comparaison bypass / EQ / 8D / 16D / 360 / SMART. Les chiffres de
l'émulateur logiciel (CPU ≈ 48–71 % d'un cœur, RSS ≈ 267 Mo) ne sont **pas** représentatifs et ne
doivent pas être présentés comme des mesures du Pixel 6a.

## 8. Non vérifié (liste honnête)

- Les 15 tests d'écoute sur la piste MP3 de référence.
- La piste YouTube fournie par le propriétaire (anti-robot + droits tiers).
- Toutes les mesures sur Pixel 6a (latence, batterie, thermique, underruns, CPU/DSP, WebView).
- Casque filaire / Bluetooth : débranchement, changement de route (le broadcast
  `AUDIO_BECOMING_NOISY` est protégé et ne peut pas être injecté par adb ; pas de matériel).
- Appels réels (l'appel entrant simulé par l'émulateur vérifie le focus audio : PAUSED puis
  reprise), écran verrouillé réel, décodeur matériel en échec.
- Capture PCM de sortie de l'appareil.
