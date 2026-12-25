# Mode MIX — automatisation dynamique

MIX fait évoluer les traitements dans le temps en suivant des **règles configurées par l'utilisateur**. Il ne confond pas son rôle avec SMART :

- **MIX** suit un scénario ordonné (ou pseudo-aléatoire contrôlé) de scènes ; il ne regarde pas le contenu du signal.
- **SMART** analyse le signal et choisit un profil en conséquence.

Code : `app/src/main/java/com/sonicsphere/core/mix/MixEngine.kt`.

## 1. Modèle

- **Scène (`MixScene`)** : nom + liste de `LayerConfig` (n'importe quel type d'effet, mixes et paramètres). Quatre scènes par défaut : « Calme 3D », « Rythmé 4D », « Refrain 8D », « Retour calme » (exemple du cahier des charges).
- **Configuration (`MixConfig`)** :

| Réglage | Champ | Défaut | Plage |
|---|---|---|---|
| Scènes | `scenes` | 4 scènes | 1…12 |
| Types autorisés | `allowedTypes` | tous les 21 | sous-ensemble |
| Types interdits | `forbiddenTypes` | vide | sous-ensemble |
| Durée minimale dans une scène | `minDwellMs` | 10 000 ms | 1 000…120 000 |
| Durée de transition | `transitionMs` | 2 500 ms | 250…15 000 |
| Courbe de transition | `curve` | `EQUAL_POWER` | `LINEAR`, `EQUAL_POWER`, `S_CURVE` |
| Intensité minimale | `intensityMin` | 0,55 | 0…1 |
| Intensité maximale | `intensityMax` | 1,0 | 0…1 |
| Imprévisibilité | `unpredictability` | 0,15 | 0…1 |
| Tempo / comportement | `tempo` | `BALANCED` | `STABLE`, `BALANCED`, `DYNAMIC`, `EXPERIMENTAL` |
| Transitions autorisées | `allowedTransitions` | vide (toutes) | chaînes `"Scène A>Scène B"` |
| Boucle | `loop` | true | false = s'arrête sur la dernière scène |

- **Tempo** : multiplie la durée de scène et la durée de transition, et ajoute de l'aléatoire :

| Tempo | Durée de scène | Transition | Aléatoire ajouté |
|---|---|---|---|
| Stable | ×1,6 | ×1,4 | +0 |
| Équilibré | ×1,0 | ×1,0 | +0 |
| Dynamique | ×0,6 | ×0,8 | +0,10 |
| Expérimental | ×0,4 | ×0,6 | +0,30 |

- **Types filtrés** : toute couche dont le type est dans `forbiddenTypes` ou hors `allowedTypes` est retirée des scènes compilées.

## 2. Machine à états

États : `ARRÊT`, `SÉJOUR` (dans une scène), `TRANSITION` (crossfade), `PAUSE` (temps gelé), `VERROUILLÉ` (aucune nouvelle transition).

```
start(now, scène 0) ──► SÉJOUR
SÉJOUR : elapsed = t − sceneStart
   ├─ elapsed < dwell : intensité « respire » de min à max (0,5 − 0,5·cos(π·progression))
   └─ elapsed ≥ dwell et non verrouillé :
         choisir la scène suivante ;
         si trouvée → TRANSITION (from, to, début = t, durée = transitionMs × tempo)
         sinon → reste (sceneStart repoussé)
TRANSITION : p = (t − début) / durée
   ├─ p < 1 : mélange(from, to, p) ; intensité de max vers min
   └─ p ≥ 1 : scène = to ; scène précédente = from ; SÉJOUR (sceneStart = fin de transition)
```

### Fondu entre scènes (`blendLayers`)

