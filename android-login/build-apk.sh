#!/usr/bin/env bash
# Compila o PhotoHub Login sem Gradle: aapt2 + javac + d8 + zipalign + apksigner.
# Requer JDK 17 e Android SDK (platforms;android-34, build-tools;34.0.0).
# Uso:
#   export JAVA_HOME=/caminho/jdk ANDROID_SDK_ROOT=/caminho/sdk
#   export KEYSTORE=/caminho/photohub-login.keystore KEYSTORE_PASS=... KEY_PASS=...
#   bash build-apk.sh
# Sem KEYSTORE, gera uma chave de debug descartável (não serve para atualizar
# um app já instalado com outra assinatura).
# GOTOHHP_BIN=/caminho/gotohp-cli (opcional): copia o binário Android arm64
# para jniLibs/arm64-v8a/libgotohp.so e o empacota no APK (protótipo standalone).
# Sem ele, um libgotohp.so já presente em jniLibs/ também é empacotado.
set -euo pipefail
cd "$(dirname "$0")"

: "${JAVA_HOME:?defina JAVA_HOME (JDK 17)}"
: "${ANDROID_SDK_ROOT:?defina ANDROID_SDK_ROOT}"
BT="$ANDROID_SDK_ROOT/build-tools/34.0.0"
export PATH="$JAVA_HOME/bin:$PATH"
ANDROID_JAR="$ANDROID_SDK_ROOT/platforms/android-34/android.jar"
if [[ -n "${GOTOHHP_BIN:-}" ]]; then
  mkdir -p jniLibs/arm64-v8a
  cp "$GOTOHHP_BIN" jniLibs/arm64-v8a/libgotohp.so
  chmod +x jniLibs/arm64-v8a/libgotohp.so
fi
OUT=build
rm -rf "$OUT"
mkdir -p "$OUT/classes" "$OUT/dex"

"$BT/aapt2" compile --dir res -o "$OUT/res.zip"
"$BT/aapt2" link -o "$OUT/unsigned.apk" -I "$ANDROID_JAR" \
  --manifest AndroidManifest.xml "$OUT/res.zip" \
  --min-sdk-version 26 --target-sdk-version 34

"$JAVA_HOME/bin/javac" -encoding UTF-8 -source 8 -target 8 -classpath "$ANDROID_JAR" \
  -d "$OUT/classes" $(find src -name '*.java')
"$BT/d8" --lib "$ANDROID_JAR" --min-api 26 --output "$OUT/dex" \
  $(find "$OUT/classes" -name '*.class')
(cd "$OUT/dex" && zip -q ../unsigned.apk classes.dex)
# Biblioteca nativa (gotohp embutido) sem compressão, para o Android extrair
# para nativeLibraryDir e o app conseguir executá-la.
if [[ -f jniLibs/arm64-v8a/libgotohp.so ]]; then
  mkdir -p "$OUT/lib/arm64-v8a"
  cp jniLibs/arm64-v8a/libgotohp.so "$OUT/lib/arm64-v8a/libgotohp.so"
  (cd "$OUT" && zip -q -0 ../"$OUT/unsigned.apk" lib/arm64-v8a/libgotohp.so)
  echo "gotohp embutido: $(du -h jniLibs/arm64-v8a/libgotohp.so | cut -f1)"
fi

"$BT/zipalign" -f -p 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"

if [[ -z "${KEYSTORE:-}" ]]; then
  KEYSTORE="$OUT/debug.keystore"
  KEYSTORE_PASS=android
  KEY_PASS=android
  "$JAVA_HOME/bin/keytool" -genkeypair -keystore "$KEYSTORE" \
    -storepass "$KEYSTORE_PASS" -keypass "$KEY_PASS" -alias debug \
    -keyalg RSA -keysize 2048 -validity 3650 \
    -dname "CN=PhotoHub Login Debug" >/dev/null 2>&1
  echo "AVISO: APK assinado com chave de debug descartável."
fi

"$BT/apksigner" sign --ks "$KEYSTORE" \
  --ks-pass "pass:$KEYSTORE_PASS" --key-pass "pass:$KEY_PASS" \
  --out PhotoHub-Login.apk "$OUT/aligned.apk"
"$BT/apksigner" verify --print-certs PhotoHub-Login.apk | head -3
ls -lh PhotoHub-Login.apk
