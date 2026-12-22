set -eu
cd "$(dirname "$0")"
umask 077
pkg install -y nodejs-lts cloudflared proot-distro
node -e "require('node:sqlite');console.log(process.arch)" || { echo 'Necessário Node 22.13+ com SQLite';exit 1; }
mkdir -p "$HOME/.photohub"
chmod 700 "$HOME/.photohub"
chmod +x ./*.sh
[[ -e ~/.photohub/password ]] || bash senha.sh
[[ -e ~/.photohub/config ]] || cp config.example ~/.photohub/config
node --test test.mjs ui.test.mjs
