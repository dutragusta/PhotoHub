set -eu
cd "$(dirname "$0")"
mkdir -p ~/.termux/boot
f=~/.termux/boot/photohub
printf '#!%s/bin/bash\ncd %q\n' "$PREFIX" "$PWD" > "$f"
cat >> "$f" <<'BOOT'
umask 077
termux-wake-lock
if test -s ~/.photohub/tunnel.token; then
 (while true;do bash tunnel.sh run;sleep 30;done) >> ~/.photohub/tunnel.log 2>&1 &
fi
while true;do bash start.sh;sleep 15;done >> ~/.photohub/server.log 2>&1
BOOT
chmod 700 "$f"
