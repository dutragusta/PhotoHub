import http from 'node:http'
import fs from 'node:fs'
import os from 'node:os'
import path from 'node:path'
import crypto from 'node:crypto'
import {DatabaseSync} from 'node:sqlite'
import {execFile,spawn} from 'node:child_process'
import {promisify} from 'node:util'
import {createInterface} from 'node:readline/promises'
process.umask(0o077)
const env=process.env, root=path.resolve(env.PH_HOME||path.join(os.homedir(),'.photohub'))
fs.mkdirSync(root,{recursive:true,mode:0o700})
const file=id=>path.join(root,id), token=()=>crypto.randomBytes(24).toString('hex')
const pass=p=>crypto.scryptSync(p,salt,32), now=()=>Math.floor(Date.now()/1000)
const salt=fs.existsSync(file('salt'))?fs.readFileSync(file('salt')):crypto.randomBytes(32)
if(process.argv[2]==='password'){
 const rl=createInterface({input:process.stdin,terminal:false})
 const [p]=await (async()=>{for await(const line of rl)return [line];return []})()
 rl.close()
 if(!p||p.length<12)throw Error('Use ao menos 12 caracteres')
 fs.writeFileSync(file('salt'),salt);fs.writeFileSync(file('password'),pass(p));process.exit()
}
if(!fs.existsSync(file('password')))throw Error('Execute bash senha.sh antes de iniciar')
const secret=fs.readFileSync(file('password'))
const db=new DatabaseSync(file('hub.sqlite'))
db.exec(`PRAGMA journal_mode=WAL;
CREATE TABLE IF NOT EXISTS links(id TEXT PRIMARY KEY,title TEXT,expires INTEGER,cap INTEGER,active INTEGER DEFAULT 1);
CREATE TABLE IF NOT EXISTS jobs(id TEXT PRIMARY KEY,link TEXT,name TEXT,size INTEGER,off INTEGER DEFAULT 0,state TEXT DEFAULT 'recebendo',updated INTEGER,digest TEXT,tries INTEGER DEFAULT 0,due INTEGER DEFAULT 0,note TEXT DEFAULT '');
CREATE UNIQUE INDEX IF NOT EXISTS dedup ON jobs(digest) WHERE digest IS NOT NULL;
CREATE INDEX IF NOT EXISTS queue ON jobs(state,due);
CREATE TABLE IF NOT EXISTS devices(id TEXT PRIMARY KEY,name TEXT,nickname TEXT DEFAULT '',updated INTEGER);
CREATE TABLE IF NOT EXISTS albums(name TEXT PRIMARY KEY,album_key TEXT,created INTEGER);`)
const run=(q,...a)=>db.prepare(q).run(...a),one=(q,...a)=>db.prepare(q).get(...a),all=(q,...a)=>db.prepare(q).all(...a)
let albumColumnNew=false
for(const [table,col] of [['links','album'],['links','share_url'],['jobs','mediakey'],['jobs','device_id'],['jobs','device_name'],['albums','last_error'],['albums','last_attempt']])
 if(!all(`PRAGMA table_info(${table})`).some(c=>c.name===col)){db.exec(`ALTER TABLE ${table} ADD COLUMN ${col} TEXT`);if(col==='album')albumColumnNew=true}
