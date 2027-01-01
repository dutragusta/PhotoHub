# PhotoHub Login (app Android companheiro)

Tela de login do Google no próprio celular servidor, sem PC e sem copiar cookie na mão.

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
- `allowBackup=false`. Permissões: INTERNET, serviço em primeiro plano
  (notificação fixa do servidor), notificações, WakeLock parcial e boot
  (religar o servidor se estava ligado).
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
2. Instale o `PhotoHub-Login.apk` no celular servidor e abra o app.
3. Digite a senha do painel, toque em **Entrar com Google**, entre com a conta
   dedicada e toque em **I agree**.
4. Com a conta conectada, teste uma foto descartável antes de ligar a fila:

```bash
bash cli.sh upload "$HOME/.photohub/teste.jpg" -t 1
```

## Protótipo standalone (gotohp embutido no APK)

Versão `1.1-proto` (versionCode 2): prova de conceito para rodar o PhotoHub
sem Termux. O `gotohp-cli` v0.11.1 é compilado para Android arm64
(`GOOS=android GOARCH=arm64 CGO_ENABLED=1`, com o clang do Android NDK —
ver a correção de DNS na fase 1.3 abaixo) e empacotado no APK como
`lib/arm64-v8a/libgotohp.so` — o `.so` é na verdade o executável Go, técnica
padrão para o Android extrair o binário para `nativeLibraryDir`, onde o app
pode executá-lo (`extractNativeLibs=true`, lib sem compressão no APK).

Compilar:

