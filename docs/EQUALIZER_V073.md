# Égaliseur — v0.7.3-alpha01

## État livré

- L'égaliseur graphique **10 bandes** existant (`EffectType.CUSTOM_EQ`, `EqBank` dans `core/dsp/AutoEq.kt`) est conservé : bandes d'octave 31 Hz–16 kHz, gains bornés, presets Studio (`EqPresets` : Plat, Basses, Voix, Live, Nuit, Rock, Classique), activation/désactivation, persistance via `StudioState`, Auto EQ.
- Il fonctionne avec la normalisation, le volume logiciel, la spatialisation, MIX et SMART (couche `CUSTOM_EQ` dans le graphe DSP, avant le limiteur final ; la normalisation EBU R128 reste un étage distinct).
- L'égaliseur de mode 360° et les modes ne sont pas modifiés.

## Non réalisé dans cette version

- Sélecteur 5 / 10 / 15 bandes indépendant.
- Réglage dédié de préamplification (preamp) avec compensation de gain automatique.
- Écran « Égaliseur » séparé (l'égaliseur reste dans Studio).

## Limites et sécurité

- Les gains sont bornés par `EffectSpecs` et le limiteur final (crête échantillon 0,97) protège la sortie ; aucun étage de gain n'a été ajouté sans limite.
- Validation JVM existante (presets, auto EQ, graphe) ; aucune validation auditive réelle.
