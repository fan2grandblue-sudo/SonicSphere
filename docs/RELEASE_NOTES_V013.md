# NOTES DE VERSION — V0.13.0-alpha01

## Résumé

Version d'étude : IA musicale (YAMNet conservé comme couche acoustique, aucune nouvelle IA embarquée) et capture audio externe (recherche et documentation, aucune modification AppOps livrée). Aucune release publiée. Dernière release vérifiée reste v0.10.0-alpha01.

## Nouveautés

- Agrégation YAMNet élargie (plus de tags AudioSet comme priors faibles), toujours bornée et jamais présentée comme compréhension émotionnelle.
- Documents de livraison v0.13 : audit, architecture IA, comparatif modèles, rapport d'entraînement, licences, performances, capture externe, rapport de test capture, protocole d'écoute, rapport de test, notes de release.
- Script reproductible de distillation dans `training/distill_music2emo.py` (non exécuté).

## Ce qui n'est PAS dans cette version

- Aucun modèle d'émotion musicale compact embarqué.
- Aucune distillation exécutée.
- Aucune mise en sourdine autorisée de la source externe.
- Aucun test physique ni écoute comparative réalisés.

## Compatibilité

- Android 10 à 15 (API 29–35), cible Pixel 6a Android 16 (non testé).
- Aucune nouvelle permission, aucune permission INTERNET.

## Limites honnêtes

- L'IA musicale réelle se limite à YAMNet (acoustique). La compréhension complémentaire est déterministe.
- La capture externe reste une copie additive (bêta).
- Aucune amélioration sonore n'est revendiquée sans écoute réelle.
