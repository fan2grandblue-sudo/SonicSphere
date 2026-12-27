# Validation spatiale (v0.7.3.1-alpha01)

## 360°

- Correctif V0.7.3 confirmé par lecture : `ImmersiveUnit` compense les composantes latérales/air/réflexions (`comp = 1/(1+0,22·w)`) sans toucher au centre ; largeurs ×1,24 (médiums) et ×1,47 (aigus), lift +2,4 dB ; mode : Immersive 1,0, crossfeed 0,08, réverb 0,06.
- Tests JVM ajoutés (`V0731StabilizationTest.mode360StaysSafeOnMonoStereoVoiceBassDenseAndDynamic`) : mono, stéréo, voix (900 Hz), basses (80 Hz), signal dense à intensité 1,5 → crête ≤ 0,9701 ; dual-mono conserve le centre (écart L/R < 35 % du RMS) ; niveau audible. `RealMusicDspTest` conserve l'élargissement stéréo sur 7 morceaux.
- Plafond : 0,97 = crête échantillon du limiteur (et safety clamp) ; 0,975 = borne de test du **true peak estimé** (oversampling 4×, surestimation possible d'environ 0,005). Un true peak estimé à 0,975 ne signifie pas que le limiteur laisse passer une crête échantillon > 0,97. Le limiteur reste le dernier étage avant la sortie ; le bypass reste bit-exact.
- Statut : crête/centre/élargissement **JVM ONLY** ; true peak réel, saturation perçue et niveau perçu comparé à OFF **NOT VERIFIED** (pas d'audio).

## HORIZON

- `BINAURAL` 55 % avec `distance 0,55` (absorption dans l'air, assombrissement), `HAAS_SPACE` 10 %, `REVERB` 16 % très amortie (`damping 0,72`), `CROSSFEED` 20 %, aucun LFO.
- Test JVM : basses 120 Hz audibles, 8 kHz atténué (RMS < 0,22 pour une entrée 0,35), crête ≤ 0,9701. Test `ModeDistinctnessTest` : diffère des autres modes.
- Non vérifié : effet « plage/forêt » subjectif, intelligibilité de la voix, caractère étouffé ou non → Pixel 6a.

## AMBIENT

- Aucune orbite ; Immersive 60 % + 3D statique 35 % + réverb 16 %. Test JVM : centre préservé, crête ≤ 0,9701, distinct des autres modes.
- Non vérifié : enveloppement perçu, fatigue, niveau de réverbération réel.

## FOCUS

- Approche mid/side (Immersive 35 %, largeur 0,32 ; 3D `stereoKeep 0,82`), clarté vocale 40 %, compression 25 %, crossfeed 30 %. Aucune séparation de sources revendiquée.
- Test JVM : voix centrale dual-mono préservée (écart L/R < 25 % du RMS), crête ≤ 0,9701.
- Non vérifié : voix centrale accompagnée d'instruments largement répartis en stéréo (protocole Pixel 6a ; le test JVM ne simule pas un vrai mix).

## 3D / 4D / 8D / 16D

Non modifiés. Couverts par `ModeDistinctnessTest`, `SpatialValidationTest`, `RealMusicDspTest` (mouvement, crêtes, distinctness). Statut JVM ONLY.

## Comparaison à volume perçu équivalent

Aucune écoute n'étant possible, aucune comparaison subjective n'a été faite. La checklist Pixel 6a impose une comparaison OFF/mode à volume perçu équivalent et à volume modéré, avec relevé du niveau, de la crête et de la largeur.
