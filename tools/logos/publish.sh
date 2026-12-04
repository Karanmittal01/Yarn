#!/usr/bin/env bash
# Publishes the brand pack (docs/brandpack) to Yarn's website without an app build or release:
# it commits only docs/brandpack on top of main (the Android workflow skips docs/**), pushes main,
# and merges main back into the current branch. Phones pick it up the next time Yarn is opened.
#
#   tools/logos/publish.sh "Logos: Blitz, Cracku"
set -euo pipefail
cd "$(git rev-parse --show-toplevel)"
msg="${1:-Update the brand pack}"
python3 tools/logos/pack.py
git add docs/brandpack
git diff --cached --quiet -- docs/brandpack || git commit -q -m "$msg" -- docs/brandpack
git fetch -q origin main
tree=$(mktemp -d "${TMPDIR:-/tmp}/brandpack.XXXXXX")
git worktree add -q --detach "$tree" origin/main
rm -rf "$tree/docs/brandpack" && mkdir -p "$tree/docs" && cp -R docs/brandpack "$tree/docs/brandpack"
(
  cd "$tree"
  git add -A docs/brandpack
  if git diff --cached --quiet; then echo "The website already has this pack."; else
    git commit -q -m "$msg" && git push -q origin HEAD:main && echo "Published to main: $(git rev-parse --short HEAD)"
  fi
)
git worktree remove --force "$tree"
git fetch -q origin main && git merge -q -m "Merge the published brand pack from main" -m "$msg" origin/main