// Só na migração antiga (coluna recém-criada) o álbum herdava o título.
// Hoje álbum vazio significa "sem álbum" (biblioteca), então não preencher.
if(albumColumnNew)run("UPDATE links SET album=title WHERE album IS NULL")
run("UPDATE links SET album='' WHERE album IS NULL")
run("UPDATE links SET share_url='' WHERE share_url IS NULL")
function validShareUrl(value){
 if(value===undefined||value===null)return ''
 check(typeof value==='string',400,'Link do álbum compartilhado inválido')
 const url=value.trim()
 if(!url)return ''
 let parsed
 try{parsed=new URL(url)}catch{check(false,400,'Link do álbum compartilhado inválido: use uma URL https válida')}
 check(url.length<=500&&!/\s/.test(url)&&parsed.protocol==='https:'&&!!parsed.hostname,400,'Link do álbum compartilhado inválido: use uma URL https válida, sem espaços, até 500 caracteres')
 return url
}
const albumNorm=name=>String(name||'').trim().replace(/\s+/g,' ').toLowerCase()
const albumKeyFor=name=>one('SELECT album_key FROM albums WHERE name=?',albumNorm(name))?.album_key||null
function saveAlbumKey(name,key){
 if(name&&typeof key==='string'&&key.startsWith('AF1Qip'))
 run("INSERT INTO albums(name,album_key,created,last_error) VALUES(?,?,?,'') ON CONFLICT(name) DO UPDATE SET album_key=excluded.album_key,last_error=''",albumNorm(name),key,now())
}
// A URL longa da página do álbum traz a album key no caminho
// (photos.google.com/album/AF1Qip... ou /share/AF1Qip...?key=...).
// Com ela, dá para apontar os uploads para um álbum que já existe no
// Google Fotos (ex.: criado/compartilhado manualmente) em vez de o gotohp
// criar outro com o mesmo nome. Link curto (photos.app.goo.gl) não traz a
// key e não é resolvido por rede: gera aviso, sem mapear nada.
function extractAlbumKey(shareUrl){
 if(!shareUrl)return null
 let parsed
 try{parsed=new URL(shareUrl)}catch{return null}
 if(parsed.hostname!=='photos.google.com')return null
 const m=parsed.pathname.match(/\/(?:album|share)\/(AF1Qip[A-Za-z0-9_-]+)/)
 return m?m[1]:null
}
// Classificação da URL do álbum (31/12/2026): só link PÚBLICO de
// compartilhamento vai para o convidado — photos.app.goo.gl/<algo> ou
// photos.google.com/share/<algo> com key=. A URL /album/AF1Qip... é
// PRIVADA (só abre para o dono logado; convidado sem login recebe
// 404) e nunca entra na página do convite: serve para o dono abrir/
// compartilhar e para apontar um álbum existente.
function isPublicShareUrl(value){
 if(typeof value!=='string')return false
 const url=value.trim()
 if(!url||url.length>500||/\s/.test(url))return false
 let parsed
 try{parsed=new URL(url)}catch{return false}
 if(parsed.protocol!=='https:'||parsed.username||parsed.password)return false
 if(parsed.hostname==='photos.app.goo.gl')
  return parsed.pathname.length>1&&!parsed.pathname.slice(1).includes('/')
 if(parsed.hostname==='photos.google.com'){
  const rest=parsed.pathname.replace(/^\/u\/\d+(?=\/|$)/,'')
  return rest.startsWith('/share/')&&rest.length>7&&!rest.slice(7).includes('/')
   &&!!parsed.searchParams.get('key')
 }
 return false
}
function isPrivateAlbumUrl(value){
 if(typeof value!=='string')return false
 let parsed
 try{parsed=new URL(value.trim())}catch{return false}
 if(parsed.protocol!=='https:'||parsed.hostname!=='photos.google.com')return false
 const rest=parsed.pathname.replace(/^\/u\/\d+(?=\/|$)/,'')
 return rest.startsWith('/album/')&&rest.length>7&&!rest.slice(7).includes('/')
}
// Aviso informativo ao salvar share_url (não bloqueia). Chamar DEPOIS
// de mapear a key, para saber se o álbum já é conhecido.
function shareWarning(album,shareUrl){
 if(!shareUrl)return ''
 if(isPublicShareUrl(shareUrl)){
  if(!album||extractAlbumKey(shareUrl)||albumKeyFor(album))return ''
  return '⚠️ Esse link público do álbum não traz a identificação do álbum (AF1Qip...), então, se ele for de um álbum que o PhotoHub ainda não conhece, os envios podem criar OUTRO álbum com o mesmo nome e o compartilhado ficar vazio. Fluxo certo: deixe o PhotoHub criar o álbum ao criar o link, compartilhe ESSE álbum no Google Fotos (só Colaborações desativado; comentários e localização podem ficar ligados) e cole o link photos.app.goo.gl em “Colar link de compartilhamento” no menu do link.'
 }
 if(isPrivateAlbumUrl(shareUrl))
  return 'ℹ️ URL privada do álbum guardada'+(album&&extractAlbumKey(shareUrl)?': os envios caem nesse álbum existente':'')+'. Ela só abre para você logado, então NÃO vai para o convidado (daria erro sem login) e o botão de ver o álbum ainda não aparece no convite. Para ele aparecer: abra o álbum no Google Fotos → Compartilhar → criar link, desative só Colaborações (comentários e localização podem ficar ligados), copie o link photos.app.goo.gl e cole em “Colar link de compartilhamento” no menu do link.'
 return '⚠️ Esse endereço não é um link público de compartilhamento do Google Fotos (photos.app.goo.gl/… ou photos.google.com/share/…?key=…), então ele não vai para o convidado e o botão de ver o álbum não aparece no convite. Compartilhe o álbum no Google Fotos (só Colaborações desativado) e cole o link photos.app.goo.gl em “Colar link de compartilhamento” no menu do link.'
}
// Ao salvar share_url com álbum nomeado: se a URL traz a key, grava o
// mapeamento nome→key para os próximos uploads irem para esse álbum.
// Retorna o aviso a mostrar ('' quando está tudo certo).
function applyShareMapping(album,shareUrl){
 const key=extractAlbumKey(shareUrl)
 if(album&&key)saveAlbumKey(album,key)
 return shareWarning(album,shareUrl)
}
// URL PRIVADA automática do álbum (photos.google.com/album/<key>): só
// para o dono abrir/compartilhar — nunca vai para o convidado (404 sem
// login). O gotohp não compartilha álbum (só cria e adiciona itens).
function albumUrlFor(album){
 if(!album)return ''
 const key=albumKeyFor(album)
 return key?'https://photos.google.com/album/'+key:''
}
// Link do álbum seguro para o CONVIDADO: somente o link público colado
// manualmente. Sem ele, '' (a página mostra texto discreto, sem botão
// que dá 404).
function effectiveShareUrl(link){
 return isPublicShareUrl(link.share_url)?link.share_url.trim():''
}
// URL para o dono abrir o álbum e compartilhar (privada).
function ownerAlbumUrl(link){
 return albumUrlFor(link.album)
  ||(isPrivateAlbumUrl(link.share_url)||isPublicShareUrl(link.share_url)?link.share_url.trim():'')
}
// Aviso informativo (não bloqueia): nome de álbum já usado por outro link
// ou já mapeado significa MESMO álbum de destino, reutilizado pela key.
function duplicateAlbumNotice(album,excludeId=''){
 if(!album)return ''
 const norm=albumNorm(album)
 const other=all('SELECT album FROM links WHERE id!=?',excludeId).some(l=>albumNorm(l.album)===norm)
 if(!other&&!albumKeyFor(album))return ''
 return 'ℹ️ O álbum "'+album+'" já existe no PhotoHub: os envios deste link vão para o MESMO álbum no Google Fotos (reutilizado, não cria outro).'
}
// Renomear o álbum na edição mantém o destino: copia a key do nome antigo
// para o novo (o mapeamento antigo fica, para outros links que ainda usam
// o nome antigo não quebrarem). Se o novo nome já tem key própria, ela
// vence e os envios caem nesse álbum já existente. O título dentro do
// Google Fotos NÃO muda sozinho (o gotohp não renomeia álbum).
function renameAlbumNotice(oldAlbum,newAlbum){
 if(!oldAlbum||!newAlbum||albumNorm(oldAlbum)===albumNorm(newAlbum))return ''
 const oldKey=albumKeyFor(oldAlbum)
 if(!oldKey)return ''
 const newKey=albumKeyFor(newAlbum)
 if(newKey&&newKey!==oldKey)
  return 'ℹ️ Já existe um álbum "'+newAlbum+'" conhecido: os próximos envios vão para ESSE álbum, não para o antigo "'+oldAlbum+'".'
 if(!newKey)saveAlbumKey(newAlbum,oldKey)
 return 'ℹ️ Álbum renomeado para "'+newAlbum+'" mantendo o mesmo destino: os próximos envios caem no mesmo álbum do Google Fotos. O título lá dentro não muda sozinho — renomeie também no Google Fotos, se quiser.'
}
const joinNotices=(...parts)=>parts.filter(Boolean).join('\n\n')
const job=id=>one('SELECT * FROM jobs WHERE id=?',id)
const chunk=2**21, GiB=2**30
const check=(ok,status=400,message='Dados inválidos')=>{if(!ok)throw Object.assign(Error(message),{status})}
const media=new Set(('avif bmp gif heic heif ico jpg jpeg png tif tiff webp dng cr2 cr3 nef arw orf raf rw2 pef sr2 '+
 '3gp 3g2 asf avi divx m2t m2ts m4v mkv mmv mod mov mp4 mpg mpeg mts tod wmv ts webm').split(' '))