```bash
bash build-gotohp.sh   # baixa Go (go.dev) e Android NDK (dl.google.com) se
                       # preciso, clona o gotohp na tag fixa, compila com cgo
                       # e gera jniLibs/arm64-v8a/libgotohp.so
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

Confirmado no celular servidor: **Testar gotohp embutido** retornou exit 0 em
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

### Fase 1.3: correção do DNS (`1.3-proto`, versionCode 4)

No teste da fase 2 no celular servidor, o login standalone capturou o token,
mas o gotohp embutido falhou ao trocá-lo com o Google:

```
Error: signing in with oauth_token: contact Google authentication:
Post "https://android.clients.google.com/auth": dial tcp: lookup
android.clients.google.com on [::1]:53: read udp ...: connection refused
```

Causa: o binário era compilado com `CGO_ENABLED=0`, então o resolver DNS
puro do Go tentava ler `/etc/resolv.conf` — que não existe no Android — e
caía para o padrão `[::1]:53`, onde não há servidor DNS.

Correção: compilar com `CGO_ENABLED=1` usando o clang do Android NDK
(`aarch64-linux-android26-clang`, NDK r27d). Com cgo, o pacote `net` do Go
prefere no Android o resolver do sistema (`getaddrinfo` da bionic, que fala
com o netd), então o DNS passa a ser o da rede do aparelho — sem patch no
gotohp e sem DNS público fixo no código. O `build-gotohp.sh` baixa o NDK de
dl.google.com com SHA-1 conferido e guarda cache em
`~/workspace/android-toolchain/ndk`.

Roteiro: instale o APK `1.3-proto` por cima do atual e repita o roteiro da
fase 2 (login standalone → foto de teste → conferir o álbum **PhotoHub
Standalone** no Google Fotos). O token do teste anterior já foi consumido/
expirou; é só entrar de novo.

### Servidor completo no APK (`2.0`, versionCode 5; correções na `2.0.2`, versionCode 7; melhorias na `2.1`, versionCode 8; correções na `2.2`, versionCode 9; miniaturas no portal na `2.3`, versionCode 10; pacote completo na `2.4`, versionCode 11; editar link, link automático do álbum e melhorias 1–5 na `2.5`, versionCode 12; lista de links compacta com menu ••• na `2.6`, versionCode 13; interface Dark premium, navegação inferior, ajuda "!" dentro das caixas, aviso da conta secundária e backup automático de pasta vigiada na `2.7`, versionCode 14)

Confirmado no celular servidor com o `1.3-proto`: login standalone e foto de
teste fecharam o ciclo — álbum **PhotoHub Standalone** criado, qualidade
original e "não consome espaço". A versão 2.0 porta o servidor inteiro para
dentro do app, sem Termux:

- **Serviço em primeiro plano** (`HubService`): notificação fixa "PhotoHub
  rodando", WakeLock parcial enquanto ligado, preferência salva e
  `BootReceiver` que religa o servidor após reiniciar o aparelho se ele
  estava ligado. Botões **Ligar/Desligar servidor** na tela inicial.
- **Portal de convidados** (`PortalServer`, ServerSocket puro, sem
  biblioteca): escuta em `0.0.0.0:8787` (fallback automático para
  8788–8797 se a porta estiver ocupada, ex.: servidor do Termux rodando no
  mesmo aparelho — a UI avisa e os links/túnel usam a porta real; se
  nenhuma abrir, o erro de bind aparece na tela, nunca um "ligado" falso)
  e replica a API do `server.mjs` —
  `GET /`, `/app.js`, `/style.css` (assets copiados da raiz do repo no
  build, `MODE_HERE=portal`) e `POST /info`, `/start`, `/part` (partes de
  2 MiB com retomada por offset), `/status`, com os mesmos headers
  (`X-PH`/`X-Link`/`X-Id`/`X-Offset`), validações (link ativo/expirado,
  cota do convite, 3.000 arquivos, 4 GiB por arquivo, formatos e magic
  bytes, reserva de 512 MiB livres) e limites de tamanho de request.
  **Não há porta administrativa**: o painel é a UI nativa do app, com
  acesso direto ao banco.
- **Banco e fila** (`HubDb` + `HubEngine`): SQLite Android com o mesmo
  esquema `links`/`jobs` (incl. `album` e `mediakey`) e os mesmos estados
  (`recebendo`, `fila`, `enviando`, `confirmado`, `revisar`, `falha`,
  `duplicado`, `cópia`, `expirado`), na pasta privada do app
  (`files/photohub/`). Dedup por SHA-256, retry com backoff, espera de 60s
  para parear Live Photo (`--pair-live-photos`), staging com o nome
  original, upload em lote por álbum com `--threads 4 --no-tui` (ver 2.2 abaixo) e confirmação
  automática só com prova no JSON do gotohp; erro de álbum ou JSON ilegível
  vai para `revisar` mantendo a cópia local. Sem conta conectada, a fila
  espera sem queimar tentativas.
- **Painel nativo**: criar link (título, álbum — vazio = sem álbum, dias,
  GiB; token `SecureRandom` de 24 bytes em hex), listar links com **Copiar
  link**, **Compartilhar** (Intent) e **Revogar**, listar recebimentos
  recentes com estado (e Confirmar backup/Reenviar quando aplicável),
  botão **Limpar recebimentos** (com confirmação; apaga registro e arquivo
  local de `recebendo` travado, `falha`, `revisar`, `confirmado` e terminais,
  preservando `fila`/`enviando` e qualquer chunk sendo gravado) e
  mostrar a conta standalone conectada, com aviso se não houver. A
  assinatura de chunks do portal usa SHA-256 em contexto seguro e um hash
  rápido (cyrb53 duplo) no HTTP da rede local, onde `crypto.subtle` não
  existe.
- **Túnel público** (`TunnelManager`): cloudflared compilado do fonte
  oficial (tag fixa) com cgo+NDK pelo `build-cloudflared.sh` — o binário
  oficial estático/sem cgo falhava de DNS no Android, mesmo problema do
  gotohp no `1.2-proto` — embutido como `libcloudflared.so`. **Ligar túnel
  público** executa `tunnel --no-autoupdate --url
  http://127.0.0.1:<porta real do portal>`, captura a URL
  `https://*.trycloudflare.com` da saída e passa a usá-la como base dos
  links; **Desligar** mata o processo. A URL do quick tunnel muda a cada
  vez que o túnel liga. As últimas linhas de saída do cloudflared aparecem
  no status do painel e 60s sem URL vira erro visível com a saída (nada de
  "ligando…" para sempre). Nuance conhecido: a descoberta de edge começa
  com uma consulta SRV que no Go usa sempre o resolver puro; sem
  `/etc/resolv.conf` ela falha e o cloudflared cai para o fallback
  DNS-over-TLS em `1.1.1.1:853` (pode demorar alguns segundos e depende de
  a rede permitir saída TCP/853); o cgo conserta a resolução dos hosts
  seguintes via DNS do sistema.

