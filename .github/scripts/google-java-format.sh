#!/usr/bin/env bash
# Runs google-java-format with a pinned version and a cached jar.
#
# pre-commit passes the staged Java paths and CI passes every tracked Java file, so this only has
# to resolve the jar and forward its arguments. The jar is cached under XDG_CACHE_HOME so repeated
# runs stay offline; CI caches that directory too.
set -euo pipefail

readonly VERSION="1.36.1"
readonly JAR_NAME="google-java-format-${VERSION}-all-deps.jar"
readonly CACHE_DIR="${XDG_CACHE_HOME:-$HOME/.cache}/grug-google-java-format"
readonly JAR="${CACHE_DIR}/${JAR_NAME}"
readonly JAR_PATH="com/google/googlejavaformat/google-java-format/${VERSION}/${JAR_NAME}"
# Central first, then its mirror, because a single refusal from one host must not fail a required
# check: repo1 answered 404 for the jar on #1477's run 44691370056 and 200 minutes later (#1453).
readonly URLS=(
    "https://repo1.maven.org/maven2/${JAR_PATH}"
    "https://maven-central.storage-download.googleapis.com/maven2/${JAR_PATH}"
)

if [[ ! -f "${JAR}" ]]; then
    mkdir -p "${CACHE_DIR}"
    echo "Downloading google-java-format ${VERSION} to ${JAR}" >&2
    downloaded=0
    for url in "${URLS[@]}"; do
        if curl --fail --location --silent --show-error --output "${JAR}.tmp" "${url}"; then
            downloaded=1
            break
        fi
        echo "Could not download ${JAR_NAME} from ${url}" >&2
        rm -f "${JAR}.tmp"
    done
    if [[ "${downloaded}" != "1" ]]; then
        echo "Could not download ${JAR_NAME} from any host" >&2
        exit 1
    fi
    mv "${JAR}.tmp" "${JAR}"
fi

# The formatter's Main.formatFiles starts a fixed pool of min(20, fileCount) threads, and the CLI
# has no option for either the pool or the heap, so `--all-files` formats 20 files at once in one
# JVM. Without a heap flag that JVM takes a quarter of physical RAM as its ceiling and G1 grows
# towards it, which peaked near 4 GB here and hard-locked a 15 GB laptop during `pre-commit
# run --all-files` on 2026-11-30. The whole tree formats inside 256 MB, so 512m is a wide margin:
# measured at 798 MB peak resident and 3.9 s for 753 files, against 1186 MB and 6.9 s at -Xmx1g.
# C1-only compilation is what keeps the smaller heap as fast as the larger one. Raise the ceiling
# with GRUG_JAVA_FORMAT_HEAP if a file ever needs more.
exec java "-Xmx${GRUG_JAVA_FORMAT_HEAP:-512m}" -XX:TieredStopAtLevel=1 -jar "${JAR}" "$@"
