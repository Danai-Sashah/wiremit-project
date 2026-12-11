#!/usr/bin/env bash
# Commits the project in logical steps and pushes it, using whatever git account
# is configured / logged in on this machine.
#
# Usage (macOS, Linux, or Git Bash on Windows), from the project folder:
#   ./commit-and-push.sh                         # push to the existing "origin" remote
#   ./commit-and-push.sh https://github.com/<you>/<repo>.git   # set "origin" first, then push
set -euo pipefail

cd "$(dirname "$0")"

die() { echo "ERROR: $*" >&2; exit 1; }

git rev-parse --is-inside-work-tree >/dev/null 2>&1 || die "This folder is not a git repository."

# ---- 1. Who will the commits be from? ----
name="$(git config user.name || true)"
email="$(git config user.email || true)"
if [ -z "$name" ] || [ -z "$email" ]; then
  die "No git identity set. Run:
  git config --global user.name  \"Your Full Name\"
  git config --global user.email \"you@example.com\""
fi
echo "Commits will be made as: $name <$email>"
read -r -p "Continue? [y/N] " answer
case "$answer" in [yY]*) ;; *) echo "Stopped. Nothing was changed."; exit 1 ;; esac

# ---- 2. Remote ----
if [ "${1:-}" != "" ]; then
  if git remote get-url origin >/dev/null 2>&1; then git remote set-url origin "$1"; else git remote add origin "$1"; fi
fi
git remote get-url origin >/dev/null 2>&1 || die "No 'origin' remote. Run: ./commit-and-push.sh https://github.com/<you>/<repo>.git"
echo "Pushing to: $(git remote get-url origin)"

# ---- 3. Keep local-only files out of git (written to .git/info/exclude, which is never pushed) ----
for p in "commit-and-push.sh" "commit-and-push.ps1" ".claude/"; do
  grep -qxF "$p" .git/info/exclude 2>/dev/null || echo "$p" >> .git/info/exclude
done
git rm -r -q --cached --ignore-unmatch .claude commit-and-push.sh commit-and-push.ps1 >/dev/null

# ---- 4. Commit in logical steps ----
git reset -q   # unstage everything (your files are not touched), then stage group by group

commit_group() { # message path...
  local msg="$1"; shift
  local p
  for p in "$@"; do
    if [ -n "$(git status --porcelain -- "$p")" ]; then git add -A -- "$p"; fi
  done
  if ! git diff --cached --quiet; then
    git commit -q -m "$msg"
    echo "  committed: $msg"
  fi
}

echo "Creating commits..."
commit_group "Move the API into a backend/ folder" \
  .gitignore .gitattributes .mvn mvnw mvnw.cmd pom.xml \
  backend/.gitattributes backend/.mvn backend/mvnw backend/mvnw.cmd backend/pom.xml

commit_group "Task 1: database schema, sample data and queries" \
  db docker src/main/resources

commit_group "Task 2: fix the fee calculation and add unit tests" \
  backend/src/main/java/com/wiremit/transfers/service/FeeCalculator.java \
  backend/src/test/java/com/wiremit/transfers/service \
  src/main/java/service/FeeCalculator.java src/test/java/com/wiremit/transfers/service

commit_group "Task 3: transfers API with validation, error handling, Swagger docs and tests" \
  backend/src src

commit_group "Task 4: Dockerfile, docker-compose, env config and CI pipeline" \
  backend/Dockerfile backend/.dockerignore Dockerfile docker-compose.yml .env.example .github scripts

commit_group "Web page to create, view and cancel transfers" \
  frontend

commit_group "README: how to run, test, design decisions and next steps" \
  README.md

git add -A
if ! git diff --cached --quiet; then git commit -q -m "Tidy up"; echo "  committed: Tidy up"; fi

# ---- 5. Safety check: nothing private was committed ----
if git ls-files | grep -qE '(^|/)\.env$|^docs/|^\.claude/|^commit-and-push\.(sh|ps1)$'; then
  die "A private file is tracked (.env, docs/, .claude/ or this script). Not pushing. Check: git ls-files"
fi

# ---- 6. Push ----
branch="$(git rev-parse --abbrev-ref HEAD)"
echo "Pushing branch '$branch'..."
git push -u origin "$branch"

echo
echo "Done. Recent commits:"
git log --oneline -n 10
