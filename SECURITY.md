# Politique de sécurité

## Surface d'attaque du projet

Sonic Sphere est conçu pour être **local par défaut** :

- Le manifeste ne déclare **aucune permission réseau** (`INTERNET` absente) ni aucun composant réseau dans le code.
- Aucun envoi d'audio, aucun compte, aucun serveur, aucune télémétrie.
- Les profils importés sont traités comme des **données uniquement** : `org.json` est utilisé sans réflexion, sans chargement de classe, sans script ni expression. Les types inconnus sont rejetés, les paramètres inconnus ignorés, les valeurs bornées, la taille maximale limitée (200 000 caractères par profil).
- L'écran de profil et l'écran MIX n'exécutent jamais de code arbitraire depuis un preset.
- Aucune clé ni secret n'est stocké dans le dépôt ; la signature de release doit rester locale (`keystore.properties` et `*.jks` sont ignorés par Git).

## Points d'attention

- `SYSTEM_ALERT_WINDOW` (overlay) et `RECORD_AUDIO` + `MediaProjection` (capture externe bêta) sont des permissions sensibles, demandées uniquement à la demande de l'utilisateur et expliquées dans l'interface.
- La capture externe ne contourne ni les politiques de capture des applications sources, ni les protections DRM, ni les règles de permissions Android.
- Les journaux (`adb logcat -s SonicHub SonicService`) peuvent contenir des noms de fichiers WAV importés ; ils ne sont jamais transmis.

## Signaler une vulnérabilité

Merci de **ne pas ouvrir d'issue publique** pour une vulnérabilité. Contactez les mainteneurs en privé (via la fonction de signalement privé du dépôt GitHub, ou l'adresse indiquée par le mainteneur du dépôt) avec :

- la version concernée (`0.1.0-alpha01` ou commit) ;
- les étapes de reproduction ;
- l'impact estimé.

Vous pouvez aussi ouvrir une GitHub Security Advisory sur le dépôt une fois celui-ci publié.

## Versions prises en charge

Seule la dernière version alpha du dépôt est prise en charge. Le projet n'est pas encore recommandé pour un usage de production.