Compilar a 2.7:

```bash
bash build-gotohp.sh       # libgotohp.so (cgo+NDK)
bash build-cloudflared.sh  # libcloudflared.so (fonte oficial, cgo+NDK)
bash build-zxing.sh        # ZXing core 3.5.3 (QR code, Apache-2.0, SHA-256 conferido; jar não versionado)
bash build-apk.sh          # assets do portal + os dois binários, sem compressão
```

O APK fica em ~48 MB (gotohp ~20 MB + cloudflared ~28 MB), só arm64. O fluxo
Termux (senha do painel + **Entrar com Google**) e os botões standalone de
teste continuam funcionando como antes.

Roteiro de teste no aparelho:

1. Instale o APK 2.7 por cima do atual (mesma assinatura) e abra o app.
   A conta standalone já conectada continua valendo.
2. Toque em **Ligar servidor** e aceite a permissão de notificações. Deve
   aparecer a notificação fixa "PhotoHub rodando".
3. Toque em **Ligar túnel público** e aguarde a URL
   `https://*.trycloudflare.com` aparecer no painel (pode levar alguns
   segundos pelo fallback de DNS). Se der erro, a saída do cloudflared
   aparece no status — anote a mensagem.
4. Crie um link (ex.: título "Teste", 1 dia, 1 GiB). O link já sai copiado,
   com a URL do túnel (ou o IP local, sem túnel).
5. Abra o link em outro aparelho (ou no iPhone, fora do Wi-Fi de casa se o
   túnel estiver ligado), envie uma foto descartável e acompanhe até o
   "✅ Salvo no álbum — pode apagar do celular".
6. Confira no Google Fotos: álbum criado, nome original, qualidade
   original e "não consome espaço". No app, o recebimento deve estar
   `confirmado`.
7. Teste também: apagar a tela durante um envio, revogar o link e tentar
   abrir de novo, e reiniciar o aparelho com o servidor ligado (ele deve
   voltar sozinho; o túnel, não — a URL muda ao religar).

Melhorias da 2.1:

- **Barra de progresso** abaixo de cada arquivo em Recebimentos recentes,
  com % e bytes (recebendo), 100% recebido na fila, indeterminada animada
  enquanto salva no Google Fotos e cheia quando confirmado.
- **Links encerrados**: revogado/expirado sai da lista principal e vai para
  a seção recolhida **Links encerrados (n)**, com **Reativar** (pelo prazo
  restante; se já expirou, +7 dias) e **Excluir** definitivo com confirmação
  (jobs já recebidos são preservados). A lista mostra arquivos recebidos e
  uso da cota (`usado de total`) por link.
- **QR code do link**: ao criar, o app abre o QR grande (URL exata com o
  fragmento `#token`, base atual túnel ou IP local) com título/álbum e
  botões Copiar/Compartilhar; cada link ativo tem botão **QR code** para
  rever. Geração com ZXing core 3.5.3 (Apache-2.0), baixado do Maven
  Central por `build-zxing.sh` com versão fixa e SHA-256 conferido; o jar
  fica em `libs/` (gitignored) e entra no dex no build.
