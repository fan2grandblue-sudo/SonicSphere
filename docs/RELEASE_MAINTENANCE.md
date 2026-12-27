# Maintenance du README et des liens de téléchargement — règle permanente

> **Règle absolue.** Aucune release de Sonic Sphere — alpha, bêta ou stable — n'est considérée
> comme correctement documentée tant que le README de la branche par défaut (`main`) et tous les
> liens de téléchargement principaux ne correspondent pas à la **dernière version effectivement
> publiée sur GitHub**, avec un APK présent et vérifié.
>
> Cette règle s'applique à **toutes** les prochaines versions, même si la mission de
> développement ne mentionne pas le README. Elle est référencée dans `CONTRIBUTING.md` et
> `docs/BUILD_AND_INSTALL.md` §7.

## 1. Définition de « dernière version publiée »

Une version est « publiée » seulement si :

1. elle existe comme **release GitHub publiée** : `draft=false`, `published_at` renseigné
   (les **pré-releases alpha** comptent) ;
2. elle possède les assets `SonicSphere.apk` et `SonicSphere.apk.sha256` à l'état `uploaded` ;
3. le SHA-256 du fichier `SonicSphere.apk.sha256` correspond au `digest` GitHub de l'asset
   `SonicSphere.apk` et au SHA-256 du fichier réellement téléchargé ;
4. sa taille et son `versionCode`/`versionName` sont connus et vérifiés.

La « dernière version publiée » est la release publiée la plus récente par `published_at`
(pré-releases incluses). **Une branche, un tag ou un build local ne suffit jamais.**

> L'API GitHub `GET /releases/latest` ignore les pré-releases : elle pointe encore sur
> `v0.5.0-alpha01`. Elle ne sert donc pas de référence pour les alphas. Le lien de
> téléchargement du README doit pointer directement sur le tag de la dernière release publiée.

## 2. Ce que le README (`main`) doit toujours contenir

Le bloc entre `<!-- RELEASE-CURRENT-START -->` et `<!-- RELEASE-CURRENT-END -->` est la source
contrôlée par l'automatisation. Il doit contenir :

- [ ] **Version publiée** (`versionName`, ex. `0.7.4-alpha01`).
- [ ] **Date de publication** au format ISO UTC (`AAAA-MM-JJ`, date de `published_at`).
- [ ] **versionCode** (ex. `14`) et `versionName`.
- [ ] **Lien de téléchargement principal** vers l'asset `SonicSphere.apk` de cette release
      (`https://github.com/<owner>/<repo>/releases/download/<tag>/SonicSphere.apk`).
- [ ] **SHA-256** complet (64 caractères hexadécimaux) et **taille** en octets, identiques à
      l'asset `SonicSphere.apk.sha256` et à l'APK téléchargé.
- [ ] **Lien vers la release GitHub** (`https://github.com/<owner>/<repo>/releases/tag/<tag>`).
- [ ] **Lien vers les notes de version détaillées** (`docs/RELEASE_NOTES_Vxxx.md`) et vers la
      fiche de release (`docs/releases/<tag>.md`).

Le reste du README doit présenter, pour la dernière version :

- [ ] les principales nouveautés ;
- [ ] les fonctionnalités ajoutées, améliorées et corrigées ;
- [ ] les changements importants d'interface et d'expérience utilisateur ;
- [ ] les modifications du moteur audio et du DSP ;
- [ ] les limitations connues et les fonctionnalités non vérifiées ;
- [ ] les informations d'installation et de compatibilité (Android 10–15 / API 29–35,
      `com.sonicsphere`, mise à jour par-dessus la version précédente) ;
- [ ] la section « Installer sur Android » avec le **même** lien APK, le bon `versionCode`
      et le **même** SHA-256 ;
- [ ] les sections « Statut honnête par fonctionnalité » et « Limites connues » à jour
      (ne pas laisser un ancien nombre de modes, de tests ou une ancienne limite).

Ne pas se contenter de remplacer un numéro de version : le contenu doit refléter le travail
réellement livré.

## 3. Règle sur les liens de téléchargement

- Tous les liens de téléchargement **principaux** du README (haut de page et section
  « Installer sur Android ») pointent vers l'APK de la dernière release publiée.
- Le lien doit désigner exactement le fichier `SonicSphere.apk` de cette release.
- Ne pas utiliser `/releases/latest/download/SonicSphere.apk` pour une pré-release : ce lien
  résout vers la dernière release stable (`v0.5.0-alpha01`).
- Si la release n'a pas encore d'APK disponible, **ne pas remplacer le lien actuel par un lien
  cassé** : conserver le dernier lien fonctionnel et signaler clairement le problème.
- Mettre à jour les autres fichiers du dépôt qui présentent un lien de téléchargement comme
  actuel (guides d'installation, page d'accueil, documentation courante). Aujourd'hui le lien
  principal est dans `README.md` ; vérifier aussi `docs/BUILD_AND_INSTALL.md`,
  `docs/SESSION_HANDOFF.md`, `CHANGELOG.md` et les notes de version.
