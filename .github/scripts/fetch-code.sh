#!/usr/bin/env bash
# fetch-code.sh <ref>: checks the app's private code out into ./code with a read-only key, which is
# gone again before anything of the code runs. Needs CODE_KEY and CODE_REPO; GH_TOKEN spares the
# anonymous limit of GitHub's API. FULL=1 fetches the history too.
set -euo pipefail
ref="$1"; keys="$(mktemp -d)"
trap 'rm -rf "${keys:?}"' EXIT
( umask 077; printf '%s\n' "$CODE_KEY" > "$keys/code" )
curl -fsS -H "Authorization: Bearer $GH_TOKEN" https://api.github.com/meta | jq -r '.ssh_keys[] | "github.com " + .' > "$keys/hosts"
export GIT_SSH_COMMAND="ssh -i $keys/code -o IdentitiesOnly=yes -o UserKnownHostsFile=$keys/hosts"
git init -q code
cd code
git remote add origin "git@github.com:$CODE_REPO.git"
if [ -n "${FULL:-}" ]; then git fetch -q --no-tags origin "$ref"; else git fetch -q --no-tags --depth=1 origin "$ref"; fi
git checkout -q --detach FETCH_HEAD