- **Dispositivos**: o portal gera um ID persistente por navegador
  (`localStorage`) e envia no `/start` um rótulo fixo derivado do UA
  (ex.: "iPhone · Safari", "Android <modelo> · Chrome" quando o UA expõe o
  modelo). Servidor Java e Node guardam `device_id`/`device_name` no job
  (migração segura) e uma tabela `devices` com apelido. O painel agrupa os
  recebimentos por dispositivo: nome fixo (não editável) + **Apelido**
  editável ao lado, persistido. Jobs antigos sem dispositivo caem em
  "Dispositivo desconhecido". Limitação: o nome real do aparelho (ex.:
  "iPhone do Gu") não é acessível pelo navegador.
- **Portal persiste após atualizar**: os envios (id, nome, tamanho) ficam no
  `localStorage` por link (limpeza após 30 dias); ao carregar, os cards são
  recriados e o `/status` é reconsultado até o estado final, com as mesmas
  mensagens. Envio interrompido mostra "selecione o mesmo arquivo para
  retomar, ou cancele".
- **Cancelar upload**: botão **Cancelar** em cada card do portal durante
  recebimento/fila; aborta o envio local e chama `POST /cancel` (autenticado
  pelo link + id), que apaga job e arquivo parcial se ainda não foi enviado
  ao Google. Se já está enviando/confirmado, responde 409 e o card mostra
  que não dá mais. Replicado no servidor Node.
- **Galeria no Android**: dois botões no portal — **Selecionar da galeria**
  (`accept="image/*,video/*"`, abre a galeria) e **Selecionar arquivos**
  (extensões completas incl. RAW/HEIC/DNG). Validação de formato/magic
  bytes continua no cliente e no servidor.

Limitações conhecidas: só arm64; o aparelho precisa ficar ligado, na tomada
e com internet (ele é o servidor); a URL do quick tunnel é temporária e
muda a cada religamento; o banco/fila do standalone são separados dos do
Termux; integração com o Google Fotos continua não oficial.

Correções da 2.2:

- **Álbum reutilizado**: `--album <nome>` no gotohp sempre cria álbum novo;
  reutilizar exige a album key (`AF1Qip...`) do JSON. A tabela `albums`
  (nome normalizado → key) guarda a key da primeira vez e os envios
  seguintes — inclusive de outros links com o mesmo nome de álbum, e a
  foto de teste standalone — usam `--album <key>`. Se a key falhar (álbum
  apagado no Google Fotos), ela é limpa e o worker tenta uma vez pelo nome,
  criando um álbum novo e guardando a key nova. Álbuns duplicados antigos
  podem ser mesclados manualmente no Google Fotos.
- **Velocidade**: portal envia até 3 arquivos em paralelo (chunks
  sequenciais por arquivo; a confirmação não segura a vaga), worker agrupa
  os arquivos prontos do mesmo álbum numa invocação só do gotohp (janela de
  coleta de até 5s enquanto há arquivos chegando, até 20 por lote, Live
  Photo pareada dentro do lote) com `--threads 4`. O teto continua sendo a
  rede (upload da casa, Wi-Fi do aparelho servidor, túnel) e a espera de
  60s pelo par de Live Photo.
- **Nome vazio**: evento vazio vira "Envio de fotos"; álbum vazio = sem
  álbum (upload sem `--album`, portal avisa que vai para a biblioteca e a
  confirmação vira "✅ Salvo no Google Fotos — pode apagar"). O nome do
  evento só aparece no Google Fotos se for também o nome do álbum.
- **Live Photo no iPhone**: pelo seletor do navegador só a foto é enviada;
  o portal mostra a dica de exportar HEIC + MOV pelo app Arquivos e
  selecionar os dois para o pareamento funcionar.

Miniaturas no portal (2.3):

