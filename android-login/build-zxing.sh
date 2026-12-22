#!/usr/bin/env bash
# Baixa o ZXing core (gerador de QR code, licença Apache-2.0) do Maven
# Central, com versão fixa e SHA-256 conferido, para libs/core.jar.
# O jar NÃO é versionado (libs/ está no .gitignore): rode este script antes
# do build-apk.sh. O build-apk.sh também chama este script se o jar faltar.
set -euo pipefail
cd "$(dirname "$0")"

VERSION=3.5.3
SHA256=8d8064c1636fdaef7189dd9055c7d59950a8940a12f2293956446ec3c109fd82
URL="https://repo1.maven.org/maven2/com/google/zxing/core/$VERSION/core-$VERSION.jar"

mkdir -p libs
if [[ -f libs/core.jar ]] && echo "$SHA256  libs/core.jar" | sha256sum -c - >/dev/null 2>&1; then
  echo "ZXing core $VERSION já presente e conferido."
  exit 0
fi
curl -fsSL -o libs/core.jar.tmp "$URL"
echo "$SHA256  libs/core.jar.tmp" | sha256sum -c -
mv libs/core.jar.tmp libs/core.jar
echo "ZXing core $VERSION baixado e conferido (SHA-256 ok)."
