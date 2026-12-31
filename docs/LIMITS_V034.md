# Limites V0.34 — ce qui n'est pas validé ou pas possible

## 1. Absence de validation sur appareil et à l'écoute

- **Aucune écoute humaine** n'a été faite : tous les résultats sont des mesures de signal (WAV,
  CSV) et des invariants de rendu.
- **Aucune mesure sur Pixel 6a / Android 16** pour cette version. Les chiffres CPU, mémoire et
  temps réel sont mesurés sur **JVM desktop** (48 kHz, blocs de 256) ; ils ne préjugent pas des
  performances Android (JIT, thermal, AudioFlinger, AudioPlaybackCapture).
- L'APK Release est construit et vérifié (package, signature, versionCode, SHA-256) mais **n'a
  pas été installé ni lancé** sur téléphone dans cette session.

## 2. Prélecture

| Source | Préanalyse fichier | Prélecture tampon | Temps réel |
|---|---|---|---|
| WAV PCM local (MediaStore/ContentResolver) | **oui** (timeline + SSSCORE2) | non nécessaire | non |
| MP3 / AAC / FLAC / OGG locaux | **non** (pas de décodeur hors ligne branché) | non (pas de capture locale) | **oui** |
| Sources externes capturées (YouTube, Musicolet, etc. via AudioPlaybackCapture) | non | **oui** (D = 0,5/1/2/3 s, recommandé 1,0 s) | oui si buffer OFF ou repli |
| Sources exclues de capture / DRM / politiques `allowAudioPlaybackCapture=false` | non | non | **oui** |
| Flux réseau non capturables | non | non | **oui** |

- La « prélecture » externe est un **retard fixe** : elle ne voit que les échantillons déjà
  capturés, jamais le futur non encore produit. Elle ajoute D ms de latence audio.
- L'analyseur futur est un détecteur de signaux (RMS, pente, saut, bandes) : il ne reconnaît pas
  les instruments, les paroles ni les sections ; sa confiance est une marge, pas une probabilité.
- Le buffer est un anneau de **2 MiB fixes** alloué pour 3 s quel que soit le profil ; le
  changement de profil vide le buffer (amorçage silencieux de D échantillons).
- En mode SMART avec source externe, `EngineHub` active le profil 1,0 s ; les autres profils
  sont sélectionnables par API (`EngineCore.setLookaheadV034`) mais pas exposés dans l'UI.
- La synchronisation position↔timeline pour les fichiers locaux suppose que la position du
  lecteur Media3 est fiable ; un seek déclenche un flush du buffer de prélecture (et le follower
  V0.30 gère la resynchronisation de la timeline). Aucun test sur appareil n'a validé le
  comportement réel de Media3/AudioPlaybackCapture lors des pauses, changements de sortie ou
  interruptions téléphoniques : seuls les mécanismes internes (flush, rearm, fallback, reset)
  sont testés.

## 3. Spatialisation

- Sortie **stéréo 2 canaux** : pas de HRTF personnalisée, pas de transauralisation, pas de
  canaux verticaux. L'élévation est une **illusion partielle** (indices pinna 3,2–5,2 kHz, tilt
  > 6 kHz, couplage distance/air/réverbe) qui ne donne pas une localisation verticale fiable.
- La profondeur reste une approximation psychoacoustique (ITD, filtre d'air, retard lointain,
  gain de distance, réverbe) ; elle n'est pas équivalente à un rendu binaural mesuré.
- La largeur et les mouvements dépendent du contenu : sur un matériau mono/très corrélé, les
  indices binauraux sont limités par la protection de la compatibilité mono.
- Les mesures de pan/side/corrélation sont des indicateurs de signal, pas une preuve de
  perception : aucune étude d'écoute n'a été menée.

## 4. Balance

- Le servo final n'apprend le biais que lorsque la scène est « calme » (|azimut| < 0,18) ; si le
  directeur bouge en permanence, aucune correction finale n'est apprise.
- Sur les signaux à un seul canal (panoramique dur), la balance relative est dominée par la
  fuite wet : les agrégats de biais excluent ces signaux et vérifient seulement la conservation
  du côté.
- Les corrections bornées (±2,4 dB par bande) ne peuvent pas corriger un déséquilibre matériel
  supérieur ; elles ne visent que les biais introduits par Sonic Sphere.
- Le côté dry reçoit un élargissement symétrique partiel (puissance 0,65 du side boost wet) :
  l'image d'origine est donc encore légèrement élargie, pas strictement inchangée.

## 5. Intelligence musicale et protection

- Rôles et contenus sont des heuristiques de bandes/énergie : `SYNTH` reste UNKNOWN,
  `MELODIC` n'est jamais fiable, aucune séparation d'instruments n'est réalisée.
- Les seuils de confiance ne sont pas calibrés statistiquement.
- Le garde de mouvement voix peut réduire le mouvement d'un instrument médian lors d'un passage
  sans voix (détection par bandes).
- Le protecteur peut encore réduire le wet texture (plancher 0,55) sur les signaux très
  compressés ; le compromis réduction/distorsion n'a pas été validé à l'oreille.
- Le mode dégradé automatique (CPU insuffisant) n'est pas déclenché par une surveillance de
  charge dans l'app : seule l'API `lookaheadFallbackV034()` existe ; aucun seuil automatique
  n'est branché dans `EngineHub`.

## 6. Documentation ≠ connexion ≠ fonctionnement

Sont réellement **connectés** dans l'application (`EngineHub` → `SmartEngine` → `EngineCore`) :
`enableSpatialV034`, `setMusicSpatialV034`, `LookaheadProfileV034.RECOMMENDED` pour sources
externes, `SpatialScoreAnalyzerV034` pour WAV locaux, `timelineCue`, `ProtectionCoordinatorV034`.
Sont **testés isolément** (JVM) mais non exerçables sans appareil : capture AudioPlaybackCapture,
Media3, sorties audio, interruptions Android, permissions. Les profils 0,5/2/3 s et les modes
sans prélecture ne sont pas exposés dans l'interface.
