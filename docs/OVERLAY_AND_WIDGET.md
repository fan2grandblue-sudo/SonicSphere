# Overlay flottant et widgets

L'overlay et les widgets sont **deux composants indépendants** qui lisent le même état réel publié par `EngineHub` (`state: StateFlow<HubState>`). Ni l'un ni l'autre ne prétend qu'un traitement est actif si aucun flux n'est traité : en pause, ils affichent explicitement « En pause — aucun flux traité » (ou « Bypass — son original »).

Statut : **IMPLÉMENTÉE MAIS NON VALIDÉE** — le code compile, mais aucun test sur appareil n'a été réalisé (permission, orientation, launcher, redémarrage).

## 1. Overlay flottant (`overlay/OverlayService.kt`)

### Permission

- `SYSTEM_ALERT_WINDOW` (autorisation spéciale « Afficher par-dessus les autres applications »).
- Vérifiée avec `Settings.canDrawOverlays(context)`. L'application ouvre `Settings.ACTION_MANAGE_OVERLAY_PERMISSION` depuis l'écran Réglages. Depuis Android 11, cet écran ouvre la liste générale « Afficher par-dessus… » : l'utilisateur doit y choisir Sonic Sphere.
- Si la permission manque au démarrage du service, `OverlayService` s'arrête immédiatement et n'affiche rien.

### Fenêtre

- Type `TYPE_APPLICATION_OVERLAY` (API 26+), flags `FLAG_NOT_FOCUSABLE` (ne vole ni le clavier ni le bouton Retour de l'application en dessous) et format translucide. La fenêtre reste de taille réduite (pas de fenêtre plein écran transparente) pour limiter les conflits de touches.
- **Android 12+ (touches non fiables)** : les touches traversant un overlay translucide peuvent être bloquées par le système ; l'overlay Sonic Sphere est donc conçu pour recevoir ses propres touches uniquement sur sa surface visible, pas pour laisser passer des gestes.
- **Écrans sensibles** : les applications bancaires/paiement qui activent `setHideOverlayWindows(true)` masquent automatiquement l'overlay ; c'est normal et voulu par Android.
- **Android 15 (cible 35)** : la présence d'un overlay visible ne suffit plus à exempter un démarrage de service de premier plan depuis l'arrière-plan ; le hub démarre le service depuis une action utilisateur (lecture), pas depuis l'overlay.

### Interface (vues Android natives, pas Compose)

L'overlay est construit avec des `View` Android classiques (le service n'est pas un `LifecycleOwner`) et un thème sombre graphite/bleu électrique cohérent avec l'application.

- **Bulle compacte** : icône sphère + indicateur d'état (lecture / pause / bypass). Un appui ouvre le panneau.
- **Panneau étendu** :
  - titre Sonic Sphere et ligne d'état réelle : « En lecture · <mode> », « En pause — aucun flux traité », « Bypass actif — son original, aucun traitement » ;
  - boutons **Lecture/Pause**, **Bypass**, **MIX** (démarre/arrête), **SMART** (démarre/arrête) avec état actif visible (libellé ✓, pas seulement la couleur) ;
  - **Intensité globale** : `SeekBar` 0…100 % → `EngineHub.setMasterIntensity()` (bornée 0…1,5 ; le texte affiché est le pourcentage) ;
  - **Profils favoris** : les profils étoilés (jusqu'à 4) sont affichés en pastilles ; un appui applique le profil (`applyProfile`). S'il n'y a aucun favori, un texte l'indique ;
  - **Réduire** (retour à la bulle), **Masquer 1 min** (masquage temporaire pendant 60 s puis réaffichage), **Ouvrir l'app** (`MainActivity`), **Fermer** (ferme l'overlay et prévient le hub : `onOverlayClosedByUser()`).
- **Déplacement libre** : glisser la bulle ou l'en-tête met à jour `x`/`y` (distingué d'un appui simple) ; la position est enregistrée dans `SharedPreferences` (`overlay_x`, `overlay_y`) et restaurée au redémarrage.
- **Opacité et taille** : réglages enregistrés dans les préférences (opacité du fond, échelle compacte/étendue).
- **Orientation, densité, découpes** : `onConfigurationChanged` recalcule les bornes d'écran et ramène la fenêtre dans la zone visible (clamp sur la largeur/hauteur de l'écran).
- **Cycle de vie** : démarré par `EngineHub.setOverlayEnabled(true)` (`ACTION_SHOW`), arrêté par `ACTION_HIDE` ou par l'utilisateur ; `onDestroy` retire la vue du `WindowManager`. Le récepteur d'état (`CoroutineScope` + collecte de `EngineHub.state`) est annulé à l'arrêt.