const extOf=name=>String(name).toLowerCase().split('.').pop()
const stemOf=name=>String(name).replace(/\.[^.]*$/,'').toLowerCase()
function valid(buf,ext){
 const hex=buf.toString('hex'),ascii=(a,b)=>buf.toString('ascii',a,b),ftyp=ascii(4,8)==='ftyp'
 const tiff=hex.startsWith('49492a00')||hex.startsWith('4d4d002a')||hex.startsWith('49495500')||hex.startsWith('4d4d0055')
 switch(ext){
 case 'jpg':case 'jpeg':return hex.startsWith('ffd8ff')
 case 'png':return hex.startsWith('89504e470d0a1a0a')
 case 'gif':return ['GIF87a','GIF89a'].includes(ascii(0,6))
 case 'webp':return ascii(0,4)==='RIFF'&&ascii(8,12)==='WEBP'
 case 'bmp':return ascii(0,2)==='BM'
 case 'ico':return hex.startsWith('00000100')
 case 'tif':case 'tiff':case 'dng':case 'cr2':case 'nef':case 'arw':case 'orf':case 'rw2':case 'pef':case 'sr2':return tiff
 case 'raf':return ascii(0,8)==='FUJIFILM'
 case 'cr3':return ftyp&&ascii(8,11)==='crx'
 case 'avif':return ftyp&&['avif','avis'].includes(ascii(8,12))
 case 'heic':case 'heif':case 'mp4':case 'mov':case 'm4v':case '3gp':case '3g2':return ftyp
 case 'mkv':case 'webm':return hex.startsWith('1a45dfa3')
 case 'avi':return ascii(0,4)==='RIFF'&&ascii(8,12)==='AVI '
 case 'divx':return ascii(0,4)==='RIFF'
 case 'mpg':case 'mpeg':case 'mod':return hex.startsWith('000001ba')||hex.startsWith('000001b3')
 case 'wmv':case 'asf':return hex.startsWith('3026b2758e66cf11a6d900aa0062ce6c')
 case 'ts':case 'mts':case 'm2t':case 'm2ts':case 'tod':return buf[0]===0x47&&(buf.length<189||buf[188]===0x47||buf[192]===0x47)
 default: // sem assinatura simples conhecida (ex.: mmv): aceita pela extensão,
  // mas recusa executável/script óbvio disfarçado
  return !(ascii(0,2)==='MZ'||hex.startsWith('7f454c46')||ascii(0,2)==='#!'||ascii(0,5)==='<?php'||ascii(0,1)==='<')
 }
}
const pairPhoto=new Set(['heic','heif','jpg','jpeg']),pairVideo=new Set(['mov','mp4'])
const pairable=name=>pairPhoto.has(extOf(name))||pairVideo.has(extOf(name))
const pairWait=Number(env.PH_PAIR_WAIT??60)
function pairOf(j,states){
 return all(`SELECT * FROM jobs WHERE link=? AND id!=? AND state IN (${states.map(()=>'?').join(',')})`,j.link,j.id,...states)
  .find(o=>stemOf(o.name)===stemOf(j.name)&&((pairPhoto.has(extOf(j.name))&&pairVideo.has(extOf(o.name)))||(pairVideo.has(extOf(j.name))&&pairPhoto.has(extOf(o.name)))))
}
async function hash(id){
 const h=crypto.createHash('sha256')
 for await(const buf of fs.createReadStream(file(id)))h.update(buf)
 return h.digest('hex')
}
const busy=new Set()
async function finish(j){
 if(busy.has(j.id))return
 busy.add(j.id)
 try{
 const digest=await hash(j.id)
 const prior=one('SELECT id FROM jobs WHERE digest=?',digest)
 if(prior){
 run("UPDATE jobs SET state='duplicado',note=? WHERE id=?",prior.id,j.id)
 fs.rmSync(file(j.id),{force:true})
 }else{
 const partner=pairable(j.name)?pairOf(j,['fila']):null
 if(partner)run('UPDATE jobs SET due=0 WHERE id=?',partner.id)
 run("UPDATE jobs SET state='fila',digest=?,due=? WHERE id=?",digest,pairable(j.name)&&!partner?now()+pairWait:0,j.id)
 }
 }finally{busy.delete(j.id)}
}
function clean(){
 run("UPDATE jobs SET state='expirado' WHERE state='recebendo' AND off<size AND updated<?",now()-86400)
 for(const j of all("SELECT id,state FROM jobs WHERE state IN ('confirmado','expirado','duplicado')")){
 if(j.state!=='duplicado'&&!fs.existsSync(file(j.id)))continue
 fs.rmSync(file(j.id),{force:true})
 // Duplicado fica duplicado: note guarda o id do job-prova (inclusive o
 // criado pelo /check, sem bytes). Reescrever para 'cópia'/'limpo'
 // apagaria a prova. 'cópia' só existe em bancos antigos.
 if(j.state==='expirado')run("UPDATE jobs SET note='limpo' WHERE id=?",j.id)
 }
}
run("UPDATE jobs SET state='revisar',note='Interrupção durante o envio' WHERE state='enviando'")
for(const j of all("SELECT * FROM jobs WHERE state='recebendo' AND off=size"))await finish(j)
clean()
const cli=env.PH_CLI||'gotohp-cli', execute=promisify(execFile)
// cli.sh pode perder o bit executável (ex.: push via API do GitHub): roda via bash.
const cliParts=cli.endsWith('.sh')?['bash',cli]:[cli]
const cliArgs=args=>[...cliParts.slice(1),...args]
// execFile não entrega stdin de forma confiável; para `creds add -` usamos spawn.
function cliRun(args,input='',timeout=120000){
 return new Promise((resolve,reject)=>{
 const child=spawn(cliParts[0],cliArgs(args),{stdio:['pipe','pipe','pipe']})
 let out='',err=''
 const timer=setTimeout(()=>{child.kill('SIGTERM');reject(Error('timeout'))},timeout)
 child.stdout.on('data',d=>{out+=d;if(out.length>1048576)child.kill('SIGTERM')})
 child.stderr.on('data',d=>{err+=d;if(err.length>1048576)child.kill('SIGTERM')})
 child.on('error',e=>{clearTimeout(timer);reject(e)})
 child.on('close',code=>{clearTimeout(timer);code===0?resolve(out):reject(Object.assign(Error('cli '+code),{code,stderr:err,stdout:out}))})
 child.stdin.end(input)
 })
}
let enabled=false,working=false
if(env.PH_BACKUP==='1'){
 try{const r=await execute(cliParts[0],cliArgs(['upload','--help']))
 if(!/threads/.test(r.stdout+r.stderr))throw Error()
 enabled=true
 }catch{console.error('CLI incompatível ou ausente. Fila pausada.')}
}
// Criação antecipada do álbum: ao criar/editar o link (force) ou ao
// listar/abrir link antigo com álbum sem key, cria o álbum VAZIO via
// `gotohp album create <nome>` (patch local) em segundo plano, para o
// convite já mostrar o botão do álbum. Idempotente: key existente nunca
// recria, uma tentativa por álbum por vez, falha recente bloqueia nova
// tentativa automática por 180 s. O gotohp NÃO compartilha o álbum.
const albumInFlight=new Map()
const albumRow=album=>one('SELECT * FROM albums WHERE name=?',albumNorm(album))
function recordAlbumAttempt(album,error){
 run('INSERT INTO albums(name,album_key,created,last_error,last_attempt) VALUES(?,NULL,?,?,?) ON CONFLICT(name) DO UPDATE SET last_error=excluded.last_error,last_attempt=excluded.last_attempt',albumNorm(album),now(),String(error||'').slice(0,240),now())
}
function clearAlbumKey(album){
 // Mantém a linha com last_attempt=agora: a criação antecipada não
 // recria álbum vazio em paralelo com o retry de upload pelo nome.
 run("INSERT INTO albums(name,album_key,created,last_error,last_attempt) VALUES(?,NULL,?,'',?) ON CONFLICT(name) DO UPDATE SET album_key=NULL,last_error='',last_attempt=excluded.last_attempt",albumNorm(album),now(),now())
}
// none (sem álbum) | pending (criando) | error (falhou) | unshared
// (álbum criado, ainda sem link público — convidado não vê botão) |
// ready (álbum criado E link público disponível). Link antigo com URL
// privada salva cai em unshared automaticamente.
function albumStateFor(link){
 if(!link?.album)return 'none'
 if(albumKeyFor(link.album))return effectiveShareUrl(link)?'ready':'unshared'
 if(albumInFlight.has(albumNorm(link.album)))return 'pending'
 return albumRow(link.album)?.last_error?'error':'pending'
}
const albumErrorFor=link=>albumStateFor(link)==='error'?(albumRow(link.album)?.last_error||''):''
function ensureAlbum(album,force=false){
 album=String(album||'').trim()
 if(!album)return Promise.resolve(null)
 const existing=albumKeyFor(album)
 if(existing)return Promise.resolve(existing)
 const norm=albumNorm(album)
 if(albumInFlight.has(norm))return albumInFlight.get(norm)
 const last=Number(albumRow(album)?.last_attempt||0)
 if(!force&&last&&now()-last<180)return Promise.resolve(null)
 const promise=(async()=>{
  try{
   const out=await cliRun(['album','create',album],'',90000)
   const m=String(out).match(/"albumKey"\s*:\s*"(AF1Qip[A-Za-z0-9_-]+)"/)
   if(!m)throw Error('sem album key')
   saveAlbumKey(album,m[1]);recordAlbumAttempt(album,'')
   return m[1]
  }catch(e){
   const text=String(e.stderr||e.stdout||e.message||'').toLowerCase()
   recordAlbumAttempt(album,/no account is selected|no credentials/.test(text)
    ?'Nenhuma conta Google conectada.'
    :/unknown command|unknown flag/.test(text)
     ?'O gotohp ainda não sabe criar álbum antecipado; o álbum nasce no primeiro envio.'
     :'Não foi possível criar o álbum no Google Fotos. O link continua válido para enviar fotos.')
   return null
  }finally{albumInFlight.delete(norm)}
 })()
 albumInFlight.set(norm,promise)
 return promise
}
function parseSummary(out){
 const text=String(out||'')
 for(let i=text.lastIndexOf('{');i>=0;i=text.lastIndexOf('{',i-1)){
 try{const j=JSON.parse(text.slice(i));if(Array.isArray(j.results))return j}catch{}
 }
 return null
}
function safeName(name){
 const base=path.basename(String(name)).replace(/[\0-\x1f/\\]/g,'_').trim()
 return base&&base!=='.'&&base!=='..'?base:'arquivo'
}
const threads=Math.max(1,Math.min(16,Number(env.PH_THREADS||4)||4))
const batchMax=Math.max(1,Number(env.PH_BATCH_MAX||20)||20)
const batchWaitMs=Math.max(0,Number(env.PH_BATCH_WAIT_MS??5000)||0)
const albumOfJob=j=>{const l=one('SELECT album FROM links WHERE id=?',j.link);return (l?.album||'').trim()}
async function collectBatch(first){
 const album=albumOfJob(first),norm=albumNorm(album)
 const batch=[first],seen=new Set([first.id])
 const claim=j=>{if(seen.has(j.id)||batch.length>=batchMax)return false
 seen.add(j.id);batch.push(j);return true}
 const partner=pairable(first.name)?pairOf(first,['fila']):null
 if(partner)claim(partner)
 const gather=()=>{
 for(const j of all("SELECT * FROM jobs WHERE state='fila' AND due<=? ORDER BY rowid LIMIT 100",now())){
 if(batch.length>=batchMax)break
 if(seen.has(j.id))continue
 if(albumNorm(albumOfJob(j))!==norm)continue
 claim(j)
 const p2=pairable(j.name)?pairOf(j,['fila']):null
 if(p2)claim(p2)
 }
 }
 gather()
 // Janela curta de coleta: só espera se ainda há arquivos chegando que
 // podem entrar no mesmo lote; arquivo sozinho não paga o atraso.
 const deadline=Date.now()+batchWaitMs
 while(batch.length<batchMax&&Date.now()<deadline&&
 one("SELECT count(*) n FROM jobs WHERE state='recebendo'").n>0){
 await new Promise(r=>setTimeout(r,250));gather()
 }
 return {batch,album}
}
async function work(){
 if(working||!enabled)return
 const first=one("SELECT * FROM jobs WHERE state='fila' AND due<=? ORDER BY rowid LIMIT 1",now())
 if(!first)return
 working=true
 const stage=file('.upload-'+token())
 let batch=[]
 try{
 const collected=await collectBatch(first)
 batch=collected.batch
 const album=collected.album
 // Reconfere estado (cancelamento pode ter removido job da fila).
 batch=batch.filter(j=>job(j.id)?.state==='fila')
 if(!batch.length)return
 for(const j of batch)run("UPDATE jobs SET state='enviando',tries=tries+1 WHERE id=?",j.id)
 const ready=[]
 for(const j of batch){
 if(await hash(j.id)!==j.digest){
 run("UPDATE jobs SET state='falha',note='Integridade divergente' WHERE id=?",j.id)
 }else ready.push(j)
 }
 batch=ready
 if(!batch.length)return
 fs.mkdirSync(stage,{mode:0o700})
 const paths=batch.map(j=>{
 let dest=path.join(stage,safeName(j.name)),n=1
 while(fs.existsSync(dest))dest=path.join(stage,safeName(j.name).replace(/(\.[^.]*)$/,'-'+(++n)+'$1'))
 try{fs.linkSync(file(j.id),dest)}catch{fs.copyFileSync(file(j.id),dest)}
 return dest
 })
 const hasPair=batch.some(j=>pairable(j.name)&&batch.some(o=>o.id!==j.id&&o.link===j.link&&stemOf(o.name)===stemOf(j.name)&&pairVideo.has(extOf(o.name))!==pairVideo.has(extOf(j.name))))
 // --album com NOME sempre cria álbum novo no gotohp; reutilizar exige a
 // album key (AF1Qip...) devolvida no JSON da primeira vez.
 let storedKey=album?albumKeyFor(album):null
 if(album&&!storedKey)storedKey=await ensureAlbum(album,false)
 const runCli=async albumArg=>{
 const args=['upload',...paths,'--threads',String(threads),'--no-tui',
 ...(albumArg?['--album',albumArg]:[]),...(hasPair?['--pair-live-photos']:[])]
 let stdout='',cliError=null
 try{stdout=(await execute(cliParts[0],cliArgs(args),{timeout:3600000,maxBuffer:16*1024*1024})).stdout}
 catch(e){cliError=e;stdout=e.stdout||''}
 return {summary:parseSummary(stdout),cliError}
 }
 let {summary,cliError}=await runCli(album?storedKey||album:null)
 if(album&&storedKey&&summary?.album?.error){
 // Key pode apontar para álbum apagado no Google: limpa e tenta uma vez
 // pelo nome, que cria um álbum novo e devolve a key nova. Erro de CLI
 // sem erro de álbum NÃO entra aqui: com o álbum criado na criação do
 // link, retry pelo nome duplicaria o álbum a cada falha transitória;
 // a fila tenta de novo com a mesma key.
 clearAlbumKey(album)
 ;({summary,cliError}=await runCli(album))
 }
 if(!summary){
 if(cliError)throw cliError
 for(const j of batch)run("UPDATE jobs SET state='revisar',note='CLI retornou 0 sem confirmação. Confira no Google Fotos.' WHERE id=?",j.id)
 return
 }
 if(album&&!summary.album?.error)saveAlbumKey(album,summary.album?.albumKeys?.[0])
 const resultFor=j=>summary.results.find(r=>(r.paths||[r.path]).some(p=>path.basename(p||'')===path.basename(paths[batch.indexOf(j)])))
 for(const j of batch){
 const r=resultFor(j)
 if(summary.album?.error){
 run("UPDATE jobs SET state='revisar',note=?,mediakey=? WHERE id=?",'Enviado, mas o álbum falhou: confira no Google Fotos',r?.mediaKey||null,j.id)
 }else if(r?.success&&r.mediaKey){
 run("UPDATE jobs SET state='confirmado',note=?,mediakey=? WHERE id=?",album?'salvo no álbum':'salvo no Google Fotos',r.mediaKey,j.id)
 }else if(r?.skipped&&r.skipCode==='remote-duplicate'){
 run("UPDATE jobs SET state='confirmado',note='já estava no Google Fotos',mediakey=? WHERE id=?",r.mediaKey||null,j.id)
 }else{
 const again=j.tries<4
 run('UPDATE jobs SET state=?,note=?,due=? WHERE id=?',again?'fila':'falha','Falha no CLI',now()+Number(env.PH_DELAY||30)*2**j.tries,j.id)
 }
 }
 clean()
 }catch(e){
 for(const j of batch){
 if(job(j.id)?.state!=='enviando')continue
 const again=j.tries<4&&Number.isInteger(e.code)
 run('UPDATE jobs SET state=?,note=?,due=? WHERE id=?',again?'fila':'falha','Falha no CLI '+(e.code||'ou interrupção'),now()+Number(env.PH_DELAY||30)*2**j.tries,j.id)
 }
 }finally{fs.rmSync(stage,{recursive:true,force:true});working=false}
}
setInterval(()=>work().catch(console.error),1000)
setInterval(clean,60000)
// Histórico por link (dashboard): confirmados = state='confirmado';
// devices = device_id distintos (não nulos/vazios) entre jobs do link que
// não expiraram; savedBytes = soma de size dos confirmados; lastAt =
// max(updated) de todos os jobs do link (última atividade de recebimento
// registrada) ou null sem jobs. Duplicado não infla confirmados/bytes.
function linkHistory(linkId){
 const h=one(`SELECT
 (SELECT count(*) FROM jobs WHERE link=? AND state='confirmado') confirmedFiles,
 (SELECT count(DISTINCT device_id) FROM jobs WHERE link=? AND state!='expirado' AND device_id IS NOT NULL AND device_id!='') devices,
 (SELECT coalesce(sum(size),0) FROM jobs WHERE link=? AND state='confirmado') savedBytes,
 (SELECT max(updated) FROM jobs WHERE link=?) lastAt`,linkId,linkId,linkId,linkId)
 return {confirmedFiles:h.confirmedFiles,devices:h.devices,savedBytes:h.savedBytes,lastAt:h.lastAt??null}
}
function registerDevice(b){
 const deviceId=typeof b.deviceId==='string'&&/^[A-Za-z0-9_-]{8,80}$/.test(b.deviceId)?b.deviceId:null
 const deviceName=deviceId&&typeof b.deviceName==='string'?b.deviceName.replace(/[\0-\x1f]/g,' ').trim().slice(0,80)||'Dispositivo desconhecido':'Dispositivo desconhecido'
 if(deviceId)run("INSERT INTO devices(id,name,nickname,updated) VALUES(?,?,'',?) ON CONFLICT(id) DO UPDATE SET name=excluded.name,updated=excluded.updated",deviceId,deviceName,now())
 return [deviceId,deviceName]
}
const sessions=new Map(), failures=[]
const front=Number(env.PORT||8787),admin=Number(env.ADMIN_PORT||8788)
function serve(privatePort,port){
 const server=http.createServer(async(req,res)=>{
 res.setTimeout(90000,()=>res.destroy())
 res.setHeader('Cache-Control','no-store')
 res.setHeader('Referrer-Policy','no-referrer')
 res.setHeader('X-Content-Type-Options','nosniff')
 res.setHeader('Content-Security-Policy',"default-src 'self'; img-src 'self' data: blob:; media-src 'self' blob:; object-src 'none'; frame-ancestors 'none'; base-uri 'none'; form-action 'self'")
 const send=(data,status=200,type='application/json')=>{
 res.writeHead(status,{'Content-Type':type+'; charset=utf-8'})
 res.end(type==='application/json'?JSON.stringify(data):data)}
 try{
 const u=req.url
 if(privatePort)check(req.headers.host==='127.0.0.1:'+port,403)
 if(req.method==='GET'){
 const asset={'/':'index.html','/app.js':'app.js','/style.css':'style.css'}[u]
 check(typeof asset==='string',404)
 return send(fs.readFileSync(new URL(asset,import.meta.url),'utf8').replace('MODE_HERE',privatePort?'admin':'portal'),200,asset.endsWith('js')?'text/javascript':asset.endsWith('css')?'text/css':'text/html')
 }
 check(req.method==='POST'&&req.headers['x-ph']==='1',403)
 const len=Number(req.headers['content-length'])
 check(Number.isSafeInteger(len)&&len>=0&&len<=(u==='/part'?chunk:8192),413)
 let link
 if(!privatePort){
 link=one('SELECT * FROM links WHERE id=? AND active=1 AND expires>?',req.headers['x-link']||'',now())
 check(link,403,'Link inválido, expirado ou revogado')
 }
 const chunks=[]
 for await(const bytes of req)chunks.push(bytes)
 const raw=Buffer.concat(chunks)
 check(raw.length===len)
 const b=u==='/part'?{}:JSON.parse(raw.toString())
 if(privatePort){
 const sid=req.headers.authorization||''
 if(u==='/login'){
 while(failures.length&&failures[0]<now()-300)failures.shift()
 check(failures.length<8,429,'Aguarde cinco minutos')
 failures.push(now())
 check(typeof b.password==='string'&&crypto.timingSafeEqual(pass(b.password),secret),401,'Senha incorreta')
 failures.pop()
 const key=token();sessions.set(key,now()+28800);return send({key})
 }
 check(sessions.get(sid)>now(),401,'Entre novamente')
 if(u==='/logout'){sessions.delete(sid);return send({})}
 let notice=''
 if(u==='/create'){
 // Evento vazio ganha título padrão; álbum vazio = sem álbum (biblioteca).
 const title=typeof b.title==='string'&&b.title.trim()?b.title.trim():'Envio de fotos'
 const album=typeof b.album==='string'?b.album.trim():''
 const shareUrl=validShareUrl(b.shareUrl)
 check(title.length<=80&&album.length<=80&&!/^auto$/i.test(album)&&Number.isInteger(b.days)&&b.days>0&&b.days<=365&&Number.isInteger(b.gb)&&b.gb>0&&b.gb<=100)
 const dupNotice=duplicateAlbumNotice(album)
 run('INSERT INTO links(id,title,album,share_url,expires,cap) VALUES(?,?,?,?,?,?)',token(),title,album,shareUrl,now()+86400*b.days,b.gb*GiB)
 notice=joinNotices(dupNotice,applyShareMapping(album,shareUrl))
 void ensureAlbum(album,true)
 }else if(u==='/edit'){
 // Editar link já criado sem trocar o token: quem já tem o link continua
 // usando. Jobs antigos ficam; álbum novo vale para uploads futuros.
 // days vazio/null mantém a validade atual; preenchido conta de hoje.
 // Link encerrado também pode ser editado, mas continua encerrado
 // (reativar é ação separada) — salvo se só estava expirado e ganhou dias.
 const existing=one('SELECT * FROM links WHERE id=?',b.id)
 check(existing,404,'Link inexistente')
 const title=typeof b.title==='string'&&b.title.trim()?b.title.trim():'Envio de fotos'
 const album=typeof b.album==='string'?b.album.trim():''
 const shareUrl=validShareUrl(b.shareUrl)
 const keepDays=b.days===undefined||b.days===null||b.days===''
 check(title.length<=80&&album.length<=80&&!/^auto$/i.test(album)&&(keepDays||(Number.isInteger(b.days)&&b.days>0&&b.days<=365))&&Number.isInteger(b.gb)&&b.gb>0&&b.gb<=100)
 const dupNotice=albumNorm(album)===albumNorm(existing.album)?'':duplicateAlbumNotice(album,b.id)
 // URL longa colada manda no destino: sem aviso/cópia de renomear.
 const renameNotice=extractAlbumKey(shareUrl)?'':renameAlbumNotice(existing.album,album)
 run('UPDATE links SET title=?,album=?,share_url=?,expires=?,cap=? WHERE id=?',
  title,album,shareUrl,keepDays?existing.expires:now()+86400*b.days,b.gb*GiB,b.id)
 notice=joinNotices(dupNotice,renameNotice,applyShareMapping(album,shareUrl))
 void ensureAlbum(album,true)
 }else if(u==='/revoke')run('UPDATE links SET active=0 WHERE id=?',b.id)
 else if(u==='/reactivate'){
 const l=one('SELECT * FROM links WHERE id=?',b.id);check(l,404,'Link inexistente')
 // Reativar: se ainda tinha prazo, volta pelo restante; se já expirou,
 // ganha +7 dias a partir de agora.
 run('UPDATE links SET active=1,expires=? WHERE id=?',l.expires>now()?l.expires:now()+7*86400,b.id)
 }
 else if(u==='/delete-link')run('DELETE FROM links WHERE id=?',b.id) // jobs recebidos ficam
 else if(u==='/device-nickname'){
 check(typeof b.id==='string'&&typeof b.nickname==='string'&&b.nickname.trim().length<=60)
 run("INSERT INTO devices(id,name,nickname,updated) VALUES(?,?,?,?) ON CONFLICT(id) DO UPDATE SET nickname=excluded.nickname,updated=excluded.updated",b.id,'Dispositivo desconhecido',b.nickname.trim(),now())
 }
 else if(u==='/retry')run("UPDATE jobs SET state='fila',tries=0,due=0,note='' WHERE id=? AND state IN ('falha','revisar')",b.id)
 else if(u==='/confirm'){
 check(job(b.id)?.state==='revisar',409)
 run("UPDATE jobs SET state='confirmado',note='' WHERE id=?",b.id);clean()
 }else if(u==='/google-login'){
 // App companheiro (só nesta porta local e com sessão do painel): recebe o
 // oauth_token de uso único e repassa por stdin ao gotohp-cli. O valor nunca
 // é gravado em disco, banco ou log pelo PhotoHub.
 check(typeof b.token==='string'&&b.token.length>=20&&b.token.length<=4096&&!/\s/.test(b.token),400,'Token inválido')
 try{
 await cliRun(['creds','add','-'],b.token+'\n')
 }catch(e){console.error('google-login falhou:',e.code||e.message);check(false,502,'O gotohp recusou o login. Confira se o build-cli.sh já rodou e tente entrar de novo.')}
 let account=''
 try{
 const out=await cliRun(['creds','list'],'',60000)
 account=(out.match(/^\s*\*\s*(\S+)/m)||[])[1]||''
 }catch{}
 return send({ok:true,account})
 }else check(u==='/dashboard',404)
 const dashLinks=all(`SELECT links.*,'' AS album_url,(SELECT count(*) FROM jobs WHERE jobs.link=links.id AND jobs.state NOT IN ('expirado','duplicado','cópia')) files,(SELECT coalesce(sum(size),0) FROM jobs WHERE jobs.link=links.id AND jobs.state NOT IN ('expirado','duplicado','cópia')) used FROM links ORDER BY rowid DESC`)
 for(const l of dashLinks)if(l.active&&l.expires>now())void ensureAlbum(l.album,false)
 return send({enabled,notice,base:env.PH_URL||'http://127.0.0.1:'+front,links:dashLinks.map(l=>({...l,album_url:ownerAlbumUrl(l),album_share_url:effectiveShareUrl(l),album_state:albumStateFor(l),album_error:albumErrorFor(l),history:linkHistory(l.id)})),jobs:all('SELECT id,name,size,off,state,tries,note,link,mediakey,device_id,device_name FROM jobs ORDER BY rowid DESC LIMIT 200 OFFSET ?',Math.max(0,Number(b.page)||0)*200),devices:all('SELECT * FROM devices'),counts:all('SELECT state,count(*) n FROM jobs GROUP BY state')})
 }
 if(u==='/info'){void ensureAlbum(link.album,false);return send({title:link.title,album:link.album||'',shareUrl:effectiveShareUrl(link),albumShareUrl:effectiveShareUrl(link),albumState:albumStateFor(link),chunk})}
 if(u==='/check'||u==='/start'){
 const ext=extOf(b.name)
 check(typeof b.name==='string'&&b.name.length<=240&&media.has(ext)&&Number.isSafeInteger(b.size)&&b.size>=12&&b.size<=4*GiB,400,'Formato ou tamanho inválido')
 if(u==='/check'){
 // Duplicada antes de subir bytes: só marca com prova real de que o
 // conteúdo já está no Google Fotos — job confirmado com o mesmo
 // digest+tamanho e (mediakey não vazio OU note de duplicado remoto).
 // Duplicado/cópia sozinho não é prova. Sem prova, nenhum job é criado
 // e o portal segue o fluxo normal. Com prova, registra job
 // state='duplicado', off=size, digest=NULL (índice único), note=id do
 // job-prova, sem bytes e sem consumir cota (duplicado/cópia/expirado
 // ficam fora da contagem de arquivos e bytes do link).
 check(typeof b.hash==='string'&&/^[0-9a-f]{64}$/.test(b.hash),400,'Hash inválido')
 const proof=one("SELECT id FROM jobs WHERE digest=? AND size=? AND state='confirmado' AND ((mediakey IS NOT NULL AND mediakey!='') OR note='já estava no Google Fotos') ORDER BY rowid LIMIT 1",b.hash,b.size)
 if(!proof)return send({duplicate:false})
 const [deviceId,deviceName]=registerDevice(b)
 const id=token()+'.'+ext
 run("INSERT INTO jobs(id,link,name,size,off,state,updated,digest,note,device_id,device_name) VALUES(?,?,?,?,?,'duplicado',?,NULL,?,?,?)",id,link.id,b.name,b.size,b.size,now(),proof.id,deviceId,deviceName)
 return send({duplicate:true,id,state:'duplicado',album:link.album||'',shareUrl:effectiveShareUrl(link),albumShareUrl:effectiveShareUrl(link),albumState:albumStateFor(link)})
 }
 const usage=one("SELECT count(*) n,coalesce(sum(size),0) total FROM jobs WHERE link=? AND state NOT IN ('expirado','duplicado','cópia')",link.id)
 const stat=fs.statfsSync(root)
 const reserved=one("SELECT coalesce(sum(size-off),0) n FROM jobs WHERE state='recebendo'").n
 check(usage.n<3000&&usage.total+b.size<=link.cap&&stat.bavail*stat.bsize-reserved-b.size>512*2**20,507,'Limite do convite ou espaço insuficiente')
 const [deviceId,deviceName]=registerDevice(b)
 const id=token()+'.'+ext
 run('INSERT INTO jobs(id,link,name,size,updated,device_id,device_name) VALUES(?,?,?,?,?,?,?)',id,link.id,b.name,b.size,now(),deviceId,deviceName)
 return send({id,off:0})
 }
 const j=job(req.headers['x-id']||'')
 check(j&&j.link===link.id,404,'Envio inexistente')
 if(u==='/cancel'){
 check(['recebendo','fila'].includes(j.state)&&!busy.has(j.id),409,'Não dá mais para cancelar: o arquivo já está sendo salvo no Google Fotos.')
 run('DELETE FROM jobs WHERE id=?',j.id);fs.rmSync(file(j.id),{force:true})
 return send({cancelled:true,state:'cancelado'})
 }
 if(u==='/part'){
 check(link.expires>now()&&one('SELECT active FROM links WHERE id=?',link.id).active,403)
 check(j.state==='recebendo'&&!busy.has(j.id)&&Number(req.headers['x-offset'])===j.off&&len===Math.min(chunk,j.size-j.off)&&len>0,409,'Parte fora de ordem')
 if(!j.off&&!valid(raw,j.id.split('.')[1])){
 run("UPDATE jobs SET state='expirado' WHERE id=?",j.id)
 check(false,415,'Conteúdo incompatível com a extensão')
 }
 const fd=fs.openSync(file(j.id),j.off?'r+':'w')
 try{check(fs.fstatSync(fd).size>=j.off,409);fs.ftruncateSync(fd,j.off)
 check(fs.writeSync(fd,raw,0,len,j.off)===len,500);fs.fsyncSync(fd)}finally{fs.closeSync(fd)}
 run('UPDATE jobs SET off=off+?,updated=? WHERE id=?',len,now(),j.id)
 }else check(u==='/status',404)
 const fresh=job(j.id)
 if(fresh.off===fresh.size&&fresh.state==='recebendo')await finish(fresh)
 const current=job(j.id)
 return send({off:current.off,size:current.size,expired:current.state==='expirado',state:current.state,name:current.name,note:current.note,album:link.album||'',shareUrl:effectiveShareUrl(link),albumShareUrl:effectiveShareUrl(link),albumState:albumStateFor(link)})
 }catch(e){if(!e.status&&!(e instanceof SyntaxError))console.error(e.code||e.name)
 send({error:e.status?e.message:'Falha ao processar solicitação'},e.status||(e instanceof SyntaxError?400:500))}
 })
 server.maxConnections=16
 server.listen(port,'127.0.0.1',()=>console.log(privatePort?'Painel':'Portal','http://127.0.0.1:'+port))
}
serve(false,front);serve(true,admin)