- Cada card de upload da página do link mostra uma **miniatura** quadrada à
  esquerda: imagem exibível no navegador (JPG/PNG/WebP/GIF/AVIF; HEIC é
  tentado e cai para ícone se o navegador não renderizar) via
  `URL.createObjectURL` do arquivo local — nada extra é enviado ao
  servidor. Vídeo mostra um frame (`<video muted preload="metadata">`);
  RAW/DNG e demais formatos sem suporte mostram ícone com o tipo.
- Uma miniatura pequena (canvas ~160px, JPEG com teto de ~60 mil
  caracteres) é guardada junto do registro local do upload
  (`localStorage`, por link, limpeza após 30 dias), então o card restaurado
  após atualizar a página continua com imagem. Se estourar a quota do
  `localStorage`, as miniaturas mais antigas são descartadas primeiro — o
  upload nunca quebra por causa da miniatura. Object URLs são revogadas
  quando o card sai da página. O visual do app Android não mudou nesta
  versão.

Pacote 2.4 (versionCode 11):

- **Portal**: miniaturas nos cards (2.3) + velocidade/ETA por arquivo e
  total da sessão; bloco de conclusão "Tudo salvo no Google Fotos" com
  resumo (arquivos, total, espaço liberável), botão "Apagar do aparelho"
  com guia por sistema (o navegador não apaga da galeria sozinho) e
  "Já apaguei" limpando os cards confirmados. CSP liberou `img-src data:
  blob:`/`media-src blob:` para as miniaturas.
- **Link do álbum compartilhado**: o gotohp não gera link compartilhável,
  então é campo manual opcional por link de convite (app e painel web),
  validado como URL https, coluna `share_url` com migração segura nos dois
  modos; o portal mostra "Ver suas fotos no Google Fotos" ao concluir.
- **Avisos no app**: banner quando o túnel cai/erro (com "Entendi") e
  quando o espaço livre fica <2 GiB ou <10% do total.
- **Backup próprio**: seção no app para backup das próprias fotos/vídeos na
  própria conta Google, direto do aparelho (sem servidor): login standalone
  existente, seleção múltipla (galeria e arquivos, formatos do portal),
  álbum opcional com reuso de album key, lotes de até 20 com
  `--threads 4`, Live Photo pareada, progresso por arquivo e total,
  cancelar seguro, retry sem re-selecionar, confirmação só com prova do
  JSON, cópia temporária apagada após confirmar e "Apagar do aparelho" só
  dos confirmados via `MediaStore.createDeleteRequest` (Android 11+,
  diálogo do sistema; fallback manual). Limites: só Android, manter o app
  aberto (sem serviço/WakeLock), seleção em memória da tela, rota não
  oficial. O visual do app não foi redesenhado nesta versão.

Pacote 2.5 (versionCode 12):

- **Editar link já criado** (app e painel web): título/evento, álbum,
  validade (dias a partir de hoje ou vazio = manter), cota GiB e
  `share_url`, com as mesmas validações da criação, **sem trocar o
  token** e preservando os jobs recebidos; mudança de álbum vale para
  uploads futuros. Links encerrados também têm **Editar**, mas continuam
  encerrados até **Reativar** (se só estavam expirados e ganharem dias,
  voltam a valer). No painel web é o endpoint autenticado `/edit`
  reaproveitando o formulário; no app, diálogo direto no `HubDb`
  (`updateLink`).
- **Share_url longo aponta para o álbum existente**: ao criar/editar, se
  a URL for `photos.google.com/album/AF1Qip…` ou `/share/AF1Qip…?key=…`
  (também `/u/0/album/…`), a album key é extraída e gravada no
  mapeamento nome→key da tabela `albums`; os próximos uploads usam
  `--album <key>` e caem nesse álbum, em vez de o gotohp criar outro com
  o mesmo nome (caso do álbum criado/compartilhado manualmente).
