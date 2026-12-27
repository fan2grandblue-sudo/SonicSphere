# Contribuer à Sonic Sphere

Merci de votre intérêt. Ce projet est une alpha : la priorité est la **fiabilité du moteur DSP** et l'**honnêteté de la documentation**.

## Règles de base

1. Pas de fonctionnalité factice : pas de bouton inactif, pas d'animation présentée comme du traitement audio.
2. Pas de promesse de traitement audio système universel sur Android, pas de fausse certification Dolby, pas de décodage de format propriétaire sans autorisation.
3. Aucune dépendance cloud obligatoire, aucun envoi d'audio, aucune permission réseau sans discussion préalable.
4. Aucun code copié sans audit de licence (voir `docs/OPEN_SOURCE_AUDIT.md`). Toute nouvelle dépendance doit être justifiée et compatible Apache-2.0.
5. Ne supprimez jamais un test pour masquer un échec. Documentez les échecs et les tests non exécutés.
6. Toute fonctionnalité non validée sur appareil doit être marquée « IMPLÉMENTÉE MAIS NON VALIDÉE » (ou le statut exact prévu).
7. **Release et README** : à chaque version publiée (alpha, bêta, stable), le README de `main` doit pointer vers l'APK de la dernière release réellement publiée (asset vérifié), avec la date de publication, le `versionCode`, le SHA-256, les nouveautés et un lien vers les notes de version. Ne jamais annoncer une version non publiée ni remplacer le dernier lien fonctionnel par un lien cassé. Ne pas modifier les liens historiques. Règle et checklist : `docs/RELEASE_MAINTENANCE.md` ; contrôle : `scripts/check_readme_release.py` et workflow `README Release Check`.

## Environnement

- JDK 17, Android SDK 35 (`platforms;android-35`, `build-tools;35.0.0`).
- Kotlin 2.0.21, AGP 8.6.1, Gradle 8.7 (wrapper fourni), Jetpack Compose BOM 2024.10.01.
- Aucun NDK n'est utilisé.

## Vérifications avant proposition

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
```

- Les tests unitaires JVM vivent dans `app/src/test/java/com/sonicsphere/core/`.
- Les nouveaux blocs DSP vont dans `com.sonicsphere.core.dsp` ou `core.spatial` et doivent rester **sans allocation dans le rendu** (buffers préalloués, `@Volatile` pour les paramètres, aucun verrou).
- Toute nouvelle couche doit être déclarée dans `EffectType`, `EffectSpecs` (bornes + valeurs par défaut), testée, et documentée dans `docs/DSP_ENGINE.md`.

## Style

- Kotlin officiel (`kotlin.code.style=official`), code lisible, commentaires utiles en français ou en anglais.
- Interface utilisateur en français, libellés accessibles (`contentDescription`), contrastes suffisants, information jamais portée par la couleur seule.
- Les préférences utilisateur ne doivent jamais être modifiées silencieusement (conflits signalés + correction proposée).

## Commits et branches

- Messages courts et explicites (`feat:`, `fix:`, `docs:`, `test:`, `ci:`).
- Branches `feature/*`, `fix/*`, `release/*` quand cela aide réellement.
- Aucun secret, jeton, clé de signature ou donnée privée dans Git.

## Signaler un problème

Utilisez les modèles d'issue (`.github/ISSUE_TEMPLATE/`) : appareil, version Android, étapes, résultat attendu, résultat observé, journaux (`adb logcat -s SonicHub SonicService`). Pour les problèmes de sécurité, suivez `SECURITY.md`.
