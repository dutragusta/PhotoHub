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
