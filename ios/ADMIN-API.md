# PhotoHub — API de administração (Moto → iPhone)

Protocolo da Fase 1, para a Fase 2 (aba Moto do app iOS) consumir.
Implementação Android: `AdminServer.java` (socket/token/auditoria) +
`AdminCore.java` (roteamento/auth/rate limit, testável em JVM).

## Transporte e endereço

- HTTP na rede local, porta **8798** (fallback automático até 8808 se
  ocupada; o QR de pareamento sempre traz a porta real).
- Base: `http://<host>:<porta>/admin/v1`
- O admin escuta **mesmo com o portal de convidados desligado** — é
  assim que o iPhone religa portal/túnel. Só morre se o usuário tocar
  "Desligar" na notificação do PhotoHub no Moto ou o processo cair.
- HTTPS não existe nesta fase: o token viaja em claro no Wi-Fi de
  casa. Melhoria futura registrada (certificado próprio + pinning).

## Pareamento

No Moto: Ajustes → "Controle pelo iPhone" → "Parear iPhone (mostrar
QR)". O QR contém JSON versionado:

```json
{
  "v": 1,
  "type": "photohub-admin",
  "name": "moto g(9) play",
  "host": "192.168.0.10",
  "port": 8798,
  "token": "<64 hex = 256 bits>"
}
```

- O iPhone guarda `host`, `port` e `token` no **Keychain**.
- Gerar um QR novo no Moto **invalida o token anterior na hora**.
- "Desparear iPhone" no Moto apaga o token: tudo passa a responder 401.
- Se o IP do Moto mudar (DHCP), o pareamento quebra até escanear um
  QR novo — recomendar reserva de IP no roteador. (Descoberta mDNS é
  melhoria futura possível.)
- O token no Moto fica cifrado com chave do Android KeyStore
  (AES-GCM) em armazenamento privado do app.

## Autenticação

Toda chamada exige:

```
Authorization: Bearer <token>
```

- Sem header, token errado ou Moto não pareado → **401**
  `{"error":"Não autorizado"}` (sem detalhe, sempre igual).
- Comparação em tempo constante no servidor.
- Rate limit por IP, janela de 1 minuto: **240 requisições** no geral
  e **10 falhas de autenticação**; acima disso → **429**
  `{"error":"Muitas tentativas. Tente de novo em instantes."}` até a
  janela virar.
- Link de convidado (portal, porta 8787) não tem relação com esta
  API: token de convite não autentica aqui e vice-versa.

## Erros

Sempre JSON `{"error": "<mensagem pt-BR>"}` com status 400 (validação),
401 (auth), 404 (inexistente), 405 (método), 409 (conflito, ex.: túnel
não subiu), 413 (corpo > 16 KiB), 429 (rate limit), 500 (genérico,
sem detalhe interno).

## Endpoints

### `GET /admin/v1/status`

```json
{
  "serverOn": true,
  "serverPreferenceOn": true,
  "portalPort": 8787,
  "portalError": "",
  "adminPort": 8798,
  "tunnelOn": true,
  "tunnelReady": true,
  "tunnelStarting": false,
  "tunnelReconnecting": false,
  "publicUrl": "https://exemplo.trycloudflare.com",
  "tunnelError": "",
  "tunnelRestartAt": null,
  "account": "conta-secundaria@example.com",
  "accountConnected": true,
  "freeBytes": 12345678901,
  "queue": {"recebendo": 1, "fila": 2, "confirmado": 42},
  "inviteBaseUrl": "https://exemplo.trycloudflare.com"
}
```

- `serverOn` = portal escutando de verdade; `serverPreferenceOn` =
  preferência salva (pode estar ligando).
- `publicUrl` muda a cada religada do túnel quick: **nunca** confiar
  em URL salva; sempre reler do status.
- `tunnelReady` = conexão registrada com a borda da Cloudflare. A URL
  do quick tunnel é impressa antes do registro e pode nunca resolver
  no DNS se ele falhar (sintoma de 30/12/2026) — por isso `publicUrl`
  só vem preenchida com `tunnelReady: true`, e 60 s sem registro vira
  erro + reconexão automática com `--protocol http2`. APK antigo não
  manda o campo: cliente trata ausência como pronto.
- `account` vem de cache de até 5 min (consultar o gotohp é lento);
  pode vir `""` logo após ligar, com `accountConnected: false`.
- `tunnelRestartAt` = epoch em segundos do religamento automático
  agendado, ou `null`.
- `queue` só traz estados com contagem > 0. Estados possíveis:
  `recebendo`, `fila`, `enviando`, `confirmado`, `duplicado`,
  `revisar`, `expirado`, `cópia`, `cancelado` (conforme o motor).

