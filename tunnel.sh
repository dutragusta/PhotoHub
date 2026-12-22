set -eu
umask 077
p="$HOME/.photohub/tunnel.token"
case ${1:-quick} in
 quick) exec cloudflared tunnel --url http://127.0.0.1:8787 ;;
 config) read -rsp "Token do túnel: " t;echo;test -n "$t";printf '%s' "$t" > "$p";chmod 600 "$p";;
 run) exec cloudflared tunnel run --token-file "$p" ;;
 *) exit 1;;
esac
