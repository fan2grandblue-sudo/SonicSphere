# Prélecture et préanalyse V0.36

## Acquis V0.35 conservés

- Préanalyse WAV / MP3 / M4A AAC-LC par chaîne commune (`WavPcmSourceV035`, `AndroidMediaPcmSourceV035`
  MediaExtractor+MediaCodec, JLayer/JAAD côté JVM test), cache disque 32 entrées LRU, empreinte SHA-256,
  invalidate, Spatial Score SSSCORE2, timeline.
- Prélecture avec tampon configurable (S0..S2), repli temps réel, réarmement.
- Carte UI « Prélecture & préanalyse » existante, complétée.

## Limites V0.35 auditées et corrections V0.36

| Limite V0.35 | Correction V0.36 |
|---|---|
| Détection de défaillance = underruns uniquement | `LookaheadAutoFallbackV036` : underruns (>2), overflows (>2), **stall de capture 1,5 s** (pushedSamples gelé), **épuisement du tampon futur 0,6 s** (<25 % du retard effectif), **rafale de flushs 3/5 s** ; baselines réinitialisées sur reset de compteurs (jamais de faux déclenchement) |
| Seek < 2,5 s non détecté | `EngineHub` compare le delta de position au temps écoulé (`lastLookaheadPosAtMs`, >450 ms) et force la resynchronisation/seek court |
| Changements de route audio | dépend des callbacks Android ; la politique V036 réagit au stall/épuisement/flush ; le fallback est sans clic (fondu) |
| Pause / reprise | `anyPlaying` requis pour déclencher et pour réarmer ; pas de fallback pendant pause |
| Réinitialisation du tampon | compteurs en baisse → référence recalée, pas de déclenchement ; `reset()` testé |
| Synchronisation temporelle | stats `pulled/pushed/futureBufferedSamples` ; suivi de progression de capture |
| Passage automatique temps réel | fallback sous `underrunDelta/overflowDelta/stall/depletion/flush storm`, réarmement après cooldown 12 s + lecture active + progrès récent + pas de rafale |

## UI — états explicites

`LookaheadUiStateV035` étendu avec `captureUnavailable` et `rearming` ; `lookaheadUiText` affiche :
- « temps réel » (source externe en temps réel / retard 0) ;
- « Prélecture active » (retard effectif, profil, préanalyse) ;
- « Préanalyse terminée / analyse disponible » ;
- « réarmement » (rearming ou fallback avec réarmement automatique) ;
- « repli automatique » ;
- « source non capturable » (capture indisponible).

Tests : `V036PreanalysisPolicyTest` (5 tests) couvre underruns + réarmement sain, stall sans underrun,
épuisement futur avant underrun, rafale de flushs + overflow, source locale/désactivée + textes UI.
`V036CoreTest` vérifie le garde ; la suite V0.35 conserve ses tests de préanalyse.

## Non validé

- Les chemins **Android natifs MediaExtractor/MediaCodec** ne sont pas exécutés ici (pas d'émulateur/appareil) ;
  les tests JVM JLayer/JAAD ne prouvent pas le comportement des décodeurs Android.
- Aucun test réel de capture externe, changement de route, ou seek pendant lecture sur Pixel 6a.
- Le fallback et le réarmement sont testés comme politique pure (JVM) et par compilation, pas par écoute.