### `GET /admin/v1/links`

`{"links": [ <link>, ... ]}` — ativos e encerrados, recentes primeiro.

Objeto link:

```json
{
  "id": "<48 hex>",
  "title": "Viagem",
  "album": "Maceió",
  "shareUrl": "",
  "effectiveShareUrl": "",
  "albumShareUrl": "",
  "albumOwnerUrl": "https://photos.google.com/album/AF1Qip...",
  "albumState": "unshared",
  "albumError": "",
  "expires": 1799000000,
  "capBytes": 5368709120,
  "active": true,
  "expired": false,
  "url": "https://exemplo.trycloudflare.com/#<id>",
  "notice": "",
  "usedFiles": 12,
  "usedBytes": 345678901,
  "confirmedFiles": 10,
  "devices": 3,
  "savedBytes": 300000000,
  "lastUploadAt": 1798000000,
  "pendingFiles": 2
}
```

**Álbum criado ao criar o link** (não só no primeiro upload): com
`album` preenchido, o Moto cria o álbum no Google Fotos em segundo
plano (`gotohp album create`, patch local, com fallback de imagem
inicial). Links antigos com álbum ainda sem key ganham o álbum ao
listar/abrir o convite (uma vez, com backoff de 180 s após falha — o
polling de 5 s não martela o gotohp).

**Link do álbum: público × privado (31/12/2026).** A URL
`photos.google.com/album/AF1Qip...` é **privada**: só abre para o
dono logado e dá 404 para o convidado sem login — ela nunca vai
para a página do convite nem é "o link do álbum" para copiar. Só
link **público** de compartilhamento vai para o convidado:
`https://photos.app.goo.gl/<algo>` ou
`https://photos.google.com/share/<algo>?key=<algo>`, colado pelo
dono depois de compartilhar o álbum uma vez no Google Fotos (só
**Colaborações desativado**; comentários/reações e localização
podem ficar ligados — o envio é pela página do PhotoHub, sem
consumir a cota do convidado, e o álbum é só para ver). Campos:

- `shareUrl`: valor cru salvo no link (pode ser público, privado
  `/album/...` apontando um álbum existente, ou `""`).
- `albumShareUrl` / `effectiveShareUrl`: somente o link **público**
  (o que o convidado vê e o que "copiar link do álbum" copia);
  `""` sem link público. Nunca contém URL `/album/...`.
- `albumOwnerUrl`: URL **privada** para o dono abrir o álbum e
  compartilhar ("Abrir álbum no Google Fotos (para
  compartilhar)"); `""` se o álbum ainda não existe. Nunca mandar
  ao convidado.
- `albumState`: `"none"` (sem álbum) | `"pending"`
  (criando/aguardando) | `"error"` (última tentativa falhou; o link
  continua válido para upload e o álbum também nasce no primeiro
  envio) | `"unshared"` (álbum criado, ainda sem link público — o
  convite mostra texto discreto, sem botão de álbum) | `"ready"`
  (álbum criado **e** link público disponível). Link antigo com
  URL privada salva cai em `"unshared"` automaticamente, sem
  quebrar o convite de envio.
- `albumError`: mensagem curta da última falha, ou `""`.

Compartilhamento automático (APK 2.10.6+): ao criar/reaproveitar o
álbum, o Android roda `gotohp album share <albumKey>` (patch local,
ShareAlbum da API mobile) e salva a ShareURL pública. Ela só entra
em `albumShareUrl`/`ready` depois de os interruptores serem
conferidos no aparelho (Colaborações desativado, comentários/
reações e localização ligados); antes disso o estado segue
`unshared` e o compartilhamento manual colado no app continua como
fallback permanente (Android direto; iOS via `PATCH` com
`shareUrl`). Cliente
antigo que receba URL `/album/...` em `albumShareUrl` (APK antigo)
deve classificá-la como privada e tratar como `unshared`.

`url` já vem montada com a base atual (túnel ou rede local) — o
iPhone gera o QR/compartilha a partir dela. `notice` traz avisos
informativos de criação/edição (álbum reutilizado, shareUrl sem key).
**`lastUploadAt` é `null`** enquanto o link nunca recebeu envio
(link recém-criado sempre vem assim) — cliente deve tratar como
opcional. Foi a causa do bug da Fase 2 no teste real de 30/12/2026:
o iOS esperava número e o decode de links/criação quebrava.

### `POST /admin/v1/links` → 201 `{"link": <link>}`

Corpo (todos opcionais; defaults = UI do Android):

