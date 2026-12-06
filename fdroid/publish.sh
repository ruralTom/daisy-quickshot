#!/usr/bin/env bash
# Rebuild the signed F-Droid repo index from whatever is in ../dist.
#
#   ./fdroid/publish.sh
#
# Then commit the result. GitHub Pages serves this directory as-is, so the repo URL is
# https://ruraltom.github.io/daisy-quickshot/fdroid/repo
#
# The signing key lives OUTSIDE this repository (see config.yml -> keystore). Do not
# commit it and do not lose it: the repo fingerprint users typed in comes from that key,
# and a new key means everybody has to remove and re-add the repo.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")" && pwd)"
cd "$ROOT"

VENV=${FDROID_VENV:-/home/tom/.local/opt/fdroid-venv}
export PATH="$VENV/bin:/home/tom/.local/opt/jdk-17.0.21.1+2/bin:$PATH"
export ANDROID_HOME=${ANDROID_HOME:-/home/tom/.local/opt}

cp -v ../dist/*.apk repo/

fdroid update -c
fdroid update

echo
echo "fingerprint: $(keytool -list -v -keystore "$(sed -n 's/^keystore: //p' config.yml)" \
      -storepass "$(sed -n 's/^keystorepass: //p' config.yml)" 2>/dev/null \
      | sed -n 's/.*SHA256: //p' | head -1 | tr -d ' ')"
