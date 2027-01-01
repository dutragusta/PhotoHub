#!/usr/bin/env bash
# Fallback manual (sem worker do Gradle): Gradle só resolve dependências
# e recursos; javac + d8 + zipalign + apksigner fazem o resto.
# Pré-requisitos (rota Gradle):
#   ./gradlew --offline processDebugResources printRuntimeClasspath > /tmp/deps.txt
#   (remova linhas que não sejam caminhos de .aar/.jar)
#   export KEYSTORE=... KEYSTORE_PASS=...
# Gera $OUT/PhotoHub-$VERSION.apk (VERSION=2.9 bash build-apk-manual.sh).
# Se o daemon do Gradle não sobreviver no ambiente (2.9 foi assim),
# gere recursos/R.jar com aapt2 direto e aponte RJAR/LINKED_AP:
#   aapt2 compile --dir res -o app.zip (idem p/ res de cada AAR)
#   aapt2 link -o linked.ap_ -I android.jar --manifest <manifest
#     mesclado> --java gen --extra-packages <pkgs dos AARs>
#     --auto-add-overlay -R app.zip -R libN.zip ...
#   javac gen/**/R.java -> R.jar; RJAR=R.jar LINKED_AP=linked.ap_
set -euo pipefail
cd "$(dirname "$0")"
export JAVA_HOME=$HOME/workspace/android-toolchain/jdk; export PATH=$JAVA_HOME/bin:$PATH
BT=$HOME/workspace/android-toolchain/sdk/build-tools/35.0.0
AJAR=$HOME/workspace/android-toolchain/sdk/platforms/android-35/android.jar
OUT=${OUT:-/tmp/photohub-manual}; rm -rf $OUT; mkdir -p $OUT/classes $OUT/dex $OUT/jars
RJAR=${RJAR:-build/intermediates/compile_and_runtime_not_namespaced_r_class_jar/debug/processDebugResources/R.jar}
CP="$AJAR:$RJAR"
# CRÍTICO: o R.jar precisa entrar no dex, não só no classpath do javac.
# Sem ele, nenhuma classe R (app, Material, AppCompat...) existe em
# runtime e o app crasha ao abrir com NoClassDefFoundError (bug da 2.8).
DEXINPUTS="$RJAR"
mkdir -p $OUT/META-INF/services
while read -r dep; do
  case "$dep" in
    *.aar)
      d=$OUT/jars/$(basename "$dep" .aar); mkdir -p "$d"
      (cd "$d" && unzip -o -q "$dep" 'classes.jar' 'libs/*.jar' 2>/dev/null || true)
      for j in "$d/classes.jar" "$d"/libs/*.jar; do
        if [ -f "$j" ]; then
          CP="$CP:$j"; DEXINPUTS="$DEXINPUTS $j"
          (cd $OUT && unzip -o -q "$j" 'META-INF/services/*' 2>/dev/null || true)
        fi
      done;;
    *.jar) CP="$CP:$dep"; DEXINPUTS="$DEXINPUTS $dep"
      (cd $OUT && unzip -o -q "$dep" 'META-INF/services/*' 2>/dev/null || true);;
  esac
done < ${DEPS:-/tmp/deps.txt}
echo "javac..."
$JAVA_HOME/bin/javac -encoding UTF-8 -source 17 -target 17 -proc:none -nowarn \
  -classpath "$CP" -d $OUT/classes $(find src -name '*.java') 2>&1 | head -40
echo "d8..."
$BT/d8 --lib "$AJAR" --min-api 26 --output $OUT/dex \
  $(find $OUT/classes -name '*.class') $DEXINPUTS
ls -lh $OUT/dex

echo "empacotando..."
APK=$OUT/PhotoHub-${VERSION:-2.8.1}.apk
cp ${LINKED_AP:-build/intermediates/linked_resources_binary_format/debug/processDebugResources/linked-resources-binary-format-debug.ap_} $OUT/unsigned.apk
(cd $OUT/dex && zip -q ../unsigned.apk classes*.dex)
# META-INF/services das dependências (ex.: dispatcher do coroutines),
# que o Gradle mesclaria no packaging.
(cd $OUT && zip -q -r unsigned.apk META-INF/services 2>/dev/null || true)
mkdir -p $OUT/assets/portal $OUT/lib/arm64-v8a
sed 's/MODE_HERE/portal/' ../index.html > $OUT/assets/portal/index.html
cp ../app.js ../style.css $OUT/assets/portal/
cp jniLibs/arm64-v8a/libgotohp.so jniLibs/arm64-v8a/libcloudflared.so $OUT/lib/arm64-v8a/
(cd $OUT && zip -q unsigned.apk assets/portal/index.html assets/portal/app.js assets/portal/style.css)
(cd $OUT && zip -q -0 unsigned.apk lib/arm64-v8a/libgotohp.so lib/arm64-v8a/libcloudflared.so)
$BT/zipalign -f -p 4 $OUT/unsigned.apk $OUT/aligned.apk
PASS=${KEYSTORE_PASS:?defina KEYSTORE_PASS}
$BT/apksigner sign --ks "${KEYSTORE:?defina KEYSTORE}" \
  --ks-pass "pass:$PASS" --out "$APK" $OUT/aligned.apk
$BT/apksigner verify --print-certs "$APK" | head -n 3 || true
$BT/zipalign -c -p 4 "$APK" && echo "zipalign ok"
ls -lh "$APK"
sha256sum "$APK"
unzip -l "$APK" | grep -E "classes.*dex|assets/portal|lib/arm64|ic_launcher|META-INF/services" | head -n 25 || true
$BT/aapt2 dump badging "$APK" | head -n 4 || true
