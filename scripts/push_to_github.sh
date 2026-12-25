#!/usr/bin/env bash
# Pousse la branche main vers le dépôt distant SonicSphere.
# Le remote "origin" doit exister (ou OWNER=compte à définir pour l'ajouter).
# Authentification : gh authentifié, ou GITHUB_TOKEN/GH_TOKEN (jamais stocké ni affiché).
set -euo pipefail

cd "$(dirname "$0")/.."

if ! command -v git >/dev/null 2>&1; then
  echo "ERREUR : git est introuvable." >&2
  exit 1
fi

if ! git remote get-url origin >/dev/null 2>&1; then
  if [[ -n "${OWNER:-}" ]]; then
    git remote add origin "https://github.com/$OWNER/SonicSphere.git"
    echo "Remote origin ajouté : https://github.com/$OWNER/SonicSphere.git"
  else
    cat >&2 <<'EOF'
BLOQUÉ : aucun remote "origin" n'est configuré et la variable OWNER n'est pas définie.

Créez d'abord le dépôt distant (voir scripts/create_github_repo.sh), puis :
  OWNER=<votre_compte> scripts/push_to_github.sh
ou :
  git remote add origin https://github.com/<votre_compte>/SonicSphere.git
  scripts/push_to_github.sh
EOF
    exit 1
  fi
fi

if ! git show-ref --verify --quiet refs/heads/main; then
  echo "ERREUR : la branche locale 'main' n'existe pas." >&2
  echo "Créez-la depuis la branche courante : git branch main && git checkout main" >&2
  exit 1
fi

TOKEN="${GITHUB_TOKEN:-${GH_TOKEN:-}}"
echo "Remote : $(git remote get-url origin | sed -E 's#(https://)[^@/]*@#\1***@#')"

# Pas de --force : un historique distant divergent fait échouer le push sans être écrasé.
if [[ -n "$TOKEN" ]]; then
  # Helper de credentials éphémère : le jeton reste en variable d'environnement,
  # il n'est écrit ni dans un fichier ni dans l'URL du remote ni dans les arguments de git.
  GIT_PUSH_TOKEN="$TOKEN" git \
    -c credential.helper= \
    -c 'credential.helper=!f() { test "$1" = get || exit 0; printf "username=x-access-token\npassword=%s\n" "$GIT_PUSH_TOKEN"; }; f' \
    push -u origin main
elif command -v gh >/dev/null 2>&1 && gh auth status >/dev/null 2>&1; then
  gh auth setup-git
  git push -u origin main
else
  git push -u origin main
fi
echo "Poussé sur main. Vérifiez l'exécution du workflow CI dans l'onglet Actions."
