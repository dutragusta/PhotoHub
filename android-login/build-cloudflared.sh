#!/usr/bin/env bash
# Compila o cloudflared do fonte oficial para Android arm64 e deixa o binário
# em jniLibs/arm64-v8a/libcloudflared.so, pronto para o build-apk.sh
# empacotar. O .so é na verdade o executável (mesma técnica do
# libgotohp.so: o Android extrai para nativeLibraryDir, onde o app pode
# executá-lo).
#
# Por que compilar do fonte em vez de baixar o binário oficial linux/arm64:
# o oficial é estático/sem cgo, então o resolver DNS puro do Go lê
# /etc/resolv.conf (inexistente no Android), cai para 127.0.0.1:53/[::1]:53
# e todo lookup A/AAAA falha — foi o que aconteceu com o gotohp no
# 1.2-proto, e o quick tunnel do APK 2.0 nunca subiu no aparelho (sem URL).
# Com CGO_ENABLED=1 + clang do Android NDK, o pacote net usa o resolver do
# sistema (getaddrinfo da bionic, que fala com o netd do Android), igual ao
# build-gotohp.sh. Evidência no binário gerado: dinamicamente linkado com
# libc.so/libdl.so/liblog.so e símbolo importado getaddrinfo@LIBC.
#
# Limitação conhecida (vale também para o binário oficial): a descoberta de
# edge do cloudflared começa com um LookupSRV
# (_v2-origintunneld._tcp.argotunnel.com), e LookupSRV no Go é SEMPRE pelo
# resolver puro, mesmo com cgo (getaddrinfo não retorna SRV). Sem
# resolv.conf essa consulta primária falha no Android e o cloudflared cai
# no fallback dele: DNS-over-TLS para 1.1.1.1:853 (IP literal, sem precisar
# de DNS). O que o cgo conserta é o passo seguinte — resolver os alvos do
# SRV (region*.v2.argotunnel.com) e os demais hosts (api.trycloudflare.com
# do quick tunnel) via getaddrinfo. Se a rede bloquear a porta 853/TCP, o
# túnel ainda pode não subir; nesse caso seria preciso patch no fonte
# (ex.: DefaultResolver com Dial para 1.1.1.1:53) — não aplicado aqui.
#
# Reprodutível: tag fixa do cloudflared; Go baixado de go.dev com SHA-256
# conferido e NDK baixado de dl.google.com com SHA-1 conferido, se ainda
# não houver cache em ~/workspace. O binário NÃO é versionado
# (ver .gitignore). Atenção: o go.mod do cloudflared exige a versão exata
# do Go declarada nele (2026.12.2 pede go 1.27.5); GO_VERSION mais antigo
# que isso faz a compilação falhar com GOTOOLCHAIN=local.
#
# Variáveis opcionais:
#   CLOUDFLARED_TAG=2026.12.2   tag do github.com/cloudflare/cloudflared
#   GO_VERSION=go1.27.5         versão do toolchain Go
#   GO_TOOLCHAIN_DIR=~/workspace/go-toolchain
#   ANDROID_TOOLCHAIN_DIR=~/workspace/android-toolchain
#   NDK_DIR=~/workspace/android-toolchain/ndk   (se já tiver um NDK)
set -euo pipefail
cd "$(dirname "$0")"

CLOUDFLARED_TAG="${CLOUDFLARED_TAG:-2026.12.2}"
GO_VERSION="${GO_VERSION:-go1.27.5}"
TOOLCHAIN="${GO_TOOLCHAIN_DIR:-$HOME/workspace/go-toolchain}"
ANDROID_TOOLCHAIN="${ANDROID_TOOLCHAIN_DIR:-$HOME/workspace/android-toolchain}"
NDK_VERSION="r27d"
NDK_ZIP="android-ndk-${NDK_VERSION}-linux.zip"
NDK_SHA1="22105e410cf29afcf163760cc95522b9fb981121"
NDK_DIR="${NDK_DIR:-$ANDROID_TOOLCHAIN/ndk}"
OUT="jniLibs/arm64-v8a/libcloudflared.so"

