# PhotoHub Login (app Android companheiro)

Tela de login do Google no próprio Moto G9, sem PC e sem copiar cookie na mão.

## Como funciona

1. O app confere o PhotoHub local (`http://127.0.0.1:8788`) com a senha do painel.
   Isso acontece **antes** do login no Google, porque o `oauth_token` é de uso
   único e vida curta.
2. Abre o EmbeddedSetup oficial do Google numa WebView própria, com o sufixo
   `MinuteMaid` no User-Agent e a ponte `window.mm` que a página espera
   (mesmo mecanismo do microG).
3. Ao tocar em **I agree**, o Google grava o cookie `oauth_token` (HttpOnly).
   O app lê esse cookie nativamente via `CookieManager`, apaga cookies/cache
   da WebView e envia o valor só para o PhotoHub local, na rota autenticada
   `POST /google-login`.
4. O servidor repassa o valor por stdin para `cli.sh creds add -`. O token não
   é gravado em disco, banco ou log pelo app nem pelo servidor.

Se o envio local falhar, o app oferece tentar de novo ou copiar o token para
colar no Termux com `bash conta.sh` (limpe a área de transferência depois).

## Segurança

- Senha do painel e token nunca são salvos pelo app.
- HTTP sem TLS só é permitido para `127.0.0.1`/`localhost`
  (`res/xml/network_security_config.xml`); o login do Google é HTTPS.
- `allowBackup=false`, sem permissões além de INTERNET.
- O APK é instalado por fora da Play Store: só instale builds cuja origem e
  assinatura você conhece, e confira o código-fonte neste repositório.

## Compilar

Requer JDK 17 e Android SDK com `platforms;android-34` e `build-tools;34.0.0`:

```bash
export JAVA_HOME=/caminho/jdk
export ANDROID_SDK_ROOT=/caminho/sdk
export KEYSTORE=/caminho/photohub-login.keystore
export KEYSTORE_PASS=... KEY_PASS=...
bash build-apk.sh
```

Sem `KEYSTORE`, o script assina com uma chave de debug descartável — esse APK
não atualiza uma instalação feita com outra assinatura.

## Baixar

APK pronto em [Releases](https://github.com/dutragusta/PhotoHub/releases) (`PhotoHub-Login.apk`). SHA-256 da v1.0: `d826516c951a7ac2302a0d94d580fde1bbf16d2d15bf03beb3fd663e2c1c67ae`; certificado de assinatura SHA-256: `c37a0ce656bea19f19e74ddc4108e4111af8de9448402d2e40f379e3d0b63487`.

## Usar

1. No Termux: `cd ~/PhotoHub && bash start.sh` (deixe rodando).
2. Instale o `PhotoHub-Login.apk` no Moto G9 e abra o app.
3. Digite a senha do painel, toque em **Entrar com Google**, entre com a conta
   dedicada e toque em **I agree**.
4. Com a conta conectada, teste uma foto descartável antes de ligar a fila:

```bash
bash cli.sh upload "$HOME/.photohub/teste.jpg" -t 1
```

## Protótipo standalone (gotohp embutido no APK)

Versão `1.1-proto` (versionCode 2): prova de conceito para rodar o PhotoHub
sem Termux. O `gotohp-cli` v0.11.1 é compilado para Android arm64
(`GOOS=android GOARCH=arm64 CGO_ENABLED=0`) e empacotado no APK como
`lib/arm64-v8a/libgotohp.so` — o `.so` é na verdade o executável Go, técnica
padrão para o Android extrair o binário para `nativeLibraryDir`, onde o app
pode executá-lo (`extractNativeLibs=true`, lib sem compressão no APK).

Compilar:

```bash
bash build-gotohp.sh   # baixa o Go de go.dev se preciso, clona o gotohp
                       # na tag fixa e gera jniLibs/arm64-v8a/libgotohp.so
bash build-apk.sh      # empacota o libgotohp.so se ele existir
# ou: GOTOHHP_BIN=/caminho/gotohp-cli bash build-apk.sh
```

O binário (~20 MB) não é versionado (`jniLibs/` está no `.gitignore`); o APK
com ele fica em ~20 MB, contra 21 KB do app só de login. Só arm64.

Testar no aparelho: instale o APK por cima do atual (mesma assinatura), abra
e toque em **Testar gotohp embutido**. O app executa `creds list` e
`upload --help` do binário embutido, com `HOME`/`TMPDIR` na pasta privada do
app, e mostra saída e exit code na tela.

O que isso prova, se a saída aparecer: o gotohp roda nativamente no Android,
sem Termux, sem proot e sem Debian — o caminho para o modo standalone
(servidor + fila dentro do próprio app) está aberto. O que **não** prova
ainda: login real (`creds add`), upload de foto, comportamento em segundo
plano/bateria e o túnel para acesso externo. O fluxo de login existente não
mudou nesta versão.

### Fase 2: login e upload reais só pelo app (`1.2-proto`, versionCode 3)

Confirmado no Moto G9 Play: **Testar gotohp embutido** retornou exit 0 em
`creds list` e `upload --help` — o binário Android nativo executa no aparelho.

A tela inicial ganhou a seção **Modo standalone (sem Termux)**:

- **Entrar com Google (standalone)** — mesma WebView do EmbeddedSetup e mesma
  captura do `oauth_token`, mas o token vai por stdin direto para o binário
  embutido (`libgotohp.so creds add -`, `HOME`/`TMPDIR` na pasta privada do
  app, timeout de 120s). Depois o app roda `creds list` e mostra a conta
  conectada. O token nunca é exibido nem salvo pelo app; quem guarda a
  credencial é o gotohp, na pasta privada do app — separada da conta
  conectada no Termux. Em falha, valem os mesmos fallbacks: tentar de novo
  ou copiar o token para colar no Termux com `bash conta.sh`.
- **Enviar foto de teste (standalone)** — confere `creds list` antes (sem
  conta, pede o login standalone), abre o seletor de arquivos do Android
  (`image/*`/`video/*`), copia o escolhido para `files/teste/` com o nome
  original sanitizado e roda
  `upload <arquivo> --threads 1 --no-tui --album "PhotoHub Standalone"`
  (timeout de 10 min). O JSON final é resumido na tela (success/mediaKey/
  álbum ou erro) e a cópia local é apagada se o upload der certo.

Roteiro de teste no aparelho:

1. Instale o APK `1.2-proto` por cima do atual (mesma assinatura).
2. Toque em **Entrar com Google (standalone)**, entre com a conta dedicada
   e toque em **I agree**. A tela deve mostrar "Conta conectada no modo
   standalone: <conta>".
3. Toque em **Enviar foto de teste (standalone)** e escolha uma foto
   descartável. Aguarde o resumo com ✅, mediaKey e álbum.
4. Confira no Google Fotos: a foto no álbum **PhotoHub Standalone**, em
   qualidade original e com "não consome espaço".

O que a fase 2 prova, se o roteiro fechar: login (`creds add`) e upload
reais funcionam só com o APK, sem Termux/proot/Debian — incluindo rede/DNS
do binário Go no Android. O que ainda **não** prova: servidor/portal de
convidados dentro do app, fila em segundo plano, boot automático e túnel
para acesso externo. O fluxo Termux existente continua intacto.
