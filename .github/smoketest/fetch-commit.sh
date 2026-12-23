#!/usr/bin/env bash
# Fetch one commit or ref from origin: fetch-commit.sh <repo> <ref>
#
# One commit deep only in a repository that is already shallow, as a CI checkout is. In a full
# clone --depth=1 would write .git/shallow, which every worktree shares, and cut its history (#3163).
set -u
depth=()
[ "$(git -C "$1" rev-parse --is-shallow-repository)" = true ] && depth=(--depth=1)
git -C "$1" fetch --quiet --no-tags "${depth[@]}" origin "$2"