```json
{"title": "Viagem", "album": "Maceió", "days": 7, "gb": 5, "shareUrl": ""}
```

Validações idênticas às da UI: título/álbum até 80 caracteres, álbum
diferente de `AUTO`, `days` 1–365, `gb` 1–100, `shareUrl` https válida
até 500 caracteres ou vazia. Título vazio vira "Envio de fotos";
álbum vazio = sem álbum (biblioteca). Com álbum preenchido, a criação
do álbum é disparada em segundo plano: a resposta pode vir com
`albumState: "pending"` e virar `"unshared"` (álbum criado, share
automático em andamento/aguardando conferência) numa listagem
seguinte; `"ready"` com o link público automático verificado ou
colado manualmente. O link já nasce válido para upload mesmo
se o álbum falhar (`"error"` + `albumError`). `shareUrl` público
colado já na criação é aceito; URL `/album/...` também é aceita
(aponta o álbum existente), mas não vai para o convidado.

### `PATCH /admin/v1/links/:id` → `{"link": <link>}`

Parcial: qualquer subconjunto de `title`, `album`, `shareUrl`,
`days` (conta a partir de hoje), `gb`, e/ou `active` (boolean:
`false` encerra, `true` reativa — expirado reativado ganha +7 dias).
Edição que adiciona/troca o álbum também dispara a criação do álbum
em segundo plano (mesmos `albumState`/`albumShareUrl`/
`albumOwnerUrl`/`albumError`). O fluxo "Colar link de
compartilhamento" do iOS é um `PATCH` só com `shareUrl` (link
público validado no cliente; o servidor aceita qualquer https
válida, inclusive `/album/...` para apontar álbum existente, e a
classificação público/privado decide o que o convidado vê). 404 se
o link não existe.

### `DELETE /admin/v1/links/:id` → `{"deleted": true}`

Exclui o link; jobs já recebidos são preservados. 404 se não existe.

### `GET /admin/v1/jobs`

`{"jobs": [...]}` — 200 mais recentes:

```json
{
  "id": "<job>", "linkId": "<link>", "name": "IMG_0001.HEIC",
  "size": 3456789, "receivedBytes": 3456789, "state": "confirmado",
  "note": "", "tries": 0, "updated": 1798000000,
  "deviceId": "abc123", "deviceName": "iPhone · Safari",
  "deviceNickname": "iPhone da Maria"
}
```

**`deviceId` é `null`** em jobs antigos, de antes do rastreio de
dispositivo (colunas `device_id`/`device_name` adicionadas depois;
`deviceName` vem normalizado como "Dispositivo desconhecido",
`deviceId` não). Cliente deve tratar como opcional.

### `GET /admin/v1/devices`

`{"devices": [{"id","name","nickname","updated"}, ...]}` — `name` é o
rótulo fixo detectado do navegador; `nickname` é editável.

### `PATCH /admin/v1/devices/:id`

Corpo `{"nickname": "iPhone da Maria"}` (até 80 chars; vazio limpa).
→ `{"updated": true}`; 404 se o dispositivo não existe.

### `POST /admin/v1/server`

Corpo `{"on": true|false}` → objeto de status. Desligar derruba
portal **e túnel**, mas o admin continua respondendo (é assim que
religa). O bind do portal é assíncrono: confirme no próximo
`GET status` (`serverOn`).

### `POST /admin/v1/tunnel`

Corpo `{"on": true}` liga (liga o portal antes se preciso; a URL
aparece no status em segundos — faça polling). 409 com mensagem se o
cloudflared não puder subir.

Corpo `{"on": false, "restartAfterMinutes": 30}` desliga e agenda
religamento automático (1–1440 min; omitir = não religar). **Avisar
na UI do iPhone**: desligar o túnel corta o acesso público; o
controle continua pela rede local. `tunnelRestartAt` no status
mostra o agendamento; ligar manualmente cancela o agendamento.

## Auditoria

O Moto registra localmente (`photohub/admin-audit.log`, rotação em
~256 KiB) cada mutação e falha de auth: timestamp, ação, IP,
resultado — nunca o token. Não há endpoint para ler o log nesta fase.

## Notas para a Fase 2 (iOS)

- Polling de status a cada ~5 s é folgado dentro do rate limit.
- Timeout curto (5 s) + tratar 401 como "pareamento inválido,
  escanear QR de novo".
- Guardar host/porta/token no Keychain; nome do aparelho (`name` do
  QR) para exibir na aba Moto.
- A aba Enviar **não** usa esta API: ela fala com o portal de
  convidados (`/check`, `/start`, `/part`, `/status` na porta 8787
  ou via túnel), como o navegador do convidado.