### Limites

- Pas de service de premier plan dédié à l'overlay seul : si l'utilisateur active l'overlay sans lire d'audio, le système peut arrêter le service en arrière-plan (la fenêtre reste normalement visible tant qu'elle est affichée, mais ce point doit être validé sur appareil). Pendant la lecture, `AudioService` est en premier plan et maintient le processus.
- L'overlay n'a pas de réglage de taille manuel en alpha (échelle compacte fixe) — voir `docs/ROADMAP.md`.

## 2. Widgets d'écran d'accueil (`widget/SonicWidgetProvider.kt`)

Technologie : `AppWidgetProvider` + `RemoteViews` (interface Android stable, pas de Glance). Deux fournisseurs indépendants de l'overlay :

| Fournisseur | Disposition | Taille | Contenu |
|---|---|---|---|
| `SonicWidgetProvider` | `res/layout/widget_compact.xml` | 2×1 (`minWidth` 110 dp, `minHeight` 40 dp) | nom/icône, état réel, mode actif, bouton Lecture/Pause, Bypass, accès SMART, ouverture de l'application |
| `SonicWidgetWideProvider` | `res/layout/widget_wide.xml` | 4×2 (`minWidth` 250 dp, `minHeight` 110 dp) | état réel, mode, source traitée, boutons Lecture/Pause, Bypass, MIX, SMART, intensité (chip ±), profils favoris, accès aux réglages (ouverture de l'application) |

Métadonnées : `res/xml/widget_compact_info.xml` et `res/xml/widget_wide_info.xml`, `updatePeriodMillis = 1800000` (30 min, minimum Android), `resizeMode = horizontal|vertical`, `widgetCategory = home_screen`, `targetCellWidth/Height`.

### Actions et actualisation

- Actions envoyées par `PendingIntent` (`FLAG_UPDATE_CURRENT or FLAG_IMMUTABLE`, obligatoire depuis Android 12) vers `SonicWidgetProviderBase.onReceive` : `WIDGET_TOGGLE_PLAY`, `WIDGET_TOGGLE_BYPASS`, `WIDGET_MIX` (démarre/arrête MIX), `WIDGET_SMART` (démarre/arrête SMART), `WIDGET_APPLY_FAVORITE` (extra `profile_id` → `applyProfile`), ouverture de `MainActivity`.
- Après chaque action utilisateur, le widget est **immédiatement** reconstruit à partir de `EngineHub.state.value` et `EngineHub.profiles.value` (mise à jour `AppWidgetManager.updateAppWidget`), puis les widgets sont rafraîchis par `ACTION_REFRESH_WIDGETS` (émis par le hub, déboncé) toutes les ≤ 2 s minimum via `WidgetRefreshGate` pour respecter les limites de fréquence Android. Les rafraîchissements non interactifs sont en outre limités par le hub (sur changement d'état significatif ou toutes les 15 s).
- Si le processus est froid, le récepteur initialise `EngineHub` (`EngineHub.init`) ; sans lecture en cours, l'état affiché est « En pause — aucun flux traité » (jamais un état périmé présenté comme actif).
- `onUpdate`, `onDeleted`, `onDisabled`, `onEnabled` sont gérés par `AppWidgetProvider` ; les widgets survivent au redémarrage du processus (l'état est relu depuis le hub) et à la recréation par le launcher.
- Pas de demande d'épinglage (`requestPinAppWidget`) en alpha : l'utilisateur ajoute le widget depuis le sélecteur du launcher.

### Limites

- L'intensité dans le widget étendu est ajustée par paliers (boutons), pas par un curseur (non supporté par `RemoteViews`).
- Le widget ne montre pas les messages d'erreur détaillés (capture, conflits) : l'application et l'overlay les affichent.
- Comportement réel sur Pixel/Samsung/Xiaomi et après arrêt forcé du processus : **non testé sur appareil**.

## 3. Sources

- https://developer.android.com/develop/ui/views/appwidgets
- https://developer.android.com/develop/ui/views/appwidgets/advanced
- https://developer.android.com/reference/android/widget/RemoteViews
- https://developer.android.com/reference/android/WindowManager.LayoutParams
- https://developer.android.com/about/versions/12/behavior-changes-all
- https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start
