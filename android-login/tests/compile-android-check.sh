#!/usr/bin/env bash
set -euo pipefail
cd ~/workspace/photohub-work/PhotoHub/android-login
JH=$HOME/workspace/android-toolchain/jdk
AJAR=$HOME/workspace/android-toolchain/sdk/platforms/android-35/android.jar
RJAR=build/intermediates/compile_and_runtime_not_namespaced_r_class_jar/debug/processDebugResources/R.jar
OUT=/tmp/photohub-javac-check; rm -rf $OUT; mkdir -p $OUT/classes $OUT/jars
CP="$AJAR:$RJAR"
# classes.jar de todos os AARs do maven local (Material/AndroidX/ZXing e transitivas)
i=0
while read -r aar; do
  i=$((i+1)); d=$OUT/jars/$i; mkdir -p "$d"
  (cd "$d" && unzip -o -q "$aar" 'classes.jar' 2>/dev/null || true)
  [ -f "$d/classes.jar" ] && CP="$CP:$d/classes.jar"
done < <(find ~/workspace/android-toolchain/local-maven -name '*.aar' | sort)
while read -r jar; do CP="$CP:$jar"; done < <(find ~/workspace/android-toolchain/local-maven/androidx ~/workspace/android-toolchain/local-maven/com/google -name '*.jar')
echo "classpath montado"
$JH/bin/javac -encoding UTF-8 -source 17 -target 17 -proc:none -nowarn \
  -classpath "$CP" -d $OUT/classes $(find src -name '*.java')
echo "JAVAC OK: $(find $OUT/classes -name '*.class' | wc -l) classes"
