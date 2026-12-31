#!/usr/bin/env bash
# Testes do núcleo da API admin em JVM comum (sem Android, sem APK).
set -euo pipefail
cd "$(dirname "$0")/.."
JAVA_HOME=${JAVA_HOME:-$HOME/workspace/android-toolchain/jdk}
OUT=$(mktemp -d)
trap 'rm -rf "$OUT"' EXIT
"$JAVA_HOME/bin/javac" -encoding UTF-8 -source 17 -target 17 -proc:none \
  -d "$OUT" \
  src/com/dutragusta/photohublogin/AdminJson.java \
  src/com/dutragusta/photohublogin/AdminCore.java \
  src/com/dutragusta/photohublogin/AlbumEnsure.java \
  tests/AdminCoreTest.java
"$JAVA_HOME/bin/java" -cp "$OUT" com.dutragusta.photohublogin.AdminCoreTest
