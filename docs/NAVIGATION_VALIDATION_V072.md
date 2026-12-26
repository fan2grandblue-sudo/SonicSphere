# Navigation et bouton Paramètres — validation v0.7.2-alpha01

## 1. Cause du bug v0.7.1

- `home.html` utilisait un vrai lien `<a href="../plasma-settings/PlasmaSettings.html" aria-label="Settings">` :
  `bridge.js` interceptait tous les `a[href]` **avant** le garde `if (!S) return;` et appelait
  `SonicBridge.nav(...)` → `PlasmaControl.pageForUrl("PlasmaSettings.html")` → `settings`.
- `modes.html`, `studio.html`, `presets.html`, `visualizer.html` (et `widget.html` sans aucun
  contrôle) utilisaient `<button type="button" aria-label="Settings">` **sans action**. Le
  gestionnaire ajouté en v0.6/v0.7 dans `bridge.js` se trouvait **après** `if (!S) return;` :
  avant la première publication d'état (state non encore reçu), le clic était ignoré. De plus
  le pont ne traitait que `header button` ; aucun vrai lien, aucune navigation réelle.
- `settings.html` pointait vers `../anim-plasma-orb/SonicPlasmaWave.html` sans distinguer un
  retour « écran précédent » d'un retour accueil.
- Navigation HTML plate : `currentPage` unique, retour Android → toujours `home`.
- `LegacyAppRoot` : un seul écran `screenName`, Retour Android → toujours Accueil, aucun bouton
  Paramètres dans la barre supérieure.

## 2. Correction

### HTML / pont

- Toutes les pages (`home`, `modes`, `studio`, `presets`, `visualizer`, `widget`) ont un
  **lien réel** `<a href="settings.html" aria-label="Settings">` (le widget reçoit aussi le
  sien). Un seul écran de paramètres : `settings.html` / `AppScreen.SETTINGS`.
- `bridge.js` traite le clic Paramètres **avant** le garde `if (!S) return;`, ainsi que
  `[data-sonic-back]` sur la flèche de `settings.html` → `SonicBridge.back()`.
- `SonicBridge.back()` est exposé par `PlasmaBridge` et pilote la pile réelle.
- Toutes les navigations passent par `SonicBridge.nav()`, jamais par une animation ou une page
  vide ; une page inconnue est signalée par un toast, un lien externe est bloqué (hors-ligne).

### Pile de navigation (`NavigationHistory`, JVM pur)

- Une seule occurrence par écran : naviguer vers un écran déjà présent dépile jusqu'à lui ;
  naviguer vers l'écran courant est sans effet.
- `back()` dépile et renvoie l'écran précédent ; à la racine, renvoie `null`.
- `reset(root)` vide la pile ; profondeur maximale 16 ; `snapshot()`/`restore()` pour la
  sauvegarde d'état.
- `SonicAppRoot` : `rememberSaveable(stateSaver = NavigationHistorySaver)`, retour Android
  (`BackHandler`) : sheets → historique → `finish()` à la racine. Les URLs HTML passent par
  `PlasmaControl.pageForUrl` (7 pages).
- `LegacyAppRoot` : pile `rememberSaveable` des noms `AppScreen`, flèche retour réelle, Retour
  Android vers l'écran précédent, bouton **Paramètres** (icône) présent dans la barre
  supérieure de tous les écrans.

## 3. Écrans couverts

- HTML : Accueil, Modes, Studio, Préréglages, Visualiseur, Paramètres, Widget (accès Settings
  depuis chacun ; sous-pages MIX/SMART/Historique/Bibliothèque/Lecteur sont dans les outils
  Compose ou les sheets natifs, qui appellent tous `EngineHub`/`navigate`).
- Compose (outils legacy) : Accueil, Modes, Studio, Préréglages, Appareils, Visualiseur,
  Paramètres, MIX, SMART, Diagnostic, Découvrir, Guide — tous joignent Paramètres par la barre
  supérieure ; le retour restaure l'écran précédent.
- Le sheet Musique (bibliothèque/lecteur) et le sheet Outils se ferment d'abord au Retour, sans
  perdre la page HTML sous-jacente (même WebView, état conservé).

## 4. Tests (JVM, VERIFIED)

- `NavigationHistoryTest` (9) : Settings depuis chaque page et retour, retour Accueil, racine
  `null`, non-doublon, pile imbriquée ordonnée, restauration après mort de process, entrées
  corrompues, borne de profondeur, reset, noms d'écrans legacy.
- `NavigationAssetsTest` (5) : lien Settings réel sur les 7 pages HTML, plus de bouton mort,
  retour `data-sonic-back`, ordre du gestionnaire avant le garde, `NB.back`/`NB.nav`,
  routage des 7 pages, suppression des scripts synthétiques, 6 styles, panneau volume injecté.
- `PlasmaControlTest` (existant) : routage des URLs des 7 pages et blocage des inconnues.

## 5. Limites / non vérifié

- Le comportement tactile réel du WebView (clics sur les liens, bouton Retour Android,
  restauration d'état) n'a pas été exécuté sur appareil/émulateur : **NOT VERIFIED**.
- Vérifier sur Pixel 6a : Paramètres depuis chaque page, flèche retour de Settings, Retour
  Android depuis Settings puis depuis une page intermédiaire, fermeture des sheets, conservation
  de la page après rotation.