- **Link curto avisa e não mapeia**: `photos.app.goo.gl` (ou URL sem
  `AF1Qip…`/host diferente) com álbum nomeado gera aviso claro no
  app/painel explicando o fluxo certo (deixar o PhotoHub criar o álbum
  no primeiro upload, compartilhar esse álbum e colar o link editando o
  link, ou colar a URL longa). O link curto **não** é resolvido por
  rede — decisão deliberada: sem chamada externa, sem depender de
  redirect; ele continua servindo para a pessoa ver o álbum ao concluir.
- Texto de ajuda curto sob o campo do link do álbum (app e web).
- Testes Node cobrem: edição preservando token/jobs/validade, validações,
  extração de key nas variantes de URL, upload seguinte usando a key
  extraída e link curto avisando sem mapear.
- **Link automático do álbum**: com o campo álbum preenchido e a album
  key conhecida (álbum criado pelo PhotoHub no primeiro upload ou
  mapeado via URL longa colada), o portal mostra "Ver suas fotos no
  Google Fotos" (`https://photos.google.com/album/<key>`) sem precisar
  colar `share_url` — `/info` e `/status` expõem a URL efetiva, então o
  botão aparece na conclusão assim que o álbum é criado, sem recarregar.
  `share_url` manual tem prioridade; álbum vazio = nenhum link
  automático. **Compartilhamento não é automático**: o gotohp v0.11.1
  não tem função de compartilhar álbum (conferido no fonte: só cria
  álbum e adiciona itens); o link abre o álbum, mas para a pessoa ver
  sem login o dono compartilha o álbum **uma vez** no Google Fotos.
- **Botão "Abrir/compartilhar álbum"** por link com álbum (app e painel
  web): abre a URL do álbum para o dono compartilhar/copiar o link; sem
  key ainda (antes do primeiro upload), explica que fica disponível
  após o primeiro upload confirmado.
- **Aviso de álbum com nome repetido**: criar/editar com nome já usado
  por outro link ou já mapeado avisa que os envios vão para o **mesmo**
  álbum (informativo, não bloqueia).
- **Renomear álbum mantendo o destino**: na edição, trocar o nome copia
  a key para o novo nome (mapeamento antigo preservado para outros
  links); se o novo nome já tem key própria, ela vence. O título dentro
  do Google Fotos não muda sozinho (gotohp não renomeia) — o aviso diz
  isso. URL longa colada na mesma edição manda no destino e dispensa a
  cópia de renomear.
- Testes Node: 27/27 (link automático só com álbum+key, prioridade do
  manual, álbum vazio sem link, nome repetido, renomear sem quebrar
  outro link). Java conferido com `javac` (sem gerar APK).
- **Melhorias 1–5 (2.5)**: (1) **túnel religa sozinho** — queda ou falha
  ao subir com o túnel desejado ligado religa com backoff
  5s/15s/30s/60s, até 10 tentativas, mostrando contagem, tentativa e a
  URL nova (links com a URL antiga param de abrir); desligar manual
  cancela e não religa. (2) **Notificações Android**: envio começou
  (1x por link+aparelho a cada 10 min), tudo salvo e problema
  (agrupadas por link, ID estável, toque abre o app); sem permissão de
  notificação, silêncio. Modo Termux não notifica nem religa túnel.
  (3) **Duplicada sem bytes** também no portal do APK (`POST /check`,
  prova real exigida, sem consumir cota) e **Wake Lock** na página
  durante o envio (fechar/bloquear pausa; reabrir e selecionar o mesmo
  arquivo retoma). (4) **Histórico por link** no painel nativo e web.
  Testes Node 33/33; túnel/notificações/Wake Lock só validam no aparelho.

Pacote 2.6 (versionCode 13):

- **Lista de links compacta com menu •••** (app e painel web): cada
  link vira item curto — título, álbum e resumo (arquivos, confirmados,
  aparelhos, espaço usado/cota, validade, último envio) — com botão
  **•••** à direita abrindo `PopupMenu` com Copiar link, QR code,
  Compartilhar, Editar, Abrir/compartilhar álbum (quando há álbum) e
  Revogar; links encerrados: Copiar link, QR code, Compartilhar,
  Editar, Abrir/compartilhar álbum, Reativar e Excluir. Ações
  destrutivas mantêm a confirmação. Separador discreto entre itens.
