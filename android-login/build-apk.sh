#!/usr/bin/env bash
# Compila o PhotoHub com Gradle (Material 3 Expressive real exige a
# biblioteca Material Components + AndroidX com merge de recursos).
# Requer JDK 17 e Android SDK (platforms;android-35, build-tools;35.0.0).
# Uso:
#   export JAVA_HOME=/caminho/jdk ANDROID_SDK_ROOT=/caminho/sdk
#   export KEYSTORE=/caminho/photohub-login.keystore KEYSTORE_PASS=... \
#          KEY_ALIAS=... KEY_PASS=...
#   bash build-apk.sh
# Sem KEYSTORE, assina com a chave de debug do Gradle (não atualiza
# instalação assinada com a chave real).
# Binários embutidos: jniLibs/arm64-v8a/libgotohp.so e libcloudflared.so
# (gere com build-gotohp.sh e build-cloudflared.sh).
# Ambiente sem rede direta ao Google Maven / sem worker do Gradle:
# veja build-apk-manual.sh (fallback javac+d8+aapt2).
set -euo pipefail
cd "$(dirname "$0")"
: "${JAVA_HOME:?defina JAVA_HOME (JDK 17)}"
: "${ANDROID_SDK_ROOT:?defina ANDROID_SDK_ROOT}"
export ANDROID_HOME="$ANDROID_SDK_ROOT"
./gradlew assembleRelease
ls -lh build/outputs/apk/release/*.apk