- `LINEAR` : fondu sortant `1 − p`, entrant `p`.
- `EQUAL_POWER` (défaut) : sortant `cos(p·π/2)`, entrant `sin(p·π/2)`.
- `S_CURVE` : `s = p²(3 − 2p)`, sortant `1 − s`, entrant `s`.
- Un type présent dans les deux scènes : `mix = mixA·intensitéA·fonduSortant + mixB·intensitéB·fonduEntrant`, `gainDb` interpolé, paramètres interpolés linéairement (union des clés, valeurs par défaut de `EffectSpecs` pour les clés manquantes).
- Un type présent dans une seule scène : son mix est simplement multiplié par le fondu correspondant.
- Les couches dont le mix tombe sous 0,0015 sont omises.

Chaque image (`MixFrame`) est compilée par `EngineHub` en `EngineParams` et poussée à `EngineCore` toutes les 50 ms. Le lissage interne du moteur (gain maître 30 ms, transitions au bloc) complète le fondu : aucune coupure ni clic attendu. La continuité numérique est vérifiée par les tests (variation bornée par pas de 50 ms).

## 3. Anti-oscillation et choix de la scène suivante

- **Jamais deux fois la même scène** consécutivement.
- **Jamais de scène au contenu identique** (même ensemble de types d'effets) que la scène courante, sauf s'il n'existe aucune autre possibilité.
- **Retour immédiat évité** : la scène précédente est exclue du tirage si une autre scène est disponible.
- **Séquentiel par défaut** : la scène suivante est `(courante + 1) mod n` (ou `+1` sans boucle). Avec une probabilité égale à `min(1, unpredictability + bonus tempo)`, une autre scène autorisée est tirée au sort (générateur `java.util.Random` injectable, graine fixe par défaut → comportement reproductible).
- **Transitions autorisées** : si `allowedTransitions` n'est pas vide, seules les paires `"A>B"` listées sont permises.
- Si aucune transition n'est possible (fin de liste sans boucle, ou filtres), MIX reste sur la scène courante à intensité maximale ; aucun événement de transition n'est ajouté.

## 4. Contrôles utilisateur

| Action | Méthode `EngineHub` / `MixEngine` | Effet |
|---|---|---|
| Démarrer | `startMix()` → `mix.start(now)` | active MIX, scène initiale 0 |
| Arrêter | `stopMix()` | revient au mode statique courant |
| Pause / reprise | `pauseMix(true/false)` → `mix.pause/resume` | gèle le temps ; à la reprise, tous les horodatages sont décalés de la durée de pause |
| Verrouiller | `lockMix(true/false)` → `mix.lock/unlock` | empêche toute nouvelle transition ; au déverrouillage, la durée de séjour repart |
| Retour manuel | `forceMixScene(i)` → `mix.forceScene(now, i)` | fondu rapide (≤ 700 ms) vers la scène `i` |
| Modifier les règles | `updateMixConfig(cfg)` | remplace la configuration à chaud |

`MixEngine.history` conserve les 50 derniers événements (`MixEvent` : horodatage, scène d'origine, scène cible, raison : démarrage, transition, pause, reprise, verrouillage, retour manuel). L'écran MIX affiche la scène courante, la scène suivante, l'état de transition, la barre de progression et l'historique.

## 5. Persistance

`MixConfig` peut être attaché à un `Profile` (`profile.mix`) et voyage donc dans l'export/import JSON (validation : ≤ 12 scènes, ≤ 12 couches par scène, bornes ci-dessus, types inconnus ignorés).

## 6. Limites connues

- MIX n'est pas synchronisé sur le tempo musical : sauts et fondus suivent le temps réel et les règles. La synchronisation rythmique existe seulement dans la couche 8D via SMART.
- Les scènes ne sont pas éditées dans un éditeur visuel complet à ce stade : l'écran MIX permet de modifier les réglages globaux, d'activer/désactiver des scènes et des types, de choisir tempo/courbe/durées, et d'utiliser les scènes par défaut ; l'édition fine des couches d'une scène se fait via les profils/Custom (voir `docs/ROADMAP.md`).
- Aucun test sur appareil n'a mesuré l'absence de clic à l'oreille ; seule la continuité numérique est testée.