- **Historique protégé** : ne jamais modifier un lien vers une ancienne version lorsqu'il est
  volontairement utilisé dans un historique, un `CHANGELOG`, `docs/releases/*` ou une section
  « Nouveautés vX » / « Validation vX ». Les anciennes releases restent accessibles.

Commande utile pour retrouver les liens de téléchargement :

```bash
grep -rnE 'releases/(download|latest/download)/[^ )]+/SonicSphere\.apk' --include='*.md' .
```

## 4. Processus obligatoire à chaque publication

1. **Identifier la dernière release réellement publiée** sur GitHub (API `releases`, tri par
   `published_at`, `draft=false`, pré-release incluse) et ses assets.
2. **Récupérer ses informations exactes** : `tag_name`, `published_at`, `html_url`, et pour
   `SonicSphere.apk` : `browser_download_url`, `size`, `digest` ; lire le SHA-256 dans
   `SonicSphere.apk.sha256`.
3. **Vérifier ses assets et son APK** : présence des deux assets, `digest` GitHub cohérent avec
   le `.sha256`, téléchargement réel de l'APK et `sha256sum` identique, taille identique.
4. **Mettre à jour le README** : bloc « Dernière version publiée » (version, date UTC,
   versionCode, lien APK, SHA-256, taille, release GitHub, notes), section « Installer sur
   Android », nouveautés / ajouts / améliorations / corrections, interface, moteur audio/DSP,
   limites et fonctionnalités non vérifiées, documentation.
5. **Mettre à jour les liens et informations de téléchargement** des autres fichiers courants
   (sans toucher aux liens historiques).
6. **Vérifier les liens et les numéros de version** avec le contrôle automatique :
   `python3 scripts/check_readme_release.py --repo fan2grandblue-sudo/SonicSphere --download-apk`.
7. **Publier les modifications documentaires** sur la branche de release **et sur `main`**
   (branche par défaut visible sur GitHub), sans fusionner le code applicatif si la branche de
   release n'est pas fusionnée. Si le README de `main` pointe vers des documents v0.7.x,
   synchroniser aussi `docs/` et `CHANGELOG.md` (snapshot documentaire) pour qu'aucun lien
   relatif ne soit cassé.
8. **Vérifier sur GitHub** que le README distant contient bien les modifications : lire
   `https://raw.githubusercontent.com/fan2grandblue-sudo/SonicSphere/main/README.md`, vérifier
   le workflow `README Release Check` (succès) et la release (assets).

## 5. Automatisation et prévention des oublis

| Élément | Rôle |
|---|---|
| `scripts/check_readme_release.py` | Contrôle le README contre la dernière release publiée |
| `.github/workflows/readme-release-check.yml` | Exécute le contrôle dans GitHub Actions |
| Badge `README Release Check` dans le README | Visibilité de l'état du contrôle |

Le script et le workflow vérifient :

- la release publiée la plus récente (pré-release incluse) et la présence de
  `SonicSphere.apk` + `SonicSphere.apk.sha256` ;
- la cohérence `digest` GitHub / fichier `.sha256` / APK téléchargé (SHA-256 et taille) ;
- `versionName` et `versionCode` lus dans `app/build.gradle.kts` **au tag de la release** ;
- dans le bloc courant du README : version, date UTC, versionCode, SHA-256, taille, lien APK,
  lien release GitHub, lien vers `docs/releases/<tag>.md`, liens relatifs valides ;
- dans la section « Installer sur Android » : lien APK, `versionCode` et SHA-256 identiques ;
- hors sections historiques : aucun lien APK ou lien `releases/tag/` obsolète, badge de
  version à jour ;
- l'existence de tous les liens relatifs du README (documentation synchronisée) et de la fiche
  `docs/releases/<tag>.md`.

Les sections « Nouveautés vX », « Validation vX », « Anciennes versions » / « Historique »
(et tout bloc `<!-- HISTORICAL-START --> … <!-- HISTORICAL-END -->`) sont ignorées : les
références historiques ne sont pas signalées comme des erreurs.

Déclencheurs du workflow :

- `push` et `pull_request` sur `main` lorsque README, `CHANGELOG.md`, `docs/**`, le script ou le
  workflow changent ;
- `release` (`published`, `released`) : attente jusqu'à 10 min des assets de la nouvelle
  release, puis contrôle ;
- `schedule` quotidien (`23 4 * * *`) et `workflow_dispatch` manuel.

Exécution locale :

```bash
python3 scripts/check_readme_release.py --repo fan2grandblue-sudo/SonicSphere --download-apk
# ou vérification d'un APK local :
python3 scripts/check_readme_release.py --repo fan2grandblue-sudo/SonicSphere --apk-file SonicSphere.apk
```

Le script renvoie `0` si tout est synchronisé, `1` sinon, avec la liste des incohérences.

## 6. Gestion des échecs

