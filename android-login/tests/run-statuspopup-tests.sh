#!/usr/bin/env bash
# Testes das regras do pop-up de status (StatusPopup) em JVM comum, sem APK.
set -euo pipefail
cd "$(dirname "$0")/.."
JAVA_HOME=${JAVA_HOME:-$HOME/workspace/android-toolchain/jdk}
OUT=$(mktemp -d)
trap 'rm -rf "$OUT"' EXIT
"$JAVA_HOME/bin/javac" -encoding UTF-8 -source 17 -target 17 -proc:none \
  -d "$OUT" \
  src/com/dutragusta/photohublogin/StatusPopup.java \
  tests/StatusPopupTest.java
"$JAVA_HOME/bin/java" -cp "$OUT" com.dutragusta.photohublogin.StatusPopupTest
