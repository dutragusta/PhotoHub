#!/data/data/com.termux/files/usr/bin/bash
# Importa a credencial do gotohp sem gravar o valor no histórico do shell.
# Aceita o valor do cookie oauth_token (Embedded Setup) ou a string bruta
# androidId=...&Email=...&Token=... . Nunca cole esse valor em chat, issue
# ou commit: ele dá acesso à conta Google Fotos configurada.
set -eu
cd "$(dirname "$0")"
umask 077

read -rsp 'Cole o oauth_token (não aparece na tela): ' cred
echo
cred=${cred#oauth_token=}
cred=$(printf '%s' "$cred" | tr -d ' \t\r\n')
if [[ -z $cred ]]; then
  echo 'Nada colado. Rode de novo: bash conta.sh' >&2
  exit 1
fi

printf '%s\n' "$cred" | bash cli.sh creds add -
unset cred

echo
echo 'Contas salvas no gotohp-cli (a ativa tem *):'
bash cli.sh creds list
echo
echo 'Se a conta certa não estiver ativa: bash cli.sh creds set seu-email@example.com'
echo 'Teste com uma foto descartável:'
echo '  cp ~/storage/downloads/teste.jpg ~/.photohub/teste.jpg'
echo '  bash cli.sh upload "$HOME/.photohub/teste.jpg" -t 1'