# --- toolchain Go ---
if [[ -x "$TOOLCHAIN/go/bin/go" ]]; then
  GO="$TOOLCHAIN/go/bin/go"
elif command -v go >/dev/null 2>&1; then
  GO="$(command -v go)"
else
  mkdir -p "$TOOLCHAIN"
  echo "Baixando $GO_VERSION de go.dev…"
  curl -fsSL "https://go.dev/dl/?mode=json" -o "$TOOLCHAIN/releases.json"
  read -r FILE SHA < <(python3 - "$TOOLCHAIN/releases.json" "$GO_VERSION" <<'PY'
import json, sys
data = json.load(open(sys.argv[1]))
for release in data:
    if release["version"] == sys.argv[2]:
        for f in release["files"]:
            if f["os"] == "linux" and f["arch"] == "amd64" and f["kind"] == "archive":
                print(f["filename"], f["sha256"])
                raise SystemExit
raise SystemExit("versão não encontrada no índice do go.dev")
PY
)
  curl -fsSL -o "$TOOLCHAIN/$FILE" "https://go.dev/dl/$FILE"
  echo "$SHA  $TOOLCHAIN/$FILE" | sha256sum -c -
  tar -xzf "$TOOLCHAIN/$FILE" -C "$TOOLCHAIN"
  GO="$TOOLCHAIN/go/bin/go"
fi
"$GO" version

# --- Android NDK (clang para o cgo) ---
CLANG="$NDK_DIR/toolchains/llvm/prebuilt/linux-x86_64/bin/aarch64-linux-android26-clang"
if [[ ! -x "$CLANG" ]]; then
  mkdir -p "$ANDROID_TOOLCHAIN"
  if [[ ! -f "$ANDROID_TOOLCHAIN/$NDK_ZIP" ]]; then
    echo "Baixando Android NDK $NDK_VERSION de dl.google.com (~660 MB)…"
    curl -fsSL -o "$ANDROID_TOOLCHAIN/$NDK_ZIP" \
      "https://dl.google.com/android/repository/$NDK_ZIP"
  fi
  echo "$NDK_SHA1  $ANDROID_TOOLCHAIN/$NDK_ZIP" | sha1sum -c -
  rm -rf "$ANDROID_TOOLCHAIN/android-ndk-$NDK_VERSION" "$NDK_DIR"
  unzip -q "$ANDROID_TOOLCHAIN/$NDK_ZIP" -d "$ANDROID_TOOLCHAIN"
  mv "$ANDROID_TOOLCHAIN/android-ndk-$NDK_VERSION" "$NDK_DIR"
fi
[[ -x "$CLANG" ]] || { echo "clang do NDK não encontrado em $CLANG" >&2; exit 1; }
"$CLANG" --version | head -1

# --- fonte do cloudflared na tag fixa ---
SRC="$(mktemp -d)"
trap 'rm -rf "$SRC"' EXIT
git clone --depth 1 --branch "$CLOUDFLARED_TAG" \
  https://github.com/cloudflare/cloudflared.git "$SRC/cloudflared"

# --- compilação Android arm64 com cgo (resolver DNS do sistema) ---
# main.Version/main.BuildTime são as variáveis que o Makefile oficial
# injeta via -ldflags; sem isso o binário se reporta como "DEV".
# GOFIPS140=off também espelha o build oficial não-FIPS.
mkdir -p "$(dirname "$OUT")"
BUILD_TIME="$(date -u '+%Y-%m-%d-%H:%M UTC')"
cd "$SRC/cloudflared"
GOTOOLCHAIN=local GOFIPS140=off CGO_ENABLED=1 GOOS=android GOARCH=arm64 \
  CC="$CLANG" "$GO" build -trimpath \
  -ldflags="-s -w -X \"main.Version=$CLOUDFLARED_TAG\" -X \"main.BuildTime=$BUILD_TIME\"" \
  -o "$OLDPWD/$OUT" ./cmd/cloudflared
cd "$OLDPWD"
chmod +x "$OUT"
ls -lh "$OUT"
file "$OUT" || true
echo "Pronto: rode bash build-apk.sh para empacotar o cloudflared no APK."
