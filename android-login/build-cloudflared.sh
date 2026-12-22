#!/usr/bin/env bash
# Baixa o cloudflared oficial (linux/arm64) e deixa o binário em
# jniLibs/arm64-v8a/libcloudflared.so, pronto para o build-apk.sh empacotar.
# O .so é na verdade o executável (mesma técnica do libgotohp.so: o Android
# extrai para nativeLibraryDir, onde o app pode executá-lo).
#
# Versão fixa e SHA-256 conferido contra o digest publicado na release do
# GitHub. O binário NÃO é versionado (ver .gitignore).
#
# Atenção: o binário oficial é estático/sem cgo. Se no aparelho o túnel
# falhar por DNS (resolver puro do Go lê /etc/resolv.conf, inexistente no
# Android — mesmo problema do gotohp no 1.2-proto), a alternativa é compilar
# o cloudflared do fonte com CGO_ENABLED=1 + clang do NDK, como o
# build-gotohp.sh faz. Isso ainda não foi adotado; o comportamento do
# binário oficial no Android precisa ser confirmado no aparelho.
#
# Variáveis opcionais:
#   CLOUDFLARED_VERSION=2026.12.2
#   CLOUDFLARED_SHA256=4dcab96c353485a9b7f3919c2762f2875560553469460c821a696b6f16e2d947
set -euo pipefail
cd "$(dirname "$0")"

VERSION="${CLOUDFLARED_VERSION:-2026.12.2}"
SHA256="${CLOUDFLARED_SHA256:-4dcab96c353485a9b7f3919c2762f2875560553469460c821a696b6f16e2d947}"
OUT="jniLibs/arm64-v8a/libcloudflared.so"
URL="https://github.com/cloudflare/cloudflared/releases/download/${VERSION}/cloudflared-linux-arm64"

mkdir -p "$(dirname "$OUT")"
TMP="$(mktemp)"
trap 'rm -f "$TMP"' EXIT
echo "Baixando cloudflared $VERSION (linux/arm64) de github.com/cloudflare/cloudflared…"
curl -fsSL -o "$TMP" "$URL"
echo "$SHA256  $TMP" | sha256sum -c -
cp "$TMP" "$OUT"
chmod +x "$OUT"
ls -lh "$OUT"
file "$OUT" || true
echo "Pronto: rode bash build-apk.sh para empacotar o cloudflared no APK."
