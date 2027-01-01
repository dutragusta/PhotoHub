#!/usr/bin/env bash
# Testes da criação antecipada do álbum (AlbumEnsure) em JVM comum.
set -euo pipefail
cd "$(dirname "$0")/.."
JAVA_HOME=${JAVA_HOME:-$HOME/workspace/android-toolchain/jdk}
OUT=$(mktemp -d)
trap 'rm -rf "$OUT"' EXIT
"$JAVA_HOME/bin/javac" -encoding UTF-8 -source 17 -target 17 -proc:none \
  -d "$OUT" \
  src/com/dutragusta/photohublogin/AlbumEnsure.java \
  tests/AlbumEnsureTest.java
"$JAVA_HOME/bin/java" -cp "$OUT" com.dutragusta.photohublogin.AlbumEnsureTest