- **Ne jamais prétendre avoir mis à jour le README** si la modification n'est pas publiée sur
  GitHub (vérifier le contenu distant, pas seulement le fichier local).
- Si la release n'a pas encore d'APK disponible, **ne pas remplacer le lien actuel par un lien
  cassé** : conserver le dernier lien fonctionnel et signaler le problème.
- Si la publication échoue, conserver le dernier lien fonctionnel et signaler clairement le
  problème.
- Ne jamais considérer une version comme « dernière version téléchargeable » parce qu'elle
  existe sur une branche ou un tag : elle doit être **effectivement publiée et disposer d'un
  APK vérifié**.
- Si le contrôle `README Release Check` échoue, corriger le README (ou les assets si l'APK
  manque), relancer le contrôle, puis vérifier de nouveau le README distant.

## 7. Checklist de publication (à appliquer à toutes les versions)

À intégrer à chaque checklist de release (alpha, bêta, stable) :

- [ ] Release GitHub publiée (`draft=false`) avec `SonicSphere.apk` et
      `SonicSphere.apk.sha256` ; SHA-256 de l'APK téléchargé = `.sha256` = `digest` GitHub.
- [ ] `docs/releases/<tag>.md` et les notes de version détaillées existent et mentionnent le
      tag / le SHA-256.
- [ ] `README.md` : bloc `RELEASE-CURRENT-START/END` avec version, date UTC, `versionCode`,
      lien APK de la release, SHA-256, taille, lien release GitHub, lien fiche de release.
- [ ] `README.md` : section « Installer sur Android » avec le même lien APK, le bon
      `versionCode` et le même SHA-256.
- [ ] `README.md` : nouveautés, ajouts/améliorations/corrections, interface/UX, moteur
      audio/DSP, limites et fonctionnalités non vérifiées, documentation à jour.
- [ ] `CHANGELOG.md` et documents courants à jour ; liens historiques intacts.
- [ ] `python3 scripts/check_readme_release.py --repo fan2grandblue-sudo/SonicSphere --download-apk`
      passe en local.
- [ ] Modifications publiées sur la branche de release **et** sur `main` ; README distant
      relu (`raw.githubusercontent.com/.../main/README.md`).
- [ ] Workflow `README Release Check` vert sur `main` ; liens de téléchargement testés
      (HTTP 200, `SonicSphere.apk`, SHA-256 identique).
- [ ] Aucune version non publiée n'est présentée comme actuelle ; aucun lien cassé introduit.

## 8. Audit initial du 27/12/2026

| Constat | Preuve | Correction |
|---|---|---|
| Le README de `main` (visible sur GitHub) annonçait encore **v0.6.0-alpha01** : lien APK v0.6.0, badge v0.6.0, versionCode 8, SHA-256 `f285900b…`, alors que `v0.7.4-alpha01` était publiée (27/12/2026 01:40 UTC) | `raw.githubusercontent.com/.../main/README.md` et API release `499063491` | README de `main` resynchronisé sur `v0.7.4-alpha01` (lien v0.7.4, date, versionCode 14, SHA-256 `137002df…`, taille 27 524 705 o) |
| Le README de la branche `v0.7.4-alpha01` pointait vers le bon APK mais sans date de publication, sans bloc « Dernière version publiée », sans lien vers les notes détaillées ni la release GitHub ; tableau de statut et limites partiellement obsolètes (29 modes, 245 tests, « MIX sans bouton », « SMART non conservé ») | lecture de `README.md` | Bloc courant ajouté (date UTC, versionCode, notes, release, SHA-256, taille) ; section v0.7.4 structurée ; statut, limites et documentation mis à jour |
| `main` ne contenait pas les documents v0.7.x référencés par le README (55 fichiers `docs/` + notes de release v0.7.0 à v0.7.4) | `git diff origin/main..v0.7.4-alpha01 -- '*.md'` | Snapshot documentaire copié sur `main` (documentation seulement, aucun code applicatif fusionné) |
| `docs/SESSION_HANDOFF.md` (main) annonçait v0.6.0 comme version courante | `git show origin/main:docs/SESSION_HANDOFF.md` | Note de mise à jour v0.7.4 ajoutée en tête (branche de release et `main`) |
| `CHANGELOG.md` de `main` s'arrêtait à v0.6.0 | `git show origin/main:CHANGELOG.md` | `CHANGELOG.md` synchronisé jusqu'à v0.7.4 sur `main` |
| Aucun contrôle automatique README / release | revue des workflows | Script `scripts/check_readme_release.py`, workflow `README Release Check`, badge dans le README |
| Liens historiques des anciennes releases et du CHANGELOG | vérification ciblée | Conservés tels quels (aucune modification) |

## 9. Portée

Cette règle est **permanente**. Elle s'applique à toutes les prochaines versions alpha, bêta
et stables de Sonic Sphere. Tout agent ou contributeur qui prépare ou publie une release doit
appliquer la checklist du §7 et faire passer le contrôle automatique avant de considérer la
release comme documentée.
