# PhotoHub · servidor num celular Android parado

Portal de recebimento privado por convite. O Node.js roda no Termux e usa SQLite integrado. O adaptador chama o gotohp-cli em Debian ARM64 via PRoot, que executa programas Linux no Android sem root. O pacote contém o código do PhotoHub. O CLI é um projeto independente baixado e compilado no aparelho.

## Capturas de tela

| Página do convidado | App Android (servidor) |
| :---: | :---: |
| <img src="docs/screenshots/01-pagina-do-convidado.jpg" alt="Página do convidado no navegador, sem app e sem login" width="260"> | <img src="docs/screenshots/02-app-android.jpg" alt="App Android na tela inicial, com o servidor ativo e a barra de navegação flutuante" width="260"> |
| Quem recebe o link envia pelo navegador, sem app e sem login | O celular parado vira o servidor, com o status na tela inicial |

| App iPhone | Ações ao deslizar um link |
| :---: | :---: |
| <img src="docs/screenshots/03-app-iphone.jpg" alt="App iPhone controlando o servidor e listando os links de convite" width="320"> | <img src="docs/screenshots/04-acoes-no-link.jpg" alt="Ações de compartilhar, QR code e excluir ao deslizar um link no iPhone" width="320"> |
| Controle do servidor e dos links pelo iPhone | Compartilhar, QR code e excluir deslizando o link |

## Modo standalone: tudo no APK, sem Termux (2.7)

A partir da versão 2.0, o app Android (`android-login/`) também roda o
PhotoHub inteiro sozinho, sem Termux/proot/Debian: portal de convidados,
painel nativo, geração de links com álbum, fila de upload e túnel público,
com o gotohp e o cloudflared embutidos no APK (~56 MB, só arm64). O modo
Termux abaixo continua funcionando em paralelo; banco e fila dos dois modos
são separados.

> ⚠️ **Aviso importante:** o PhotoHub usa uma rota não oficial do Google Fotos. O Google pode limitar, deslogar ou até encerrar a conta conectada a qualquer momento. Use sempre uma conta Google secundária, criada só pra isso — nunca sua conta principal, de trabalho ou de estudos. Mantenha outra cópia das fotos importantes: não deixe o PhotoHub ser o único lugar onde elas existem.

Uso rápido:

1. Instale o APK 2.7 no aparelho servidor (um celular Android parado), abra o app e
   toque em **Entrar com Google (standalone)** para conectar a conta dedicada.
2. Toque em **Ligar servidor** (notificação fixa "PhotoHub rodando"; o
   aparelho precisa ficar ligado, na tomada e com internet) e aceite a
   permissão de notificações. O status mostra a porta real do portal
   (8787, ou a próxima livre até 8797 se ela estiver ocupada — ex.: servidor
   do Termux ainda rodando; nesse caso o app avisa e os links já saem com a
   porta certa). Se o portal não abrir, o erro aparece na tela.
3. Para receber de fora da rede local, toque em **Ligar túnel público** e
   aguarde a URL `https://*.trycloudflare.com` (quick tunnel gratuito; a URL
   muda a cada vez que o túnel religa). Sem túnel, os links só abrem na mesma
   rede Wi-Fi, pelo IP local do aparelho.
4. Em **Novo link de envio**, informe título (vazio = "Envio de fotos"),
   álbum (vazio = **sem álbum**, as fotos vão para a biblioteca; para o
   álbum ter o nome do evento, repita o nome), dias e GiB, e toque em
   **Criar link** — ele já sai copiado e o app mostra o
   **QR code** grande do link para a pessoa apontar a câmera. Compartilhe
   também pelos botões **Copiar link**/**QR code**/**Compartilhar** na lista
   de links (que mostra arquivos recebidos e uso da cota de cada link).
   Link revogado ou expirado sai da lista principal e vai para **Links
   encerrados** (seção recolhida), com **Reativar** (pelo prazo restante, ou
   +7 dias se já expirou) e **Excluir** definitivo (não apaga os arquivos já
   recebidos).