- **Causa dos espaços enormes corrigida**: a fileira horizontal de
  5–6 botões estourava a largura da tela; os últimos botões recebiam
  largura mínima, o texto quebrava letra a letra (EDI/TA/R) e a altura
  da linha explodia, abrindo um vão entre um link e outro. Sem a
  fileira de botões, a lista fica contínua. O refresh de 5s não
  reconstrói a lista enquanto o menu estiver aberto.
- Resumo sem duplicar informação (antes: "N arquivo(s) · X" e
  "Histórico: N confirmado(s)…" repetiam contagens) e sem imprimir a
  URL longa do álbum compartilhado (mostra "link do álbum salvo").
- Java conferido com `javac`; painel web espelha o menu (••• com
  lista suspensa) e o resumo curto. Só valida no aparelho: abertura do
  menu, toque e rolagem da lista no celular servidor.

Pacote 2.7 (versionCode 14):

- **Interface Dark premium** (variação 2 + cards espaçados/botões grandes
  da variação 1) com **barra de navegação inferior** de 5 abas (Início,
  Links, Recebidos, Backup, Ajustes), estado preservado ao trocar de aba.
- **Ajuda "!" dentro de cada caixa de entrada**, no canto direito
  interno (campo com padding direito reservado), no app e no painel web:
  tocar abre a explicação do campo e o efeito de preencher/deixar vazio.
- **Aviso da conta secundária** na tela de login (standalone e Termux) e
  no README: rota não oficial, o Google pode limitar/deslogar/encerrar a
  conta; nunca usar conta principal, de trabalho ou de estudos; manter
  outra cópia dos originais importantes.
- **Backup automático (pasta vigiada)** na aba Backup: pasta escolhida
  via `ACTION_OPEN_DOCUMENT_TREE` com permissão persistente, varredura
  recursiva (até 6 níveis, mesmos formatos do portal, até 4 GiB/arquivo,
  arquivo com menos de 60s aguarda a próxima), lotes de até 20 com par
  Live Photo, álbum configurável com reuso de key, confirmação só com
  prova do JSON do gotohp, registro persistente
  (`backup-auto-registro.json`: documentId+tamanho+modificação e hash
  SHA-256) para não reenviar confirmado, varredura a cada 15 min com o
  serviço ligado + ao abrir o app, religa após boot junto com o serviço,
  status e desativar na aba Backup. **Nunca apaga o original** no modo
  vigiado. Sem conta conectada, a varredura espera o login sem queimar
  tentativas. Limites: depende do serviço ligado (notificação fixa) e da
  permissão da pasta continuar válida; arquivo sem confirmação segura
  continua pendente e tenta de novo na próxima varredura.

## Próxima versão (2.9, código local — não publicada)

Material 3 Expressive **real**: biblioteca oficial Material Components
for Android **1.14.0** (primeira linha com `Theme.Material3Expressive.*`;
a 1.13.0 estável não tem Expressive), tema
`Theme.Material3Expressive.Dark.NoActionBar` com o verde do PhotoHub
(`res/values/themes.xml`), `DynamicColors` em runtime quando o aparelho
suporta, e componentes reais da biblioteca: `MaterialButton` (pill),
`MaterialCardView`, `BottomNavigationView` com indicador pill e ícones
vetoriais, `Chip` de estado do servidor, `LoadingIndicator` no túnel,
`LinearProgressIndicator` ondulado (variante Wavy expressiva),
`TextInputLayout`/`TextInputEditText` mantendo a bolinha "!" dentro da
caixa e `MaterialAlertDialogBuilder` nos diálogos. Ícone novo
flor-lente (adaptive icon + monochrome + legado).

