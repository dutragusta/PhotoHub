set -eu
cd "$(dirname "$0")"
set -a
source "$HOME/.photohub/config"
set +a
exec node server.mjs
