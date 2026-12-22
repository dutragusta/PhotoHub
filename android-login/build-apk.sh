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
# para jniLibs/arm64-v8a/libgotohp.so e o empacota no APK (standalone).
# CLOUDFLARED_BIN idem para libcloudflared.so (túnel público).
# Sem eles, binários já presentes em jniLibs/ também são empacotados
# (gere com build-gotohp.sh e build-cloudflared.sh).
# ZXing core (QR code do link, Apache-2.0): jar baixado e conferido por
# build-zxing.sh (não versionado); entra no classpath e no dex.
# Os assets do portal (index.html/app.js/style.css da raiz do repo, com
# MODE_HERE=portal) são copiados para assets/portal/ neste build.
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
if [[ -n "${CLOUDFLARED_BIN:-}" ]]; then
  mkdir -p jniLibs/arm64-v8a
  cp "$CLOUDFLARED_BIN" jniLibs/arm64-v8a/libcloudflared.so
  chmod +x jniLibs/arm64-v8a/libcloudflared.so
fi
bash build-zxing.sh
OUT=build
rm -rf "$OUT"
mkdir -p "$OUT/classes" "$OUT/dex" "$OUT/assets/portal"

# Assets do portal de convidados, a partir da raiz do repositório.
sed 's/MODE_HERE/portal/' ../index.html > "$OUT/assets/portal/index.html"
cp ../app.js "$OUT/assets/portal/app.js"
cp ../style.css "$OUT/assets/portal/style.css"

"$BT/aapt2" compile --dir res -o "$OUT/res.zip"
"$BT/aapt2" link -o "$OUT/unsigned.apk" -I "$ANDROID_JAR" \
  --manifest AndroidManifest.xml "$OUT/res.zip" \
  -A "$OUT/assets" \
  --min-sdk-version 26 --target-sdk-version 34

"$JAVA_HOME/bin/javac" -encoding UTF-8 -source 8 -target 8 \
  -classpath "$ANDROID_JAR:libs/core.jar" \
  -d "$OUT/classes" $(find src -name '*.java')
"$BT/d8" --lib "$ANDROID_JAR" --min-api 26 --output "$OUT/dex" \
  $(find "$OUT/classes" -name '*.class') libs/core.jar
(cd "$OUT/dex" && zip -q ../unsigned.apk classes.dex)
# Bibliotecas nativas (gotohp e cloudflared embutidos) sem compressão, para
# o Android extrair para nativeLibraryDir e o app conseguir executá-las.
for lib in libgotohp.so libcloudflared.so; do
  if [[ -f "jniLibs/arm64-v8a/$lib" ]]; then
    mkdir -p "$OUT/lib/arm64-v8a"
    cp "jniLibs/arm64-v8a/$lib" "$OUT/lib/arm64-v8a/$lib"
    (cd "$OUT" && zip -q -0 ../"$OUT/unsigned.apk" "lib/arm64-v8a/$lib")
    echo "$lib embutido: $(du -h "jniLibs/arm64-v8a/$lib" | cut -f1)"
  else
    echo "AVISO: $lib ausente em jniLibs/ — recurso correspondente desligado no APK."
  fi
done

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

# KEY_PASS vazio: omite --key-pass (keystore PKCS12 usa a senha da loja;
# passar a mesma senha explicitamente faz o apksigner falhar ao abrir a chave).
KEY_PASS_ARG=()
if [[ -n "${KEY_PASS:-}" ]]; then
  KEY_PASS_ARG=(--key-pass "pass:$KEY_PASS")
fi
"$BT/apksigner" sign --ks "$KEYSTORE" \
  --ks-pass "pass:$KEYSTORE_PASS" "${KEY_PASS_ARG[@]}" \
  --out PhotoHub-Login.apk "$OUT/aligned.apk"
"$BT/apksigner" verify --print-certs PhotoHub-Login.apk | head -3
ls -lh PhotoHub-Login.apk
