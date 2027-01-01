# PhotoHub iOS — Fase 0 (toolchain)

Estado em 30/12/2026: **Fase 0 compilada**. SDK instalado a partir do
`Xcode_27.1.xip` oficial e IPA sem assinatura gerado:
`PhotoHubiOS/xtool/PhotoHub.ipa` (493.545 bytes, SHA-256
`fa17b9ffdb9b2dc5fe9ca48be67b7c92087ec74639ae0beb665a39a980a363e5`,
bundle `com.dutragusta.photohub`, MinimumOSVersion 26.0). Falta o gate no
aparelho: Gustavo assinar/instalar via KSign e conferir o Liquid Glass.

Quirk da VM: o xtool ignora o proxy do ambiente e a VM só sai via proxy —
sem isso, `xtool sdk install` falha com
`handshakeFailed(NIOSSL.BoringSSLError.sslError([Error: EOF during handshake]))`.
Solução: `XTL_HTTP_PROXY="hatch-egress-proxy:3128"` (host:porta, sem scheme
nem credenciais) antes do comando. Builds seguintes não precisaram de rede.

## Layout

- `bin/xtool` — wrapper do xtool 1.24.0 extraído (a VM não tem FUSE)
- `toolchain/xtool-1.24.0/` — AppImage extraída
- `toolchain/swift-6.4.4/` — Swift 6.4.4 oficial (Ubuntu 24.04)
- `downloads/` — tarball/AppImage originais
- `PhotoHubiOS/` — projeto SwiftPM do app (formato xtool)
- `scratch/ProbeApp/` — projeto descartável gerado por `xtool new` para inspeção
- `env.sh` — coloca `swift` e `xtool` no PATH: `. ~/workspace/photohub-ios/env.sh`

## Depois que o Xcode_27.1.xip chegar

```sh
. ~/workspace/photohub-ios/env.sh

# 1. Instala o SDK do iOS a partir do .xip (NÃO pede login Apple ID;
#    quem pede login é `xtool setup`/`xtool auth`, que não usamos)
xtool sdk install ~/workspace/photohub-ios/downloads/Xcode_27.1.xip
xtool sdk status
swift sdk list        # deve listar: darwin

# 2. Compila o IPA SEM assinatura (assinatura é no KSign)
cd ~/workspace/photohub-ios/PhotoHubiOS
xtool dev build --ipa            # debug; ou --configuration release
ls -lh xtool/                    # .app/.ipa gerado aqui dentro

# 3. Enviar o .ipa ao Gustavo -> instalar pelo KSign -> abrir e conferir
#    o Liquid Glass (tab bar, botão glass, morphing dos cards)
```

Se `xtool sdk install` pedir login ou o build falhar por macro do SwiftUI,
parar e reavaliar (rota reserva: GitHub Actions com runner macOS).

Atalho: `~/workspace/photohub-ios/build-ipa.sh [debug|release]` faz o passo 2
checando o SDK antes. Sem SDK instalado, `xtool dev build` em shell sem
terminal crasha com `epoll_ctl ... Operation not permitted` — é só o prompt
pedindo o caminho do `.xip`, não bloqueio da VM (confirmado em 30/12/2026).

## Fase 2 (30/12/2026)

Abas Moto e Enviar funcionais; IPA 0.2.0 (2) sem assinatura gerado
(3.203.177 bytes, SHA-256
`1eebed9dabe61d6c68fe036a908d05973425b56e1717b0a369d17f6090a6805f`),
cópia em `~/workspace/your_files/PhotoHub-0.2.0.ipa`. Gate pendente no
iPhone do Gustavo (parear por QR, status/links/túnel, enviar foto real).

- Moto: pareamento por QR (AVFoundation), token no Keychain, polling 5 s
  só com aba visível/app ativo, status/links/recebidos/dispositivos,
  servidor/túnel com confirmações e religamento agendado.
- Enviar: PhotosPicker + PhotoKit (original, Live Photo foto+MOV),
  destino = link próprio "Meu iPhone" (365 dias/100 GiB/biblioteca) criado
  via admin, bytes pelo portal na rede local (`/check` SHA-256, `/start`,
  `/part` 2 MiB com retomada por job salvo, `/status` até confirmar),
  apagar do iPhone só após confirmação. Sem pareamento, explica e manda
  para a aba Moto.
- ATS: só `NSAllowsLocalNetworking` (HTTP na rede local; internet segue HTTPS).
- Testes de modelos em Linux: `cd ~/workspace/photohub-ios/Tests && swift test`
  (6/6 em 30/12/2026; Models.swift via symlink para o arquivo do app).