5. A pessoa abre o link no navegador e escolhe **Selecionar da galeria**
   (fotos/vídeos, abre a galeria no Android e no iPhone) ou **Selecionar
   arquivos** (inclui RAW/HEIC/DNG e formatos menos comuns). Cada envio tem
   botão **Cancelar** enquanto ainda não foi salvo no Google Fotos, e os
   cards **continuam na página após atualizar** (o portal guarda os envios
   no navegador e reconsulta o status). Cada card mostra a **miniatura** da
   foto (ou um frame do vídeo; RAW/DNG/HEIC sem suporte no navegador mostra
   um ícone com o tipo) — a miniatura vem do arquivo local da pessoa, nada
   extra é enviado ao servidor, e uma versão pequena fica guardada no
   navegador para o card restaurado continuar com imagem. Ela aguarda o "✅ Salvo no álbum —
   pode apagar do celular" (confirmação automática só com prova no JSON do
   gotohp, igual ao modo Termux). No painel do app, os recebimentos são
   **agrupados por dispositivo** — nome fixo derivado do navegador (ex.:
   "iPhone · Safari", "Android · Chrome"; o nome real do aparelho não é
   acessível pela web) com **apelido editável** ao lado — e cada arquivo tem
   **barra de progresso** com %. O envio funciona tanto pelo túnel HTTPS
   quanto pelo link HTTP da rede local. O botão **Limpar recebimentos**
   apaga registros/arquivos de envios parados, com falha, em revisão e
   confirmados, preservando fila e envio em andamento. Durante o envio, o
   card mostra **velocidade e tempo restante** (ex.: "2,4 MB/s · faltam
   ~3 min"). Quando tudo confirma, aparece o bloco **"Tudo salvo no Google
   Fotos"** com o resumo e o botão **Apagar do aparelho**, que abre o passo
   a passo do sistema da pessoa (o navegador não consegue apagar fotos da
   galeria sozinho) com as miniaturas do que apagar. Na criação do link dá
   para informar o **link do álbum compartilhado** (opcional, https — o
   gotohp não gera link compartilhável; compartilhe o álbum no Google
   Fotos e cole aqui): ao concluir, a pessoa vê **"Ver suas fotos no
   Google Fotos"**. O painel do app avisa se o **túnel cair** ou se o
   **espaço livre** do aparelho ficar baixo (<2 GiB ou <10%).
6. **Backup próprio** (seção no app): quem instalar o PhotoHub no próprio
   Android pode fazer backup das próprias fotos/vídeos na **própria conta
   Google**, direto do aparelho, sem servidor de terceiros — login
   standalone (a credencial fica só no aparelho), seleção múltipla da
   galeria/arquivos, álbum opcional (vazio = biblioteca), fila com
   progresso, confirmação só com prova do gotohp e, no fim, botão
   **Apagar do aparelho** para os confirmados (diálogo do sistema no
   Android 11+; antes disso, instrução manual). Só Android, app aberto
   durante o envio, rota não oficial como o resto.

> **Novidades da 2.5:** botão **Editar** em cada link já criado (app e painel web) —
> título, álbum, validade (dias a partir de hoje ou manter), cota e link
> do álbum compartilhado, sem trocar o endereço do link e sem perder os
> recebimentos; links encerrados também são editáveis (continuam
> encerrados até reativar). Ao salvar o link do álbum, se for a **URL
> longa** da página do álbum (`photos.google.com/album/AF1Qip…` ou
> `/share/AF1Qip…`), o PhotoHub extrai a identificação do álbum e os
> próximos envios caem **nesse álbum existente** — resolve o caso de
> criar/compartilhar o álbum manualmente e o envio criar outro com o
> mesmo nome. Link **curto** (`photos.app.goo.gl`) não identifica o
> álbum: o app/painel avisa na hora e o fluxo certo é deixar o PhotoHub
> criar o álbum no primeiro upload, compartilhar esse álbum no Google
> Fotos e colar o link editando o link.
>
> Também: **link automático do álbum** — com o campo álbum preenchido,
> assim que o álbum existe (primeiro upload ou URL longa colada) a
> página da pessoa mostra "Ver suas fotos no Google Fotos" sem precisar
> colar link manual (manual tem prioridade; álbum vazio = sem link).
> O gotohp **não compartilha** o álbum sozinho: para a pessoa ver sem
> login, o dono compartilha uma vez no Google Fotos, pelo botão
> **Abrir/compartilhar álbum** de cada link (disponível após o primeiro
> upload). Criar/editar com nome de álbum já usado avisa que é o
> **mesmo** álbum; renomear o álbum na edição mantém o destino (o
> título dentro do Google Fotos não muda sozinho).
>
> Melhorias aprovadas 1–5: **(1) religar o túnel** e **(2) notificações**
> são do **app Android** (standalone) — no modo Termux não há notificação
> nem religação automática do túnel. **(3) Duplicada sem subir bytes:**
> antes de enviar, o portal calcula o SHA-256 do arquivo em fatias de
> 4 MiB (implementação incremental em JS puro, funciona também no HTTP da
> rede local, onde `crypto.subtle` não existe; o card mostra
> "Verificando… %") e pergunta ao servidor (`POST /check`). Só marca
> "✅ Já estava salvo — pode apagar" com prova real: job confirmado com o
> mesmo hash+tamanho e `mediaKey` ou registro de duplicado remoto —
> duplicado/cópia sozinho não é prova. Sem prova (ou se a verificação
> falhar), o envio segue normal. A duplicada detectada não grava bytes
> nem consome a cota do link (arquivos e bytes), e entra no resumo de
> conclusão como confirmada. Hashear arquivo grande leva um tempo no
> aparelho antes do envio começar. **(4) Histórico por link** no painel:
> arquivos confirmados, dispositivos distintos (jobs não expirados),
> bytes salvos (soma dos confirmados) e última atividade registrada.
> **(5) Wake Lock no portal:** enquanto houver arquivo na fila ou
> enviando, a página tenta manter a tela ligada e mostra o aviso de
> manter a tela aberta — fechar ou bloquear pausa o envio, e ao reabrir
> basta selecionar o mesmo arquivo para retomar. Nem todo navegador
> permite Wake Lock (ex.: HTTP na rede local); nesse caso vale o aviso.


> **Novidades da 2.6:** lista de links compacta no app e no painel web — cada link é
> um item curto (título, álbum e resumo em poucas linhas) com botão
> **•••** à direita abrindo o menu de ações (Copiar link, QR code,
> Compartilhar, Editar, Abrir/compartilhar álbum, Revogar; nos
> encerrados: Reativar, Editar, Excluir). Isso corrige os espaços
> enormes entre links: antes os 5–6 botões lado a lado estouravam a
> largura, os últimos espremiam e quebravam letra a letra, esticando a
> altura da linha. O resumo não repete mais a mesma informação em duas
> linhas.

> **Novidades da 2.7:** nova interface do app Android no tema **Dark premium** (variação 2, com os
> cards espaçados e botões grandes da variação 1): fundo escuro, verde neon
> suave como acento, cabeçalho com logo, seções em cards arredondados (Conta
> Google, Servidor, Backup próprio), status do servidor/túnel em verde bem
> visível, botões de toque grandes (56dp; primários em verde, desligar/apagar
> em vermelho escuro), campos e barras de progresso no mesmo tema e diálogos
> escuros. Junto vem a **barra de navegação inferior** com 5 abas —
> **Início** (conta standalone + servidor/túnel), **Links** (criar,
> lista com menu ••• e encerrados), **Recebidos** (por dispositivo,
> apelidos, limpar), **Backup** (backup próprio) e **Ajustes** (login
> pelo Termux) — aba ativa em verde neon, mensagem de status visível
> acima da barra em qualquer aba e estado preservado ao trocar de aba.
> Junto vem o botão de **ajuda "!"** dentro de cada caixa de entrada,
> no canto direito interno (o campo reserva espaço para o texto não
> passar por baixo da bolinha)
> (nome do evento, álbum, link do álbum compartilhado, validade, limite
> em GiB, álbum do backup próprio, senha do painel e apelido do
> dispositivo — inclusive no diálogo de editar link): tocar abre a
> explicação do campo, o que acontece se preencher ou deixar vazio. O
> painel web ganhou o mesmo "!" dentro dos campos de criar/editar link
> e na senha. A tela de login ganhou o **aviso da conta secundária**
> (rota não oficial; nunca a conta principal). E a aba Backup ganhou o
> **backup automático (pasta vigiada)**: escolha uma pasta do aparelho
> (ex.: DCIM/Camera, permissão permanente via seletor do Android) e
> foto/vídeo novo sobe sozinho para o álbum configurado (vazio =
> biblioteca), com varredura a cada 15 min com o serviço ligado e ao
> abrir o app; o que já confirmou não sobe de novo (registro por
> arquivo e hash), arquivo com menos de 1 minuto espera a próxima
> varredura e o original **nunca** é apagado automaticamente — apagar
> continua manual. Status (pasta, pendentes, último envio) e botão de
> desativar ficam na aba Backup; ativado, religa após reiniciar o
> aparelho junto com o serviço.

Detalhes de implementação, compilação (`build-gotohp.sh`,
`build-cloudflared.sh`, `build-zxing.sh`, `build-apk.sh`), roteiro de teste completo e
limitações em [`android-login/README.md`](android-login/README.md).

## Passo a passo completo (do zero ao primeiro upload)

Testado de ponta a ponta em 22/12/2026 num celular Android parado: foto enviada pelo link de convite chegou ao Google Fotos em **qualidade original** e com o aviso **“Este item não consome espaço no armazenamento da sua conta”**. A integração continua não oficial e pode mudar; preserve outra cópia dos originais.

1. **Instale o Termux** (F-Droid ou GitHub, não a versão antiga da Play Store) e abra o app.
2. **Baixe o PhotoHub** no Termux:
   ```bash
   pkg update && pkg install -y git
   termux-setup-storage
   cd ~ && git clone https://github.com/dutragusta/PhotoHub.git
   cd ~/PhotoHub
   ```
3. **Instale o servidor** (cria a senha do painel, 12+ caracteres, e roda os testes):
   ```bash
   bash install.sh
   ```
4. **Compile o gotohp-cli** dentro do Debian ARM64 (demora alguns minutos):
   ```bash
   bash build-cli.sh
   bash cli.sh creds list   # esperado por enquanto: No credentials found
   ```
5. **Ligue o servidor** e deixe rodando nesta sessão do Termux:
   ```bash
   bash start.sh
   # Portal http://127.0.0.1:8787 · Painel http://127.0.0.1:8788
   ```
6. **Baixe o app de login**: em [Releases](https://github.com/dutragusta/PhotoHub/releases), baixe o `PhotoHub-Login.apk` mais recente no próprio aparelho e instale (o Android pede permissão para instalar apps de fora da Play Store). SHA-256 da v1.0: `d826516c951a7ac2302a0d94d580fde1bbf16d2d15bf03beb3fd663e2c1c67ae`; certificado de assinatura SHA-256: `c37a0ce656bea19f19e74ddc4108e4111af8de9448402d2e40f379e3d0b63487`. Código-fonte em `android-login/`.
7. **Conecte a conta Google**: abra o PhotoHub Login, digite a senha do painel (passo 3), toque em **Entrar com Google**, entre com a conta dedicada e toque em **I agree**. O app entrega o token direto ao PhotoHub local; nada fica salvo no app. Se o envio direto falhar, use **Copiar token** e cole numa nova sessão do Termux com `bash conta.sh`.
8. **Confira a conta** numa nova sessão do Termux:
   ```bash
   cd ~/PhotoHub && bash cli.sh creds list   # a conta ativa tem *
   ```
9. **Ative a fila de backup** e reinicie o servidor (Ctrl+C na sessão dele):
   ```bash
   sed -i 's/^PH_BACKUP=.*/PH_BACKUP=1/' ~/.photohub/config
   bash start.sh
   ```
   Atenção: fotos já na fila começam a enviar assim que o backup liga.
10. **Teste pelo painel**: abra `http://127.0.0.1:8788`, entre com a senha, crie um link de convite, abra o link e envie uma foto descartável. Acompanhe o job no painel: `fila` → `enviando` → `revisar`.
11. **Confirme no Google Fotos** se a foto chegou em qualidade original e sem consumir cota. Estando lá, clique em **Confirmar backup** no painel para limpar a cópia local.
12. Para mandar o link para pessoas fora da sua rede, siga “Compartilhar fora de casa” abaixo (túnel Cloudflare apontando só para a porta 8787, nunca para a 8788).

## Primeiro teste sem Google

Com o ZIP em Downloads, abra o Termux atualizado. Conceda a permissão de arquivos na primeira etapa. Trabalhe na pasta pessoal do Termux para manter permissões e execução de scripts.

```bash
pkg update
pkg install unzip
termux-setup-storage
cd ~
unzip ~/storage/downloads/PhotoHub.zip
cd ~/PhotoHub
bash install.sh
bash start.sh
```

A instalação cria a senha local e testa o servidor com dados temporários. Requer Node 22.13 ou superior com node:sqlite, preferencialmente 24. Se o pacote LTS não tiver SQLite, confira a versão disponível no pacote nodejs do Termux. A instalação para se a biblioteca estiver ausente.

1. Abra http://127.0.0.1:8788 no próprio celular servidor. Use exatamente esse endereço. Entre e crie um convite.
2. Copie o link e abra em outra aba do mesmo celular. Selecione uma foto descartável. Confira o estado “fila” no painel. A configuração inicial PH_BACKUP=0 preserva os arquivos no aparelho.
3. Use Ctrl+C para encerrar o servidor. Para trocar a senha execute `bash senha.sh` e reinicie. As sessões duram oito horas ou até o reinício.

## Ativar o Google Fotos

Verifique se `dpkg --print-architecture` mostra aarch64. O script exige ambiente Termux de 64 bits. Um chip ARM64 por si só não verifica a arquitetura do Android instalado. Reserve espaço para Debian, dependências Go e mídia. O script usa a instalação Debian chamada debian, se existir, instala pacotes nela e substitui /usr/local/bin/gotohp-cli apenas depois do teste de ajuda.

```bash
cd ~/PhotoHub
bash build-cli.sh
bash cli.sh upload --help
bash cli.sh creds --help
```

A receita experimental fixa a tag v0.11.1, verifica o marcador de compilação cli, tenta uma compilação Go para Linux ARM64 sem CGO e limita paralelismo. Verifique as mensagens do compilador se dependências, versão de Go ou requisitos do projeto mudarem. Não use binários amd64 diretamente no ARM64. Se houver falha, mantenha o backup desativado.

### Autenticar a conta Google (Embedded Setup)

O `gotohp-cli` não tem login por e-mail/senha. Ele aceita o valor do cookie `oauth_token` gerado pelo Google Embedded Setup (ou a string bruta `androidId=...&Email=...&Token=...`). Sem isso, `creds list` mostra `No credentials found` e o upload falha com `no account is selected`. Use uma conta dedicada ao projeto.

A página web do PhotoHub, sozinha, não consegue gerar essa tela e capturar o cookie: o navegador bloqueia ler cookies de `accounts.google.com` a partir de outra origem, e o `oauth_token` é HttpOnly. Por isso existe o app companheiro em `android-login/`: ele abre o EmbeddedSetup numa WebView própria, lê o cookie via `CookieManager` e entrega só para o PhotoHub local (`POST /google-login`, porta do painel e com sessão). Com o servidor rodando (`bash start.sh`), instale o APK, digite a senha do painel, entre com a conta dedicada e toque em **I agree** — sem PC e sem copiar token. Detalhes e compilação em `android-login/README.md`. As rotas manuais abaixo continuam como alternativa.

Sem PC, no próprio celular servidor (o Chrome do Android não expõe o DevTools, mas o Firefox aceita extensão de cookies):

1. Instale o Firefox no celular servidor e, nele, a extensão **Cookie-Editor** (addons.mozilla.org, compatível com Firefox for Android).
2. No Firefox, abra https://accounts.google.com/EmbeddedSetup e entre com a conta dedicada.
3. Toque em **I agree / Concordo**. A página pode ficar carregando para sempre; é o comportamento esperado.
4. Sem sair da aba, abra o menu do Firefox → **Extensões** → **Cookie-Editor**, localize o cookie `oauth_token` e copie **só o valor** dele.
5. Cole no Termux (passo seguinte) e use na hora: o cookie é de uso único e vida curta. Depois, limpe os dados do Firefox/extensão ou desinstale os dois.

Alternativa com PC: no Chrome, abra o mesmo endereço, entre, clique em **I agree**, aperte `F12` → **Application** (ou **Storage**) → **Cookies** → `https://accounts.google.com` e copie só o valor do `oauth_token`.

Esse valor é uma credencial: não envie por chat, não cole em issue/commit e não salve em arquivo versionado. Se precisar de arquivo temporário via USB, apague-o logo após importar.

No Termux do celular servidor, importe sem gravar no histórico do shell:

```bash
cd ~/PhotoHub
bash conta.sh        # cola o oauth_token; a entrada fica oculta
bash cli.sh creds list
```

O `conta.sh` repassa o valor por stdin para `cli.sh creds add -`; o gotohp troca o cookie por uma credencial, valida e já deixa essa conta selecionada (marcada com `*` no `creds list`). Só use `bash cli.sh creds set seu-email@example.com` se houver mais de uma conta e a ativa não for a certa. As credenciais ficam na configuração do CLI dentro do Debian (proot). Não compartilhe tokens, logs ou backups dessa pasta. O PhotoHub usa a conta selecionada; não alterne contas na mesma base porque a deduplicação é global. Se o Google rejeitar o cookie, gere um novo no Embedded Setup e rode `bash conta.sh` de novo.

Teste primeiro com uma imagem descartável própria. Troque o caminho pelo de uma imagem real. `-t`/`--threads` é flag do subcomando `upload` (não do comando raiz) e no celular servidor fica em `1`: o servidor já chama o CLI com `--threads 1` e processa um item por vez, para não travar nos 4 GB de RAM nem no I/O via proot.

```bash
cp ~/storage/downloads/teste.jpg ~/.photohub/teste.jpg
bash cli.sh upload "$HOME/.photohub/teste.jpg" -t 1
echo $?
```

Confira se a imagem abre no Google Fotos na conta certa. A cópia teste.jpg é manual e fica fora da fila. O adaptador mantém os padrões de qualidade e cota do CLI, sem impor opções adicionais. A integração é não oficial. O PhotoHub não mede a cota, não comprova armazenamento ilimitado e não garante fidelidade do arquivo remoto. Verifique o consumo antes e depois, considerando eventual atraso na atualização. Preserve outra cópia dos originais.

Após verificar o CLI, habilite o processamento de toda a fila.

```bash
sed -i 's/^PH_BACKUP=.*/PH_BACKUP=1/' ~/.photohub/config
bash start.sh
```

O painel informa se a ajuda do CLI respondeu. Isso não prova autenticação.

### Álbum por link e confirmação automática

Cada link de convite pode ter um **álbum** no Google Fotos (campo no painel). Nome do evento vazio vira "Envio de fotos"; **álbum vazio significa sem álbum** — o upload vai sem `--album`, direto para a biblioteca, e a confirmação vira "✅ Salvo no Google Fotos — pode apagar". Para o álbum ter o nome do evento, repita o nome no campo do álbum. O nome do evento, sozinho, **não aparece no Google Fotos**: ele só existe no PhotoHub e na página do convidado (no Google Fotos, o que aparece é o nome do álbum, quando há um).

Detalhe importante do gotohp: `--album "<nome>"` **sempre cria um álbum novo** com aquele nome; reutilizar o mesmo álbum exige passar a **album key** (`AF1Qip...`) que o JSON da primeira vez devolve. O PhotoHub guarda essa key na tabela `albums` (nome normalizado → key) e, nos envios seguintes — inclusive de outros links com o mesmo nome de álbum — chama `--album <key>`. Se a key falhar (ex.: álbum apagado no Google Fotos), ela é limpa e o worker tenta uma vez pelo nome, criando um álbum novo e guardando a key nova. Álbuns duplicados criados antes dessa correção podem ser mesclados manualmente no Google Fotos (selecionar as fotos de um e adicionar ao outro, depois apagar o vazio).

Velocidade: o portal envia **até 3 arquivos em paralelo** (chunks sequenciais por arquivo) e a confirmação não segura a vaga do próximo envio; o worker agrupa os arquivos prontos do mesmo álbum numa **única invocação** do gotohp (janela de coleta de até 5s enquanto ainda há arquivos chegando, até 20 por lote) com `--threads 4` (`PH_THREADS` no modo Termux). Isso corta o custo fixo por arquivo, mas o teto continua sendo a rede: upload da casa, Wi-Fi do celular servidor e o túnel. Arquivo pareável (Live Photo) ainda espera até 60s pelo par antes de subir sozinho.

O CLI roda com `--no-tui` e devolve um JSON final. Só com prova nesse JSON o PhotoHub confirma sozinho: sucesso com `mediaKey` (ou duplicado remoto) marca o job como `confirmado`, grava a `mediaKey`, apaga a cópia local e a página do convidado mostra **“✅ Salvo no álbum — pode apagar do celular”**. Se o álbum falhar, o JSON não vier ou algo ficar ambíguo, o job vai para `revisar`, a cópia local é mantida e a página avisa para **não apagar ainda**. Falha do CLI continua com as tentativas automáticas.

### Live Photos

Se o mesmo link receber um par com o mesmo nome-base — foto `IMG_1234.heic` (ou `.jpg`) e vídeo `IMG_1234.mov` (ou `.mp4`) — os dois sobem juntos com `--pair-live-photos` e viram uma Live Photo no Google Fotos. Para dar tempo de o par chegar, um arquivo “pareável” espera até 60 segundos na fila antes de subir sozinho. Atenção: pelo navegador do iPhone, ao selecionar uma Live Photo normalmente só a foto é enviada (o vídeo pareado não vai junto); para parear, envie os dois arquivos (por exemplo, exportando os originais pelo app Arquivos).

## Compartilhar fora de casa

Em outra sessão do Termux execute `cd ~/PhotoHub && bash tunnel.sh quick`. Copie a origem HTTPS fornecida pelo Cloudflare, sem barra final. Edite PH_URL em ~/.photohub/config com essa origem e reinicie apenas o servidor. Copie o convite novamente no painel. O endereço do túnel rápido muda quando o túnel reinicia. Use apenas para testes.

Para uso contínuo crie um túnel gerenciado no painel Cloudflare e configure o hostname público com serviço HTTP em http://127.0.0.1:8787. Nunca direcione para 8788. Use um domínio configurado na Cloudflare e um cloudflared com suporte a --token-file.

```bash
cd ~/PhotoHub
bash tunnel.sh config
bash tunnel.sh run
```

Ajuste PH_URL para a origem HTTPS definitiva e reinicie o servidor. O arquivo config é interpretado pelo Bash. Mantenha privado e edite só com dados confiáveis. Use limites de requisição no Cloudflare antes de distribuir convites amplamente. O token depois de # permite enviar sem login. Compartilhe com pessoas de confiança. Revogar impede novos envios, sem cancelar backups já recebidos. Não há listagem pública. A página exibe o destino das fotos. Obtenha consentimento antes de receber arquivos pessoais.

Opcionalmente instale e abra Termux:Boot da mesma origem do Termux. Execute `bash boot.sh` para criar ~/.termux/boot/photohub. Após reiniciar, ele solicita wake lock, inicia o servidor e, se existir token, o túnel fixo. Evite iniciar cópias em paralelo. Para desativar remova o script de inicialização criado. Acompanhe server.log e tunnel.log em ~/.photohub e faça rotação manual. Teste economia de bateria, temperatura, reinício, Wi-Fi e funcionamento com tela apagada. O Android pode encerrar processos.

## Operação e recuperação

- Envio em partes sequenciais de 2 MiB. Até 4 GiB por arquivo e 3.000 recebimentos por convite. A cota do link (arquivos e bytes) não conta expirados, duplicados nem cópias — duplicada detectada pelo `/check` não sobe bytes nem consome cota. Reserva de 512 MiB livres para o sistema. Os limites não substituem monitoramento.
- Selecione o mesmo arquivo no mesmo navegador e origem para retomar. A página compara SHA-256 das partes anteriores. O navegador precisa de HTTPS ou localhost e armazenamento local. Partes incompletas expiram após 24 horas sem atividade. Convites vencidos exigem novo envio.
- Formatos aceitos (até 4 GiB por arquivo): fotos AVIF, BMP, GIF, HEIC, HEIF, ICO, JPG/JPEG, PNG, TIF/TIFF, WebP, DNG e RAW (CR2, CR3, NEF, ARW, ORF, RAF, RW2, PEF, SR2); vídeos 3GP, 3G2, ASF, AVI, DIVX, M2T, M2TS, M4V, MKV, MMV, MOD, MOV, MP4, MPG/MPEG, MTS, TOD, WMV, TS e WebM. O servidor verifica extensão e assinatura inicial (magic bytes) onde há assinatura conhecida; formatos sem assinatura simples são aceitos pela extensão, recusando executável/script óbvio disfarçado. Não decodifica toda a mídia e não inclui antivírus. Use apenas com convidados conhecidos. SQLite e arquivos ficam em ~/.photohub, sem criptografia própria. Guarde backup protegido dessa pasta com o serviço parado.
- Antes de subir bytes, o portal hasheia o arquivo (SHA-256 em fatias) e o `/check` marca duplicada só com prova de confirmação no Google Fotos (ver "Novidades da 2.5" acima). Uma cópia idêntica que mesmo assim subir é descartada depois de comparar o SHA-256 com um item já registrado. Se o original falhou, reenvie o primeiro item. Registros confirmados continuam participando da deduplicação mesmo se alguém apagar a foto na nuvem.
- O worker revalida o conteúdo e processa um item por vez. Falhas com código de saída diferente de zero têm até cinco tentativas totais com intervalos de 30, 60, 120 e 240 segundos. Timeout de uma hora, erros de execução e falhas de integridade exigem revisão. Reenvio manual reinicia o contador.
- Código zero ou reinício durante envio levam a “revisar”. Confira a mídia na conta correta. Se faltar, use Reenviar. Se estiver acessível, use Confirmar backup para registrar e apagar a cópia local. A limpeza roda também na inicialização. Nunca confirme só pelo nome se houver fotos parecidas.
- Se o CLI falhar ao iniciar, confira a arquitetura, a ajuda e o login em uma sessão Termux. Reinicie o servidor após corrigir. O painel evita expor a saída bruta do CLI por conter possíveis dados privados.

## Validação reproduzível

```bash
node --test test.mjs ui.test.mjs
for s in *.sh; do bash -n "$s" || exit 1; done
```

Consulte TESTES.txt para os resultados locais. O teste HTTP usa um processo CLI simulado que falha na primeira chamada. O teste do cliente usa DOM e rede simulados. O `browser_test.py` é opcional e só roda em computador: ele exige Playwright + Chromium e **não** deve ser executado no Termux/Android (lá a validação é `node --test test.mjs ui.test.mjs` mais o teste manual no navegador do aparelho). A falta do módulo `playwright` no celular servidor não é erro da instalação. Para executar o teste de navegador em um computador com Node e Python, use um ambiente virtual com Playwright.

```bash
python -m pip install playwright
python -m playwright install chromium
python browser_test.py
```

Validado em aparelho real (celular Android parado, 22/12/2026): compilação ARM64, login pelo app companheiro, upload pelo painel e foto em qualidade original sem consumo de cota. Pendente de validação: Chromium, Safari/iOS, formatos HEIC/MOV, túnel externo e reinício via Termux:Boot. Antes de usar com um evento, teste um vídeo maior que 2 MiB, interrompa a rede, retome e confira no Google Fotos antes de limpar. Teste revogação usando outro aparelho em 4G.

## Referências consultadas

- https://github.com/xob0t/gotohp e https://github.com/xob0t/gotohp/releases
- https://github.com/xob0t/gotohp/blob/main/main_cli.go
- https://github.com/termux/proot-distro
- https://developers.cloudflare.com/tunnel/get-started/quick-tunnels/
- https://developers.cloudflare.com/cloudflare-one/networks/connectors/cloudflare-tunnel/configure-tunnels/cloudflared-parameters/run-parameters/

## Próxima versão (2.9, código local — não publicada)

App Android com Material 3 Expressive real (Material Components 1.14.0,
tema `Theme.Material3Expressive.Dark`, componentes da biblioteca,
DynamicColors) e ícone flor-lente. Build do app migrado para Gradle
(wrapper 8.9 + AGP 8.7.3); detalhes em `android-login/README.md`.

Correção 2.8.1: a 2.8 crashava ao abrir por dois bugs do build manual —
o `R.jar` não entrava no dex (nenhuma classe R em runtime) e o campo
dentro do `TextInputLayout` recebia `FrameLayout.LayoutParams` em vez de
`LinearLayout.LayoutParams` (`ClassCastException`). Ambos corrigidos;
app ganhou tela de erro com stack trace (`CrashActivity`) em vez de
"falhas contínuas" sem pista. Validado abrindo no celular servidor.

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
