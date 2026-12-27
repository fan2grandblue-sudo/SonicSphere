# Checklist de validation Pixel 6a — v0.7.3.1-alpha01

Aucun test ci-dessous n'a été exécuté : pas de Pixel 6a, pas d'émulateur, pas de sortie audio dans l'environnement de build. Ne cocher qu'après exécution physique. Pour chaque ligne : noter **Observé** et **Statut** (OK / KO / BLOQUÉ) et joindre une anomalie si nécessaire.

## A. Installation et états de base

| # | Procédure | Résultat attendu | Observé | Statut |
|---|---|---|---|---|
| A1 | Installer l'APK Release v0.7.3.1-alpha01 (versionCode 13) | Installation OK, version affichée 0.7.3.1-alpha01 | | |
| A2 | Ouvrir l'app, puis Outils (appui long logo) → Compatibilité audio externe et Analyseur | Les deux écrans s'ouvrent, retour Android fonctionne | | |
| A3 | Paramètres → Aide → mêmes écrans | Navigation OK | | |

## B. Capture externe (bêta, API publiques uniquement)

| # | Procédure | Résultat attendu | Observé | Statut |
|---|---|---|---|---|
| B1 | Refuser la permission micro puis demander la capture | « Permission requise » / motif permission manquante ; aucun DSP actif | | |
| B2 | Accorder micro, refuser le consentement MediaProjection | Session non ouverte, aucun flux traité, message clair | | |
| B3 | Musicolet (version : ____) : lancer un morceau, démarrer la capture | État réel : d'abord « Session ouverte », puis « Flux reçu » puis « Traitement DSP actif » ; compteurs trames reçues et consommées DSP augmentent ; RMS > −75 dBFS | | |
| B4 | Application de streaming autorisant la capture (nom/version : ____) | Même comportement ; si « Session ouverte » sans trames puis « Aucun flux reçu » → noter incompatible (ne pas contourner) | | |
| B5 | Application refusant la capture (nom/version : ____) | « Session ouverte » puis « Aucun flux reçu » après ~1,5 s ; jamais « DSP actif » | | |
| B6 | Musique en pause / silence numérique | « Flux reçu — silence » ou « Traitement DSP actif » avec RMS bas ; jamais classé incompatible | | |
| B7 | Lecture réelle avec effets | Le flux capturé est traité ; noter écho/latence (le son original continue) | | |
| B8 | Arrêt manuel de la capture | Retour « Capture inactive », source interne, pas de boucle | | |
| B9 | Verrouillage écran | Capture arrêtée ou état réel affiché ; pas de son fantôme | | |
| B10 | Révocation MediaProjection (Android 15 : puce de partage / arrêt du partage) | Capture arrêtée proprement, source externe désactivée | | |
| B11 | Interruption par appel / autre app audio | Comportement AudioFocus correct, pas de boucle, reprise non automatique non demandée | | |
| B12 | Lire le diagnostic après B3 et B5 | États, compteurs, ring, underruns/overruns, permissions cohérents avec l'écran | | |
| B13 | Charge : 10 min de capture + effets | Pas de crash, underruns/overruns faibles, CPU/batterie notés | | |

## C. Audio et modes spatiaux (volume modéré, comparaison à volume perçu équivalent)

| # | Procédure | Résultat attendu | Observé | Statut |
|---|---|---|---|---|
| C1 | 360° sur mono, stéréo, voix centrale, basses, passage dense | Pas de saturation/écrasement, centre stable, basses centrées, crête ≤ plafond | | |
| C2 | HORIZON sur morceau avec voix | Doux, lointain, aigus atténués, réverbération discrète (pas cathédrale), voix intelligible | | |
| C3 | AMBIENT sur morceau simple et dense | Enveloppant, centre présent, pas de rotation, pas trop réverbéré | | |
| C4 | FOCUS sur voix centrale + instruments larges | Voix stable au centre, accompagnement légèrement élargi, pas d'artefact | | |
| C5 | 3D, 4D, 8D, 16D | Comportement V0.7.2/V0.7.3 conservé, crêtes maîtrisées | | |
| C6 | SMART sur morceau dynamique | Changements de profil espacés et expliqués, pas à chaque battement | | |
| C7 | « I Really Want to Stay at Your House — Cyberpunk 2077 OST » | Voix stable ; Voice Anchor actif par phrases, gel du mouvement, largeur réduite ; profondeur/ambiance évoluent sans à-coups | | |
| C8 | Alternance voix / instrumental | L'ancre s'active sur la voix puis se relâche sur l'instrumental | | |
| C9 | Normalisation OFF / TRACK / SMART, volume 0–150 %, limiteur, bypass | Comportement V0.7.2 intact, pas de saut/clic, bypass bit-exact | | |
| C10 | EQ 10 bandes, MIX, profils (import/export/persistance) | Non-régression | | |

## D. Visualisations

| # | Procédure | Résultat attendu | Observé | Statut |
|---|---|---|---|---|
| D1 | Sonic Core, Waveform, Spectrum, Particles, Orbital, Neural en lecture | Les 6 styles réagissent au flux réel | | |
| D2 | Attaque (kick) → particules | Réaction rapide, sans retard important ; mesurer avec `sentAtMs`/`recvAtMs` | | |
| D3 | Arrière-plan / feuille native par-dessus | Animation et envois audio s'arrêtent ; CPU au repos | | |
| D4 | 10 min lecture + visualiseur | Pas de surcharge thread principal, batterie/CPU notés | | |

## E. Stabilité

| # | Procédure | Résultat attendu | Observé | Statut |
|---|---|---|---|---|
| E1 | Rotation écran | État conservé, pas de crash | | |
| E2 | Changement d'application puis retour | Reprise cohérente, pas de reprise auto non demandée | | |
| E3 | Mise en veille / réveil | Pas de boucle audio, état cohérent | | |
| E4 | Écouteurs filaires et Bluetooth si disponibles | Route détectée, latence notée, pas de clic | | |
| E5 | Widget et overlay | Fonctionnels | | |

## F. Tests auditifs (cas de référence)

Morceau de référence : « I Really Want to Stay at Your House — Cyberpunk 2077 OST ». Ajouter : musique calme, dynamique, avec voix, instrumentale, basses importantes, mixage dense, mono, stéréo.

| Extrait | Mode | Niveau perçu | Crête | Stabilité voix | Largeur | Profondeur | Intelligibilité | Distorsion | Statut |
|---|---|---|---|---|---|---|---|---|---|
| | OFF | | | | | | | | |
| | 360° | | | | | | | | |
| | HORIZON | | | | | | | | |
| | AMBIENT | | | | | | | | |
| | FOCUS | | | | | | | | |
