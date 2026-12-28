# Pipeline audio — Sonic Sphere v0.20.0-alpha01

**Périmètre :** bus d'ambiance « SMART Immersive 2.0 » et son intégration au moteur de lecture. 100 % Kotlin procédural original, aucune nouvelle dépendance audio, aucun échantillon.

## 1. Vue d'ensemble du chemin du signal

```
source stéréo (lecture / démo)
   │
   ├─► caractère source (applySourceCharacter)
   │      CINEMATIC : side × 1,05 (largeur +5 %, jamais > +5 %)
   │      DREAMSCAPE : rotation stéréo ±0,18 rad à 0,045 Hz (énergie conservée)
   │      (fondu entrée 120 ms / sortie 100 ms ; aucun effet en DIRECTOR)
   │
   ├─► bus musique ──► ducking borné (0,8 / 1,2 / 1,5 dB ; attaque 12 ms, retour 220 ms)
   │                          │
   ├─► AtmosphereMixer ───────┼──► lit d'ambiance (12 textures, plafond 0,10 / 0,22 / 0,27 FS)
   │      ├─ 12 textures bruit non tonales, normalisées RMS 0,82
   │      ├─ événement one-shot éventuel (10 types, centré, fondu sans clic)
   │      └─ réverbération : 2 banques FDN symétriques 4 lignes (wet 0,16 / 0,26 ; gain 1,4)
   │                          │
   ├─► gain « music-priority » (plafond RMS relatif 0,35 / 0,45 / 0,50 ; lissage 250 ms)
   │      + gain de headroom pré-limiteur (cible crête 0,955) : le lit est réduit si
   │        musique_après_duck + crête_lit dépasse 0,955 ; musique jamais coupée
   │
   └─► somme musique + lit + événement ──► LIMITEUR (plafond 0,97) ──► sortie
```

**Point clé v0.20 :** le lit et les événements sont mixés **avant** le limiteur dans les **deux** chemins de rendu de `EngineCore.kt`. Le limiteur redevient une protection de crête (0,97) et non un traitement permanent. Un garde-fou de sortie borne à ±1,5 uniquement les valeurs non finies ; le signal fini est déjà sous 0,97.

## 2. Textures (12, toutes procédurales, non tonales)

Source commune : bruit blanc/pseudo-aléatoire à graine fixe (`xorshift`), façonné par des filtres biquad/formants, modulations lentes et enveloppes ; **aucun oscillateur, aucune fréquence fixe, aucun accord**. Chaque texture est normalisée en ligne à `TARGET_TEX_RMS = 0,82` puis bornée par le plafond du style.

| id | Nom | Catégorie | Rôle |
|---|---|---|---|
| `sub_drone` | Nappe profonde | DEEP_PAD | Bruit brun passe-bas ≤ 120 Hz, houle 0,06 Hz |
| `air_sheen` | Voile d'air | AIR_TEXTURE | Souffle haute fréquence très doux |
| `night_haze` | Brume nocturne | MYSTERIOUS | Bruit filtré médium, mouvement lent |
| `distant_choir` | Chœur lointain | CINEMATIC | Formants larges sans hauteur fixe |
| `cinema_strings` | Cordes de tension | CINEMATIC | Bruit à formants, tension douce |
| `deep_brass` | Cuivres profonds | CINEMATIC | Souffle grave filtré |
| `tension_riser` | Nappe montante | TRANSITION | Bruit montant, enveloppe lente |
| `crystal_chimes` | Cristaux cristallins | CRYSTALLINE | Éclats de bruit filtrés (pas de partiels fixes) |
| `organic_breath` | Souffle organique | ORGANIC | Bruit façonné type respiration |
| `ethereal_choir` | Chœur éthéré | MYSTERIOUS | Formants aériens |
| `nocturnal_pad` | Nappe nocturne | DEEP_PAD | Nappe sombre, stéréo corrélée |
| `sub_pulse` | Pulsation profonde | DEEP_PAD | Pulsation de bruit grave, sans oscillation tonale |

**Plafonds de style (crête du lit, FS) :** DIRECTOR 0,10 · CINEMATIC 0,22 · DREAMSCAPE 0,27.
**Budgets de textures :** DIRECTOR 1 · CINEMATIC 2 · DREAMSCAPE 3.

## 3. Décisions par style

| Style | Textures cibles | Événements | Ducking max | Plafond RMS lit / musique | Caractère source | Réverbération (wet) |
|---|---|---|---|---|---|---|
| **DIRECTOR** | 1 (`air_sheen` ou `sub_drone` selon analyse) | aucun | 0,8 dB | 0,35 | aucun (préservation maximale) | aucune (sec) |
| **CINEMATIC** | 2–3 (`cinema_strings`, `deep_brass`, `sub_drone`, `tension_riser`, `distant_choir`…) | 3 types cinéma + soft impact ; cooldown 8 s | 1,2 dB | 0,45 | side +5 % | 0,16 |
| **DREAMSCAPE** | 3 (`crystal_chimes`, `organic_breath`, `ethereal_choir`, `night_haze`, `air_sheen`…) | 3 types oniriques ; cooldown 10 s | 1,5 dB | 0,50 | rotation ±0,18 rad, 0,045 Hz | 0,26 |

**NO_OP :** si l'analyse ou la confiance ne justifie aucun ajout, le directeur renvoie un plan sans cible ni événement ; l'UI affiche « Aucun enrichissement nécessaire » et le bus reste muet. Aucun événement n'est préchauffé silencieusement pour simuler une activité.

## 4. Événements one-shot (10 types)

