#!/usr/bin/env bash
# Compila o gotohp-cli para Android arm64 e deixa o binário em
# jniLibs/arm64-v8a/libgotohp.so, pronto para o build-apk.sh empacotar.
# O .so é na verdade o executável Go (técnica padrão para rodar binário
# dentro do APK: o Android extrai para nativeLibraryDir, onde pode executar).
#
# CGO_ENABLED=1 com o clang do Android NDK é obrigatório: sem cgo, o resolver
# DNS puro do Go lê /etc/resolv.conf (inexistente no Android) e cai para
# [::1]:53, então qualquer lookup falha com "connection refused" — foi o que
# aconteceu no teste do 1.2-proto. Com cgo, o pacote net prefere o resolver
# do sistema (getaddrinfo da bionic, que fala com o netd do Android).
#
# Patch local versionado (gotohp-album-share.patch, aplicado após o clone
# da tag fixa): adiciona `album create <nome>` (cria álbum VAZIO e imprime
# {"albumKey":"AF1Qip..."}) e `album share <albumKey>` (ShareAlbum da API
# mobile, imprime {"shareUrl":"https://..."}), o que permite criar o álbum
# ao criar o link de convite e gerar o link público automaticamente, sem
# esperar o primeiro upload nem passo manual de compartilhar.
#
# Reprodutível: tag fixa do gotohp; Go baixado de go.dev com SHA-256 conferido
# e NDK baixado de dl.google.com com SHA-1 conferido, se ainda não houver
# cache em ~/workspace/android-toolchain. O binário NÃO é versionado
# (ver .gitignore).
#
# Variáveis opcionais:
#   GO_VERSION=go1.27.5        versão do toolchain Go
#   GOTOHHP_TAG=v0.11.1        tag do gotohp
#   GO_TOOLCHAIN_DIR=~/workspace/go-toolchain
#   ANDROID_TOOLCHAIN_DIR=~/workspace/android-toolchain
#   NDK_DIR=~/workspace/android-toolchain/ndk   (se já tiver um NDK)
set -euo pipefail
cd "$(dirname "$0")"

GO_VERSION="${GO_VERSION:-go1.27.5}"
GOTOHHP_TAG="${GOTOHHP_TAG:-v0.11.1}"
TOOLCHAIN="${GO_TOOLCHAIN_DIR:-$HOME/workspace/go-toolchain}"
ANDROID_TOOLCHAIN="${ANDROID_TOOLCHAIN_DIR:-$HOME/workspace/android-toolchain}"
NDK_VERSION="r27d"
NDK_ZIP="android-ndk-${NDK_VERSION}-linux.zip"
NDK_SHA1="22105e410cf29afcf163760cc95522b9fb981121"
NDK_DIR="${NDK_DIR:-$ANDROID_TOOLCHAIN/ndk}"
OUT="jniLibs/arm64-v8a/libgotohp.so"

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

# --- fonte do gotohp na tag fixa ---
SRC="$(mktemp -d)"
trap 'rm -rf "$SRC"' EXIT
git clone --depth 1 --branch "$GOTOHHP_TAG" https://github.com/xob0t/gotohp.git "$SRC/gotohp"
grep -q 'go:build cli' "$SRC/gotohp/main_cli.go"
# Patch local: comandos `album create` e `album share`.
git -C "$SRC/gotohp" apply "$(pwd)/gotohp-album-share.patch"
grep -q 'newAlbumCommand' "$SRC/gotohp/internal/cli/cli.go"

# --- compilação Android arm64 com cgo (resolver DNS do sistema) ---
mkdir -p "$(dirname "$OUT")"
cd "$SRC/gotohp"
GOTOOLCHAIN=local CGO_ENABLED=1 GOOS=android GOARCH=arm64 CC="$CLANG" \
  "$GO" build -tags cli -trimpath -ldflags='-s -w' -o "$OLDPWD/$OUT" .
cd "$OLDPWD"
chmod +x "$OUT"
ls -lh "$OUT"
file "$OUT" || true
echo "Pronto: rode bash build-apk.sh para empacotar o gotohp no APK."