- Atenção: o SDK instalado pelo xtool fica em `/root/.swiftpm/` e NÃO
  persistiu entre sessões — se `xtool sdk status` disser "Not installed",
  reinstalar do `.xip` em `downloads/` com `XTL_HTTP_PROXY` (comando acima).

## Correção 0.2.1 (30/12/2026, teste real)

Gate da Fase 2 revelou: pareamento/status OK, mas banner "Sem contato"
e Enviar falhando. Causa: Android emite `"lastUploadAt": null` (link
sem envio) e `"deviceId": null` (job antigo); Swift esperava
Double/String não-opcionais e o decode de links/jobs quebrava,
contaminando a tela. Correção só no iOS (decodificação tolerante,
falhas isoladas por seção, erro com etapa/campo) + `tunnelReady`
opcional. IPA 0.2.1 (3) em `~/workspace/your_files/PhotoHub-0.2.1.ipa`
(3.265.145 bytes, SHA-256
`1f478e07a936a6879c5b07c66a561f55559487d05b0703a1acef0b684910fb23`).
Testes de modelos 10/10.

## Correção 0.2.2 (30/12/2026, crash ao apagar do iPhone)

Envio pelo iPhone funcionou (confirmação real, botão de apagar correto),
mas tocar em "Apagar do iPhone" crashava e a foto ficava na galeria.
O `deleteFromPhone` chamava `performChanges`/`deleteAssets` sem checar
permissão readWrite, existência do asset nem `canPerform(.delete)` —
asset não apagável (ex.: álbum compartilhado) ou sem permissão pode
derrubar o app com exceção do PhotoKit em vez de devolver erro.
Correção: `DeleteGate` puro/testável em Models.swift, checagem de
autorização + rebusca + `canPerform(.delete)`, `performChangesAndWait`
fora da main com erro tratado (cancelamento do diálogo = mensagem),
sem reentrância (botão trava em "Apagando…"), só marca apagado o que
sumiu da biblioteca, erro visível na aba Enviar. Bônus: guard contra
resume duplo na miniatura (requestImage pode chamar 2x) e
`NSPhotoLibraryAddUsageDescription` no Info.plist (a
`NSPhotoLibraryUsageDescription` já existia e o xtool preserva — conferido
dentro do .ipa). IPA 0.2.2 (4) em `~/workspace/your_files/PhotoHub-0.2.2.ipa`
(3.326.263 bytes, SHA-256
`8f07304600c88324c6400f80047fc8f28915e3760ca8809eac51d1471d50826b`).
Testes de modelos 11/11. Causa exata sem crash log do aparelho é a
classe acima; se crashar de novo, a mensagem na tela + log em
Ajustes → Privacidade → Análise fecham o diagnóstico.

## Álbum na criação do link — 0.2.4 (30/12/2026)

Pedido do Gustavo: criar link com nome de álbum já cria o álbum no
Google Fotos pelo Moto (lado Android em paralelo); no iPhone, a aba
Moto mostra/copia/abre o link do álbum. Contrato novo do admin por
link: `albumShareUrl`, `albumState` (`none|pending|ready|error`),
`albumError`. iOS: decode tolerante (campo ausente/null/tipo errado
não quebra; APK antigo = estado `none`, tela como era — derivar
`pending` mostraria "criando…" eterno), decisão de UI pura em
`AdminLink.albumPresentation` (Models.swift), menu do link com
"Abrir álbum no Google Fotos"/"Copiar link do álbum" quando ready,
linha discreta pending/ready/error sob o detalhe, folha do QR lendo
o link ao vivo da lista (polling 5 s atualiza pending → ready sem
reiniciar) e `createLink` refletindo a resposta na lista antes do
refresh. Convite (`InviteURL.compose`) intocado. Testes de modelos
17/17 (5 novos: ready/pending/error/none, criação já ready, APK
antigo sem campos, null/desconhecido/tipo errado, erro longo
cortado). IPA 0.2.4 (6) sem assinatura em
`~/workspace/your_files/PhotoHub-0.2.4.ipa` (3.544.943 bytes,
SHA-256
`5a02a6e8dc50f340aafaec3a8793f09f204188875850f99bc1e36e23771cebee`;
bundle/versão/MinimumOSVersion 26.0 conferidos no Info.plist dentro
do pacote, sem `_CodeSignature`). Gate pendente no iPhone com o APK
novo no Moto: criar link com álbum e ver pending → ready, abrir e
copiar o link do álbum, conferir que convite segue igual.