- Historiques v0.18 : `CHIME`, `AIR_SWELL`, `SPARKLE`.
- Nouveaux v0.20 (tous bruit façonné, sans partiel tonal) : `SOFT_IMPACT` (3,0 s), `CINEMATIC_SWELL` (3,6 s), `CINEMATIC_RISER` (3,2 s), `CRYSTAL_SHOWER` (3,6 s), `DREAM_SWEEP` (3,8 s), `ORGANIC_BLOOM` (3,6 s), `CINEMATIC_MARK` (1,8 s).
- Déclenchement : synchronisé à une transition détectée ou à un point de phrase, **rare** (au plus 1 événement retenu par fenêtre, cooldown 8–10 s selon style), jamais en DIRECTOR.
- Placement : panoramique du lit appliqué **avant** l'événement, lui-même centré (pas de biais de canal), enveloppe d'attaque/relâche sans clic, longueur bornée 1,8–3,8 s.
- Télémétrie : `eventsSelected` (proposés par le directeur), `eventsRendered` (réellement synthétisés dans le mix), `eventsCompleted` (rendus jusqu'au bout), `eventKind` du dernier événement.

## 5. Réverbération et stéréo

- **Double banque FDN** : deux réseaux de délais en retour (FDN) à 4 lignes chacun, un par canal, lignes appariées symétriques (retards 29,7 / 37,1 / 41,1 / 43,7 ms, amortissement 0,42, retour 0,70). Entrée milieu +/− 0,25 side, identique pour les deux canaux si la source est mono → sortie symétrique.
- L'ancienne banque unique v0.19 était dégénérée (3 lignes identiques, biais gauche mesuré −4,63 dB) ; elle est remplacée.
- La réverbération est **subtile** (wet 0,16 en CINEMATIC, 0,26 en DREAMSCAPE, 0 en DIRECTOR) et s'éteint proprement quand le lit est désactivé (silence numérique exact au bloc suivant).
- **DREAMSCAPE** : rotation d'énergie conservée `L' = L cos θ + R sin θ`, `R' = −L sin θ + R cos θ`, θ = ±0,18 rad modulé à 0,045 Hz (période 22,2 s). La balance est nulle sur un cycle complet (test JVM < 0,05 dB) ; un extrait partiel peut montrer jusqu'à ~2,2 dB d'écart instantané, c'est la nature du mouvement.
- **CINEMATIC** : matrice milieu/côté avec gain côté +5 % seulement (contre +10 % en v0.19), donc pas d'élargissement excessif ni de biais permanent.

## 6. Priorité musique, ducking et limiteur

1. **Ducking borné** : la musique baisse au maximum de 0,8 / 1,2 / 1,5 dB selon le style, uniquement quand le lit est réellement demandé ; attaque 12 ms, retour 220 ms. La réduction est plafonnée par le style, jamais cumulative avec les événements seuls (un événement sans lit ne déclenche pas de ducking prolongé).
2. **Plafond RMS relatif** : la musique est la référence ; le lit est atténué par `atmoLevelGain` (lissage 250 ms) pour que sa RMS ne dépasse pas 35 / 45 / 50 % de celle de la musique (mesurée avant ducking). En DIRECTOR, le plafond 0,35 garde le lit très discret.
3. **Headroom pré-limiteur** : si `crête_musique_après_duck + crête_lit > 0,955`, un `peakGain` réduit **uniquement le lit** (et l'événement) pour tenir sous 0,955 sans toucher la musique. Si la musique occupe déjà seule tout le headroom, le lit est mis à zéro : la musique reste intacte.
4. **Limiteur** : protection finale à 0,97, avec comptage des blocs actifs ; sur le banc A/B, 0 bloc sur 14 des 15 cas stylés, maximum 0,7 % des blocs (DREAMSCAPE, extrait électronique dense), crêtes de sortie ≤ −0,3 dBFS.
5. **Désactivation / changement de mode** : le lit est coupé au bloc suivant (silence numérique exact) ; le ducking est relâché sans à-coup (220 ms) ; le caractère source est fondu en 100–120 ms ; pas de clic mesuré.
6. **Changement de style** : fondu croisé progressif des cibles de textures (constante de montée du style), badge « transition progressive » tant que le style appliqué diffère du style sélectionné.

## 7. Repli pour appelants historiques

Les appelants qui ne fournissent qu'un plafond de lit (sans style, API v0.18/v0.19) conservent un comportement borné et hiérarchisé : plafond RMS relatif dérivé du plafond de lit (`0,23 + bedCap`, borné 0,30–0,55), ducking générique borné à 1,2 dB, pas de réverbération. C'est ce qui permet aux tests v0.18 de hiérarchie des lits (DIRECTOR < CINEMATIC < DREAMSCAPE) de rester valides sans modification.

## 8. Diagnostics hors temps réel

`AtmosphereDiagnostics` publie un instantané immuable construit sur le thread de contrôle à partir des compteurs du moteur (lus sans verrou long ni travail lourd sur le thread audio) : style sélectionné, style appliqué, état SMART, état du bus, niveaux RMS musique/lit, ducking minimal, crête de sortie, blocs limiteur, textures rendues et contributions, événements sélectionnés/rendus/terminés, latence de décision. Le bassin de mesure A/B est entièrement hors temps réel (fichier `docs/measurements/v020/ab_measurements.csv`).

## 9. Budgets et performances

Aucune mesure CPU/RAM/batterie sur appareil physique n'a été faite. Le coût par bloc reste borné : 12 générateurs de bruit + filtres, 2×4 lignes FDN, un événement actif au plus ; aucun fichier audio, aucune allocation dans la boucle audio (tampons préalloués).
