#!/data/data/com.termux/files/usr/bin/bash
set -eu
umask 077
if [[ ${1:-} == upload && ${2:-} == "$HOME/.photohub/"* ]]; then
  src=$2
  shift 2
  exec proot-distro login debian --bind "$HOME/.photohub:/mnt" -- /usr/local/bin/gotohp-cli upload "/mnt/${src##*/}" "$@"
fi
exec proot-distro login debian -- /usr/local/bin/gotohp-cli "$@"
