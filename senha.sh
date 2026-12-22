set -eu
cd "$(dirname "$0")"
read -rsp "Senha do painel (12 caracteres ou mais): " p; echo
read -rsp "Confirme: " q; echo
[[ "$p" == "$q" ]] || exit 1
printf '%s\n' "$p" | node server.mjs password
