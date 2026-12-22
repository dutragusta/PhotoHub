#!/usr/bin/env bash
# Compila o gotohp-cli para Android arm64 e deixa o binário em
# jniLibs/arm64-v8a/libgotohp.so, pronto para o build-apk.sh empacotar.
# O .so é na verdade o executável Go (técnica padrão para rodar binário
# dentro do APK: o Android extrai para nativeLibraryDir, onde pode executar).
#
# Reprodutível: tag fixa do gotohp, Go baixado de go.dev com SHA-256 conferido
# se não houver um `go` utilizável. O binário NÃO é versionado (ver .gitignore).
#
# Variáveis opcionais:
#   GO_VERSION=go1.27.5        versão do toolchain Go
#   GOTOHHP_TAG=v0.11.1        tag do gotohp
#   GO_TOOLCHAIN_DIR=~/workspace/go-toolchain
set -euo pipefail
cd "$(dirname "$0")"

GO_VERSION="${GO_VERSION:-go1.27.5}"
GOTOHHP_TAG="${GOTOHHP_TAG:-v0.11.1}"
TOOLCHAIN="${GO_TOOLCHAIN_DIR:-$HOME/workspace/go-toolchain}"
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

# --- fonte do gotohp na tag fixa ---
SRC="$(mktemp -d)"
trap 'rm -rf "$SRC"' EXIT
git clone --depth 1 --branch "$GOTOHHP_TAG" https://github.com/xob0t/gotohp.git "$SRC/gotohp"
grep -q 'go:build cli' "$SRC/gotohp/main_cli.go"

# --- compilação Android arm64 ---
mkdir -p "$(dirname "$OUT")"
cd "$SRC/gotohp"
GOTOOLCHAIN=local CGO_ENABLED=0 GOOS=android GOARCH=arm64 \
  "$GO" build -tags cli -trimpath -ldflags='-s -w' -o "$OLDPWD/$OUT" .
cd "$OLDPWD"
chmod +x "$OUT"
ls -lh "$OUT"
file "$OUT" || true
echo "Pronto: rode bash build-apk.sh para empacotar o gotohp no APK."
