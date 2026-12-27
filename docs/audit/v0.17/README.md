# Audit v0.17.0-alpha01 — artefacts de travail

Cette branche conserve les artefacts Cloud qui n'étaient pas encore dans le dépôt Git.
Ils proviennent du travail local sur v0.17 (commit `b6ed48db8324ae887da22fae1d24afe8305dbba6`).

## Contenu

- `SonicSphere_v017_audit.zip` — archive d'audit v0.17 (diff complet, test, statut, `git show --stat`).
- `diff_b6ed48d.patch` — diff complet du commit v0.17 (8 fichiers, +350/-6).
- `capturelab_report_*.json` — rapports du labo de capture (v0.16, émulateur).
- `capturelab_run2_*.txt` — journaux logcat du labo de capture (v0.16, émulateur).
- `v015_build.log`, `v016_*.log` — journaux de build et de tests v0.15 / v0.16.
- `backup_v0.17_SHA256SUMS.txt` — sommes SHA-256 de la sauvegarde Cloud v0.17.

## Statut de validation

- Tests JVM et builds : réussis localement.
- Labo de capture : exécuté sur émulateur Android, pas sur appareil physique.
- **Aucune validation sur Pixel 6a / Android 16.**
- Ces journaux sont des preuves de travail technique, pas une validation physique.
