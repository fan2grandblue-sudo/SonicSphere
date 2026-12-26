# Interface Plasma (HTML) — intégration v0.4

## 1. Principe

Sonic Sphere 0.4 affiche les **7 pages HTML fournies** dans un **unique WebView** hébergé par l'unique `MainActivity` (`SonicAppRoot` → `PlasmaScreen.kt`). Aucune autre page HTML n'est créée, aucune activité n'est ajoutée.

| Fichier source (conservé verbatim dans `docs/plasma-html-source/`) | Asset hors-ligne (`app/src/main/assets/plasma/`) |
|---|---|
| `anim_2_orbe_ondes_plasma (1).html` | `home.html` |
| `sonic_sphere_modes_plasma.html` | `modes.html` |
| `sonic_sphere_studio_plasma.html` | `studio.html` |
| `sonic_sphere_presets_plasma.html` | `presets.html` |
| `sonic_sphere_visualizer_plasma.html` | `visualizer.html` |
| `sonic_sphere_widget_android_4x2.html` | `widget.html` |
| `sonic_sphere_settings_langue_couleurs_th_me.html` | `settings.html` |

Modifications mécaniques appliquées aux assets (rien d'autre n'est changé) :
1. `<script src="https://cdn.tailwindcss.com...">` → `<script src="vendor/tailwind.js">` (Tailwind Play CDN vendorisé, licence MIT).
2. Liens Google Fonts → `<link rel="stylesheet" href="vendor/fonts.css">` (26 woff2 locaux : Wix Madefor Display, Ubuntu, Red Hat Mono — OFL 1.1 ; Material Symbols Outlined — Apache-2.0).
3. `<script src="bridge.js">` avant `</body>`.

L'application n'a **pas** la permission `INTERNET` : tout chargement externe est impossible.

## 2. Pont `bridge.js` ↔ `PlasmaBridge`

- Interface JavaScript exposée : `window.SonicBridge` avec `ready(page)`, `tools()`, `nav(url)`, `post(kind, arg)`.
- API injectée dans la page : `window.Sonic.applyState(json)` et `window.Sonic.applyAudio(json)`.
- `PlasmaScreen.kt` pousse :
  - l'état (`buildPlasmaStateJson`) à chaque émission de `HubState` / `profiles` ;
  - les mesures audio toutes les 66 ms (~15 Hz) : spectre 48 bandes (`hub.copySpectrum`), `rms`, `peak`, `beat` (onset réel).
- Les clics des contrôles mappés sont interceptés en phase de capture sur `document` : le script d'origine de la page ne s'exécute pas pour ces contrôles, puis l'état natif revient et réécrit le DOM. Les valeurs affichées sont celles du moteur (aucun BPM, dB, %, FPS ou compteur inventé).
- Les canvas d'origine sont clonés ; les appels de dessin des canvas détachés sont neutralisés (`CanvasRenderingContext2D.prototype`), et `bridge.js` dessine avec le spectre/niveau/onset réels.
- Navigation : `shouldOverrideUrlLoading` + délégation JS bloquent toute sortie. `PlasmaControl.pageForUrl` résout uniquement les 7 pages ; `SonicSphereHome.html` (non fourni) → `home`, `PlasmaSettings.html` → `settings` ; tout le reste est refusé avec un toast.

| Action `post(kind, arg)` | Traitement |
|---|---|
| `power` (`on`/`off`) | `hub.play(); hub.setBypass(false)` / `hub.setBypass(true)` |
| `mode` (libellé ou code) | `PlasmaControl.modeForCode` → `hub.selectMode` |
| `bass`, `clarity`, `space` | `hub.setQuickTone` |
| `preset` (Music…) / `presetById` / `presetCycle` | `hub.applyPresetById` / `hub.cycleHomePreset` |
| `smart` | `hub.startSmart()` / `hub.stopSmart()` |
| `bypass` | `hub.setBypass` (A/B Studio) |
| `eqBand` (`col:delta`) | `hub.adjustStudioEq` (colonnes 0–4 → bandes 1,3,5,7,9) |
| `dsp` (`kind:on/off`) | `hub.toggleStudioDsp` (bass, clarity, widener, warmth) |
| `visual` | `hub.setDefaultVisualizer` |
| `lang`, `theme`, `rhythm`, `bt` | `hub.setUiPref` |
| `color` | `hub.setAccent` |
| `savePreset` | `hub.savePresetQuick` |

## 3. Outils natifs dans la même fenêtre

- Appui long sur le logo `blur_circular` (détecté en JS pour ne pas gêner le bouton retour des Paramètres) → `SonicBridge.tools()` → `ModalBottomSheet` Compose : Lire/Arrêter, Widget 4×2, puis les écrans Compose v0.3 (`LegacyAppRoot` : Accueil, Modes, Studio, Profils, Appareils, MIX, SMART, Diagnostic, Découvrir, Guide) affichés dans la même fenêtre avec un bouton de fermeture.
- Le widget HTML (`widget.html`) s'ouvre dans le WebView (un widget `RemoteViews` ne peut pas contenir de WebView) avec un bouton « ← Accueil Plasma » ; les widgets Android natifs existants sont conservés.
- Bouton Retour : ferme l'outil/le tiroir, sinon revient à l'accueil Plasma, sinon quitte l'application.

## 4. Réglages persistés

`EngineHub` stocke dans ses préférences : `ui_lang`, `ui_theme`, `rhythm_sync`, `bt_detect`, `studio_widener`, `studio_warmth`, `quick_bass`, `quick_clarity`, `quick_space`, et `accent_key` (partagé avec l'ancien thème Compose).

- Quatre palettes HTML ↔ accents réels : ULTRAVIOLET→`nebula`, COBALT & ICE→`azure`, AMBER TITANIUM→`ember`, ABYSSAL CYAN→`cyan`.
- « Synchronisation Rythme » : active/désactive la pulsation d'onset réel dans les animations (l'amplitude reste réelle).
- « Détection Casque Bluetooth » : quand une route `BLUETOOTH` devient active (et hors Original/CUSTOM/SMART/MIX), applique le mode réel `HEADPHONE_ADAPT` une fois par connexion. **Non testable sans casque Bluetooth.**

## 5. Limites connues

- Le rendu WebView dépend du moteur Chromium du système (Android System WebView). Sur l'émulateur logiciel, Tailwind met ~10–15 s à générer les styles au premier affichage et le canvas tourne à 7–11 FPS ; la fluidité sur téléphone réel n'a pas été mesurée.
- Les polices et Tailwind sont embarqués (≈1,9 Mo) ; le CDN Tailwind dans un WebView émet un simple avertissement console.
- La langue choisie ne traduit que les libellés fournis dans la page Paramètres (le reste des pages n'a pas de variantes linguistiques fournies).
- Le thème clair ne s'applique qu'à la page Paramètres (classe `theme-light` d'origine) ; « Auto » suit `prefers-color-scheme`.
- Le routage audio externe (Musicolet, audio système) reste hors de portée de l'API publique Android : voir `docs/OPEN_SOURCE_RESEARCH_V04.md`.