Build migrado para **Gradle** (wrapper 8.9, AGP 8.7.3, compileSdk 35,
targetSdk 34, minSdk 26): merge manual de AARs/AndroidX seria frágil e
não reprodutível. Estrutura de arquivos mantida via `sourceSets`
(`src/`, `res/`, `jniLibs/`, manifest na raiz do módulo); assets do
portal gerados de `../index.html|app.js|style.css`; native libs sem
compressão (`useLegacyPackaging`); mesma keystore via variáveis de
ambiente (`KEYSTORE`, `KEYSTORE_PASS`, `KEY_ALIAS`, `KEY_PASS`).

Compilar: `bash build-apk.sh` (JDK 17 + SDK android-35/build-tools 35).
Fallback sem worker do Gradle: `build-apk-manual.sh`.

2.9 (código local — não publicada): táticas do Material 3 Expressive
aplicadas de verdade (post oficial m3.material.io/blog/
building-with-m3-expressive): esquema claro e tonal (sai o
verde-quase-preto; primary verde vivo, secondary lavanda, tertiary
pêssego, tema `Theme.Material3Expressive.Light`), hero moment do
servidor na aba Início com saudação editorial, tipografia enfatizada
(títulos grandes por aba), variedade de formas (MaterialShapes:
flor/cookie/trevo/sunny nos selos, cantos assimétricos nos cards),
conteúdo contido com ênfase (cards tonais por seção, itens de
link/recebimento/backup contidos), movimento com física (spring na
troca de aba e no morphing de canto dos botões, LoadingIndicator,
progresso ondulado) e barra de navegação inferior FLUTUANTE em
cápsula arredondada com sombra e indicador pill. Funcionalidade
preservada (5 abas, bolinha "!" nos campos, menu •••, aviso da conta
secundária, backup automático, CrashActivity). Build da 2.9 fechado
com aapt2 direto (daemon do Gradle não sobreviveu no ambiente) +
`build-apk-manual.sh` com `RJAR`/`LINKED_AP`.

### Álbum antecipado com imagem inicial (2.10.4, versionCode 22)

A criação do álbum vazio ao criar o link (`gotohp album create`, patch
local) falhou no aparelho na 2.10.3: o link ficava "criando álbum…"
por ~1–2 min e voltava para "⚠️ álbum não criado ainda", com o erro
vazio na tela. Causas tratadas na 2.10.4:

- **Erro vazio**: a UI disparava o retry antes de ler o erro anterior,
  e o coordenador escondia o erro durante a tentativa em andamento.
  Agora o erro é lido antes do retry e `albumError` (UI e API admin)
  mostra a última falha também durante um retry.
- **Erro sem causa**: `shortError` agora classifica a saída do gotohp
  (HTTP 400/401/403/429/5xx, autenticação, rede, resposta sem key,
  timeout com a duração) sem despejar corpo de resposta nem
  credencial na UI/API/log.
- **Álbum vazio recusado ou pendurado**: o endpoint CreateAlbum pode
  recusar `mediaKeys` vazio e o gotohp não põe timeout no HTTP. A
  criação vazia agora tem timeout de 45s e, se falhar, o app sobe uma
  **imagem inicial** mínima e determinística por álbum
  (`photohub-album-inicial.png`, texto "Álbum criado pelo PhotoHub —
  as fotos enviadas aparecem aqui") pelo caminho de upload normal com
  `--album <nome>`, capturando a album key do summary. Assim o álbum
  existe e o botão aparece na página do convite sem nenhum envio. A
  imagem inicial pode ser apagada manualmente no Google Fotos depois
  (apagar a imagem não apaga o álbum); retry reaproveita a mesma mídia
  pelo hash, sem duplicar a imagem. Sem conta conectada, não há
  fallback: o erro pede reconectar a conta.
- Compartilhamento continua manual: o dono compartilha o álbum uma
  vez no Google Fotos para o convidado ver sem login.
