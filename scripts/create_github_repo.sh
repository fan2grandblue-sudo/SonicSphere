#!/usr/bin/env bash
# Crée le dépôt GitHub "SonicSphere" sous le compte de l'utilisateur s'il n'existe pas,
# puis pousse la branche main. Si le dépôt existe déjà, il est réutilisé sans écrasement
# de son historique. Aucun secret n'est écrit dans le dépôt.
#
# Prérequis (l'un des deux) :
#   - GitHub CLI authentifié : gh auth login  (scope: repo)
#   - jeton personnel dans GITHUB_TOKEN (ou GH_TOKEN) :
#       * jeton classique : scopes "repo" et "workflow" ;
#       * jeton fine-grained : droits Administration, Contents et Workflows
#         en lecture/écriture (ou équivalent) pour créer le dépôt et pousser le workflow.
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

if ! git show-ref --verify --quiet refs/heads/main; then
  echo "ERREUR : la branche locale 'main' n'existe pas." >&2
  echo "La créer depuis la branche courante : git branch -f main HEAD" >&2
  exit 1
fi

REMOTE_URL=""
TOKEN="${GITHUB_TOKEN:-${GH_TOKEN:-}}"

if command -v gh >/dev/null 2>&1 && gh auth status >/dev/null 2>&1; then
  OWNER="$(gh api user --jq .login)"
  echo "Compte GitHub (gh) : $OWNER"
  REMOTE_URL="https://github.com/$OWNER/$REPO_NAME.git"
  if gh repo view "$OWNER/$REPO_NAME" >/dev/null 2>&1; then
    echo "Le dépôt $OWNER/$REPO_NAME existe déjà : réutilisation sans écrasement de l'historique."
  else
    gh repo create "$OWNER/$REPO_NAME" $VISIBILITY --description "$DESCRIPTION"
    echo "Dépôt créé : https://github.com/$OWNER/$REPO_NAME"
  fi
elif [[ -n "$TOKEN" ]]; then
  API="https://api.github.com"

  # Le jeton est transmis à curl par l'entrée standard (--config -) : il n'apparaît pas
  # dans la liste des processus.
  header_config() {
    printf 'header = "Authorization: Bearer %s"\n' "$TOKEN"
    printf 'header = "Accept: application/vnd.github+json"\n'
    printf 'header = "X-GitHub-Api-Version: 2022-11-28"\n'
    if [[ -n "${1:-}" ]]; then printf 'header = "Content-Type: application/json"\n'; fi
  }

  RESP="$(mktemp)"
  trap 'rm -f "$RESP"' EXIT

  STATUS="$(header_config | curl -sS --config - -o "$RESP" -w '%{http_code}' "$API/user")"
  if [[ "$STATUS" != "200" ]]; then
    echo "ERREUR : jeton invalide ou API GitHub inaccessible (HTTP $STATUS)." >&2
    exit 1
  fi
  OWNER="$(sed -n 's/.*"login"[[:space:]]*:[[:space:]]*"\([^"]*\)".*/\1/p' "$RESP" | head -1)"
  if [[ -z "$OWNER" ]]; then
    echo "ERREUR : impossible de lire le compte GitHub associé au jeton." >&2
    exit 1
  fi
  echo "Compte GitHub (jeton) : $OWNER"
  REMOTE_URL="https://github.com/$OWNER/$REPO_NAME.git"

  STATUS="$(header_config | curl -sS --config - -o "$RESP" -w '%{http_code}' "$API/repos/$OWNER/$REPO_NAME")"
  if [[ "$STATUS" == "200" ]]; then
    echo "Le dépôt $OWNER/$REPO_NAME existe déjà : réutilisation sans écrasement de l'historique."
  elif [[ "$STATUS" == "404" ]]; then
    PRIVATE_FLAG="false"
    if [[ "$VISIBILITY" == "--private" ]]; then PRIVATE_FLAG="true"; fi
    PAYLOAD="$(printf '{"name":"%s","description":"%s","private":%s,"has_issues":true,"has_wiki":false}' "$REPO_NAME" "$DESCRIPTION" "$PRIVATE_FLAG")"
    STATUS="$(header_config json | curl -sS --config - -X POST -d "$PAYLOAD" -o "$RESP" -w '%{http_code}' "$API/user/repos")"
    if [[ "$STATUS" != "201" ]]; then
      echo "ERREUR : création du dépôt refusée par GitHub (HTTP $STATUS)." >&2
      sed -n 's/.*"message"[[:space:]]*:[[:space:]]*"\([^"]*\)".*/Message GitHub : \1/p' "$RESP" >&2
      echo "Vérifiez les droits du jeton (classique : repo + workflow ; fine-grained : Administration, Contents, Workflows)." >&2
      exit 1
    fi
    echo "Dépôt créé : https://github.com/$OWNER/$REPO_NAME"
  else
    echo "ERREUR : réponse inattendue de l'API GitHub ($STATUS)." >&2
    exit 1
  fi
else
  cat >&2 <<'EOF'
BLOQUÉ : aucun identifiant GitHub n'est disponible dans cet environnement.

Deux possibilités pour créer le dépôt SonicSphere sous votre compte :

  Option A — GitHub CLI
    gh auth login            # choisir GitHub.com, HTTPS, s'authentifier (scope repo)
    scripts/create_github_repo.sh

  Option B — jeton personnel dans l'environnement (jamais dans un fichier du dépôt)
    Jeton classique : scopes "repo" et "workflow" (workflow est requis pour pousser
    .github/workflows/android-ci.yml). Jeton fine-grained : droits Administration,
    Contents et Workflows en lecture/écriture.
    export GITHUB_TOKEN=...
    scripts/create_github_repo.sh

  Option C — manuel, sans script
    1. Créer un dépôt nommé SonicSphere sur https://github.com/new
       Description : Android spatial audio enhancement engine with dynamic DSP
       profiles, intelligent audio analysis, floating controls and immersive visualization.
    2. git remote add origin https://github.com/<VOTRE_COMPTE>/SonicSphere.git
    3. scripts/push_to_github.sh   (ou git push -u origin main)

Ne communiquez jamais le jeton dans un chat ni dans un fichier versionné.
Le dépôt local est prêt (branche main, commits, documentation, CI). Aucun dépôt distant
n'a été créé par ce script.
EOF
  exit 1
fi

# Remote sans jeton dans l'URL ; le push s'authentifie via gh ou GITHUB_TOKEN.
if git remote get-url origin >/dev/null 2>&1; then
  git remote set-url origin "$REMOTE_URL"
else
  git remote add origin "$REMOTE_URL"
fi
echo "Remote origin : $REMOTE_URL"
scripts/push_to_github.sh
