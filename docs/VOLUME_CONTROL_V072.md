# Volume logiciel indépendant — v0.7.2-alpha01

## 1. Principe

Gain appliqué au **signal flottant interne** dans `EngineCore`, après le master gain et la
normalisation, avant le limiteur de sécurité et `AudioTrack`. Le volume multimédia Android
n'est jamais modifié. Le volume est indépendant de la spatialisation, de MIX, de SMART, de la
normalisation et de l'égaliseur.

## 2. Plage et loi de gain

- Plage **0…150 %**, pas de 5 % pour les boutons −/+ ; curseur continu 0…150.
- Loi **linéaire en amplitude** : `gain = pourcentage / 100` (pas une loi dB par pas de 5 %).
- 0 % → silence ; 100 % → 0 dB (unité) ; 150 % → **+3,52 dB**.
- Mute facultatif : force le gain à 0 sans perdre le pourcentage sélectionné ; un pas + ou
  Unmute restaure le niveau choisi.
- Affichage UI : `% · dB` (ex. `125 % · +1,9 dB`), MUTE, réduction du limiteur et
  avertissement si le limiteur agit avec un volume > 100 %.

| Réglage | Gain amplitude | dB |
|---|---|---|
| 0 % / Mute | 0 | −∞ (affiché −120) |
| 50 % | 0,50 | −6,02 |
| 80 % | 0,80 | −1,94 |
| 100 % | 1,00 | 0,00 |
| 120 % | 1,20 | +1,58 |
| 150 % | 1,50 | +3,52 |

## 3. Protection et lissage

- **Lissage** : coefficient exponentiel par échantillon, constante de temps 30 ms ; aucune
  variation brutale, aucun clic (vérifié : pas maximal < 0,03 sur un saut 20 % → 150 %).
- **Anti-clipping** : le limiteur de sécurité (look-ahead, plafond ~0,97) est placé après le
  volume et la normalisation. Un boost 150 % sur un signal à 0,9 (1,35 avant limiteur) sort
  ≤ 0,98, sans NaN. La réduction du limiteur est exposée (`limiterGrDb`) et l'UI prévient que
  le curseur au-delà de 100 % peut être compensé par le limiteur.
- **Bypass** : si normalisation OFF, volume 100 % et A/B loudness match off, le chemin rapide
  historique reste bit-exact (latence gérée par `PcmDspStage`). Dès que le volume ou la
  normalisation est actif, le signal bypassé passe par l'étage de gain et le limiteur ; un
  verrou évite tout saut de latence si l'on revient à 100 % pendant que le bypass reste actif.
- Ordre : `effets → master gain → normalisation → volume → crossfade bypass → limiteur`.

## 4. Persistance

- Payload versionné `sonicsphere.output-state` v1 (`OutputSettingsCodec`) dans
  `sonic_sphere_prefs` (`output_state_v1`) : `volumePercent`, `muted`, mode/cible/intensité/
  transition/protection/boost/cut de normalisation.
- Sauvegarde sur chaque changement (boutons, curseur, bridge HTML, Compose).
- Restauration dans `EngineHub.loadSettings()` puis application au moteur ; **aucune lecture
  audio n'est démarrée** au démarrage.
- Valeurs corrompues / version future / hors bornes : `null` (défauts 100 %, non mute,
  normalisation OFF) ou assainissement (`0…150`, cible −24…−12, etc.).
- `resetSettings()` remet volume 100 %, mute off, normalisation OFF.

## 5. Interfaces synchronisées

| Interface | Contrôles | Source |
|---|---|---|
| Accueil HTML (`home.html`) | panneau injecté : libellé `% · dB`, −, curseur 0–150, +, MUTE, mode normalisation ‹ › | `window.Sonic.applyState` (état moteur réel), actions `SonicBridge.post` |
| Paramètres HTML (`settings.html`) | même panneau + boutons OFF/TRACK/SMART, cible LUFS, intensité, transition, protection crêtes, niveau mesuré/source | idem |
| Accueil Compose (`HomeScreen`) | volume −5/+5/Mute, curseur, cible, modes OFF/TRACK/SMART, mesure/source | `HubState` via `EngineHub` |
| Paramètres Compose (`SettingsScreen`) | section complète Volume & normalisation | `HubState` |
| Mini-lecteur / notifications / widgets natifs | inchangés (pas de surcharge) | — |

Toutes les vues lisent le même `HubState` ; une modification depuis une interface est publiée
à 20 Hz (5 Hz en économie d'énergie) et répercutée dans les autres. `bridge.js` déduplique les
états identiques ; les curseurs HTML envoient le volume en direct sur `input` et `change`, et
les valeurs reçues du moteur sont toujours réaffichées (y compris pendant/après un glissement
ou si le curseur garde le focus), ce qui empêche toute divergence entre les interfaces.

## 6. Limites

- Le widget Android et l'overlay natif ne proposent pas de curseur de volume en v0.7.2 (choix
  de ne pas surcharger ; accès rapide via l'accueil HTML/Compose et les Paramètres).
- Le volume est propre à Sonic Sphere ; le volume Android reste actif en parallèle.
- UI non vérifiée visuellement sur appareil/émulateur : voir checklist Pixel 6a.
