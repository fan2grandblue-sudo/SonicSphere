#!/usr/bin/env bash
# Crée le dépôt GitHub "SonicSphere" sous le compte de l'utilisateur, s'il n'existe pas,
# puis pousse la branche main. Aucun secret n'est écrit dans le dépôt.
#
# Prérequis (l'un des deux) :
#   - GitHub CLI authentifié : gh auth login  (scope: repo)
#   - ou un jeton personnel dans la variable d'environnement GITHUB_TOKEN (ou GH_TOKEN)
#     avec le scope "repo" / la permission "Administration: write".
#
# Usage : scripts/create_github_repo.sh [--private]
set -euo pipefail

REPO_NAME="SonicSphere"
DESCRIPTION="Android spatial audio enhancement engine with dynamic DSP profiles, intelligent audio analysis, floating controls and immersive visualization."
VISIBILITY="--public"
if [[ "${1:-}" == "--private" ]]; then VISIBILITY="--private"; fi

cd "$(dirname "$0")/.."

if ! command -v git >/dev/null 2>&1; then
  echo "ERREUR : git est introuvable." >&2
  exit 1
fi

if ! git rev-parse --is-inside-work-tree >/dev/null 2>&1; then
  echo "ERREUR : ce dossier n'est pas un dépôt git." >&2
  exit 1
fi

# La branche à publier est main (créée depuis la branche courante si besoin).
CURRENT_BRANCH="$(git rev-parse --abbrev-ref HEAD)"

TOKEN="${GITHUB_TOKEN:-${GH_TOKEN:-}}"

if command -v gh >/dev/null 2>&1 && gh auth status >/dev/null 2>&1; then
  OWNER="$(gh api user --jq .login)"
  echo "Compte GitHub (gh) : $OWNER"
  if gh repo view "$OWNER/$REPO_NAME" >/dev/null 2>&1; then
    echo "Le dépôt $OWNER/$REPO_NAME existe déjà : il ne sera pas écrasé." >&2
    echo "Pour publier dedans : git remote add origin https://github.com/$OWNER/$REPO_NAME.git && scripts/push_to_github.sh" >&2
    exit 1
  fi
  if [[ "$CURRENT_BRANCH" != "main" ]] && ! git show-ref --verify --quiet refs/heads/main; then
    git branch main
  fi
  gh repo create "$OWNER/$REPO_NAME" $VISIBILITY --description "$DESCRIPTION" --source . --remote origin --push
  echo "Dépôt créé : https://github.com/$OWNER/$REPO_NAME"
  exit 0
fi

if [[ -n "$TOKEN" ]]; then
  API="https://api.github.com"
  AUTH_HEADER="Authorization: Bearer $TOKEN"
  OWNER="$(curl -fsSL -H "$AUTH_HEADER" -H "Accept: application/vnd.github+json" "$API/user" | sed -n 's/.*"login"[[:space:]]*:[[:space:]]*"\([^"]*\)".*/\1/p' | head -1)"
  if [[ -z "$OWNER" ]]; then
    echo "ERREUR : jeton invalide ou API GitHub inaccessible." >&2
    exit 1
  fi
  echo "Compte GitHub (jeton) : $OWNER"
  STATUS="$(curl -s -o /dev/null -w '%{http_code}' -H "$AUTH_HEADER" -H "Accept: application/vnd.github+json" "$API/repos/$OWNER/$REPO_NAME")"
  if [[ "$STATUS" == "200" ]]; then
    echo "Le dépôt $OWNER/$REPO_NAME existe déjà : il ne sera pas écrasé." >&2
    exit 1
  fi
  if [[ "$STATUS" != "404" ]]; then
    echo "ERREUR : réponse inattendue de l'API GitHub ($STATUS)." >&2
    exit 1
  fi
  PRIVATE_FLAG="false"
  if [[ "$VISIBILITY" == "--private" ]]; then PRIVATE_FLAG="true"; fi
  PAYLOAD="$(printf '{"name":"%s","description":"%s","private":%s,"has_issues":true,"has_wiki":false}' "$REPO_NAME" "$DESCRIPTION" "$PRIVATE_FLAG")"
  RESP="$(curl -fsSL -X POST -H "$AUTH_HEADER" -H "Accept: application/vnd.github+json" -H "Content-Type: application/json" -d "$PAYLOAD" "$API/user/repos")"
  CLONE_URL="$(printf '%s' "$RESP" | sed -n 's/.*"clone_url"[[:space:]]*:[[:space:]]*"\([^"]*\)".*/\1/p' | head -1)"
  if [[ -z "$CLONE_URL" ]]; then
    echo "ERREUR : création du dépôt refusée par GitHub (vérifiez les droits du jeton)." >&2
    exit 1
  fi
  echo "Dépôt créé : https://github.com/$OWNER/$REPO_NAME"
  if git remote get-url origin >/dev/null 2>&1; then
    git remote set-url origin "$CLONE_URL"
  else
    git remote add origin "$CLONE_URL"
  fi
  if [[ "$CURRENT_BRANCH" != "main" ]] && ! git show-ref --verify --quiet refs/heads/main; then
    git branch main
  fi
  scripts/push_to_github.sh
  exit 0
fi

cat >&2 <<'EOF'
BLOQUÉ : aucun identifiant GitHub n'est disponible dans cet environnement.

Deux possibilités pour créer le dépôt SonicSphere sous votre compte :

  Option A — GitHub CLI
    gh auth login            # choisir GitHub.com, HTTPS, s'authentifier (scope repo)
    scripts/create_github_repo.sh

  Option B — jeton personnel (fine-grained ou classic avec le scope "repo" /
             la permission "Administration: write" sur les dépôts)
    export GITHUB_TOKEN=...  # ne jamais écrire le jeton dans un fichier du dépôt
    scripts/create_github_repo.sh

  Option C — manuel, sans script
    1. Créer un dépôt vide nommé SonicSphere sur https://github.com/new
       Description : Android spatial audio enhancement engine with dynamic DSP
       profiles, intelligent audio analysis, floating controls and immersive visualization.
    2. git remote add origin https://github.com/<VOTRE_COMPTE>/SonicSphere.git
    3. scripts/push_to_github.sh

Le dépôt local est prêt (branche main, commits, documentation, CI). Aucun dépôt distant
n'a été créé par ce script.
EOF
exit 1
