#!/bin/sh
# Gera o IPA sem assinatura (assinatura no KSign).
# Uso: ~/workspace/photohub-ios/build-ipa.sh [debug|release]
set -eu
. "$HOME/workspace/photohub-ios/env.sh"

if [ "$(xtool sdk status)" = "Not installed" ]; then
    echo "SDK do iOS não instalado. Falta o Xcode_27.1.xip do Gustavo:" >&2
    echo "  xtool sdk install ~/workspace/photohub-ios/downloads/Xcode_27.1.xip" >&2
    exit 1
fi

cd "$HOME/workspace/photohub-ios/PhotoHubiOS"
# stdin fechado de propósito: sem SDK o xtool tentaria perguntar o caminho
# do .xip e crasharia com epoll_ctl em shell sem terminal.
xtool dev build --configuration "${1:-debug}" --ipa </dev/null
ls -lh xtool/
