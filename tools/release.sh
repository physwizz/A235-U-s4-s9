#!/usr/bin/env bash
# One command before a release: bump the ?v= number, run every check, then tag the commit.
#   npm run release            bump + verify (no git changes besides the bumped files)
#   npm run release -- --tag   same, then commit the bump and create the tag vN
set -euo pipefail
cd "$(dirname "$0")/.."
python3 tools/build.py --bump
npm run verify
if [ "${1:-}" = "--tag" ]; then
  v=$(grep -o '?v=[0-9]*' index.html | head -1 | cut -c4-)
  git add -A
  git commit -m "release v${v}"
  git tag "v${v}"
  echo "tagged v${v} (push with: git push && git push --tags)"
fi
