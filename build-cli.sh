set -eu
[[ $(dpkg --print-architecture) == aarch64 ]] || { echo "Termux aarch64 necessário";exit 1; }
if ! proot-distro login debian -- true; then proot-distro install debian; fi
proot-distro login debian -- bash -se <<'BUILD'
set -eu
test "$(dpkg --print-architecture)" = arm64
apt-get update
apt-get install -y git golang-go ca-certificates
umask 077
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
git clone --depth 1 --branch v0.11.1 https://github.com/xob0t/gotohp.git "$tmp/src"
cd "$tmp/src"
git rev-parse HEAD
grep -q 'go:build cli' main_cli.go
export GOTOOLCHAIN=auto GOMAXPROCS=2 CGO_ENABLED=0
go build -p 1 -tags cli -o "$tmp/gotohp-cli" .
"$tmp/gotohp-cli" upload --help 2>&1 | grep -- threads
install -m 700 "$tmp/gotohp-cli" /usr/local/bin/gotohp-cli
BUILD
