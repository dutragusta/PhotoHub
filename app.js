const $=id=>document.getElementById(id), admin=document.documentElement.dataset.mode==='admin'
const link=location.hash.slice(1), sleep=ms=>new Promise(r=>setTimeout(r,ms))
let key=sessionStorage.keyPH||'',page=0
function el(tag,text,cls=''){
 const node=document.createElement(tag);node.textContent=text;node.className=cls;return node
}
function error(e){const l=$('loading');if(l)l.hidden=true;$('error').textContent=e.message||String(e)}
async function api(url,data={},id='',off=0,signal){
 const timeout=AbortSignal.timeout?AbortSignal.timeout(120000):undefined
 const combined=signal&&timeout&&AbortSignal.any?AbortSignal.any([signal,timeout]):signal||timeout
 const res=await fetch('/'+url,{method:'POST',headers:{'X-PH':'1','X-Link':link,'X-Id':id,'X-Offset':String(off),Authorization:key},body:data instanceof Blob?data:JSON.stringify(data),signal:combined})
 if(res.status===401&&admin){$('panel').hidden=true;$('login').hidden=false;sessionStorage.removeItem('keyPH');key=''}
 const result=await res.json()
 if(!res.ok)throw Object.assign(Error(result.error),{status:res.status})
 return result
}
function button(label,action){
 const b=el('button',label,'soft')
 b.onclick=async()=>{b.disabled=true;try{await action()}catch(e){error(e)}finally{b.disabled=false}}
 return b
}
function row(parent,title,desc){
 const r=el('div','','row'),d=el('div',title)
 d.append(el('em',desc));r.append(d);$(parent).append(r);return r
}
const fmtBytes=n=>n>=2**30?(n/2**30).toFixed(2)+' GiB':(n/2**20).toFixed(2)+' MiB'
let linkMenuOpen=false
// Menu de ações do link (•••), igual ao app: a lista fica compacta e
// as ações (copiar, editar, revogar…) moram no menu da direita.
function linkMenu(actions){
 const wrap=el('div','','link-actions')
 const menu=el('div','','link-menu');menu.hidden=true
 const toggle=el('button','•••','soft link-menu-toggle')
 toggle.title='Opções do link';toggle.setAttribute('aria-label','Opções do link')
 toggle.onclick=()=>{
  const open=menu.hidden
  if(typeof document.querySelectorAll==='function')
   for(const m of document.querySelectorAll('.link-menu'))m.hidden=true
  menu.hidden=!open;linkMenuOpen=open
 }
 for(const action of actions){
  if(!action)continue
  const original=action.onclick
  action.onclick=event=>{menu.hidden=true;linkMenuOpen=false;if(original)original(event)}
  menu.append(action)
 }
 wrap.append(toggle,menu);return wrap
}
let editingId=null
function startEdit(l){
 editingId=l.id
 $('title').value=l.title||'';$('albumName').value=l.album||''
 $('shareUrl').value=l.share_url||'';$('days').value=''
 $('gb').value=Math.max(1,Math.round((l.cap||0)/2**30))
 $('createButton').textContent='Salvar alterações'
 $('cancelEdit').hidden=false
 $('error').textContent='Editando "'+l.title+'": o endereço do link não muda. Dias vazio mantém a validade atual.'
 $('create').scrollIntoView({behavior:'smooth'})
}
function stopEdit(){
 editingId=null;$('create').reset();$('days').value=7;$('gb').value=5
 $('createButton').textContent='Criar link';$('cancelEdit').hidden=true
}
async function dashboard(url='dashboard',args={}){
 const d=await api(url,{...args,page})
 if(d.notice)$('error').textContent=d.notice
 $('login').hidden=true;$('panel').hidden=false
 $('service').textContent=(d.enabled?'CLI habilitado':'Backup pausado · confira o CLI e PH_BACKUP')+(d.base.startsWith('http:')?' · Links válidos apenas neste aparelho':'')
 for(const id of ['stats','links','closedLinks','jobs'])$(id).replaceChildren()
 for(const c of d.counts){const box=el('div',c.state);box.append(el('b',c.n));$('stats').append(box)}
 for(const l of d.links){
 const active=l.active&&l.expires*1000>Date.now()
 const hist=l.history||{}
 const summary=(l.album?'Álbum: '+l.album:'Sem álbum (biblioteca)')
  +(publicShareUrl(l.share_url)?' · link público do álbum salvo':validShareUrl(l.share_url)?' · URL privada do álbum salva (convidado não vê)':'')
  +(l.album?(l.album_state==='ready'?' · álbum pronto e compartilhado':l.album_state==='unshared'?' · álbum criado, falta colar o link público':l.album_state==='error'?' · ⚠️ álbum não criado ainda':' · criando álbum…'):'')
  +' · '+(l.files||0)+' arquivo(s) · '+(hist.confirmedFiles||0)+' confirmado(s)'
  +' · '+(hist.devices||0)+' aparelho(s) · '+fmtBytes(l.used||0)+' de '+(l.cap/2**30)+' GiB'
  +(hist.savedBytes&&hist.savedBytes!==(l.used||0)?' · '+fmtBytes(hist.savedBytes)+' salvos':'')
  +' · '+(active?'até '+new Date(l.expires*1000).toLocaleString('pt-BR'):'Encerrado')
  +(hist.lastAt?' · último envio '+new Date(hist.lastAt*1000).toLocaleString('pt-BR'):'')
 const r=row(active?'links':'closedLinks',l.title,summary)
 const copy=button('Copiar link',async()=>{
 const value=d.base+'/#'+l.id
 try{await navigator.clipboard.writeText(value);$('error').textContent='Link copiado'}catch{prompt('Copie o link',value)}
 })
 const albumAction=l.album?(validShareUrl(l.album_url)
  ?shareAnchor(validShareUrl(l.album_url),'Abrir álbum no Google Fotos (para compartilhar)','soft share-link')
  :button(l.album_state==='error'?'Tentar criar álbum de novo':'Álbum sendo criado…',async()=>{$('error').textContent=l.album_state==='error'
   ?'O álbum "'+l.album+'" ainda não foi criado: '+(l.album_error||'falha na criação')+' Ele é tentado de novo ao listar, e também nasce no primeiro envio. O link continua válido.'
   :'Criando o álbum "'+l.album+'" no Google Fotos… em alguns segundos dá para abrir e compartilhar. Depois, cole o link photos.app.goo.gl em "Colar link de compartilhamento" para o botão aparecer no convite.'}))
  :null
 const pasteAction=l.album?button('Colar link de compartilhamento',async()=>{
  const value=prompt('1. Abra o álbum "'+l.album+'" no Google Fotos (menu do link → "Abrir álbum no Google Fotos (para compartilhar)").\n2. Toque em Compartilhar e crie o link.\n3. Colaborações, comentários/reações e localização podem ficar ligados. O envio recomendado é por esta página do PhotoHub, sem consumir a cota da pessoa.\n4. Copie o link photos.app.goo.gl e cole aqui:',publicShareUrl(l.share_url))
  if(value===null)return
  const pasteError=pasteShareUrlError(value)
  if(pasteError){$('error').textContent=pasteError+' Nada foi salvo.';return}
  await dashboard('edit',{id:l.id,title:l.title,album:l.album,shareUrl:value.trim(),days:null,gb:Math.max(1,Math.round((l.cap||0)/2**30))})
 }):null
 const sharedAction=publicShareUrl(l.share_url)
  ?shareAnchor(publicShareUrl(l.share_url),'Ver álbum (link público)','soft share-link'):null
 if(active)r.append(linkMenu([copy,button('Editar',async()=>startEdit(l)),albumAction,pasteAction,sharedAction,
 button('Revogar',()=>confirm('Encerrar os envios deste link? Ele vai para Links encerrados.')&&dashboard('revoke',{id:l.id}))]))
 else r.append(linkMenu([copy,button('Reativar',()=>dashboard('reactivate',{id:l.id})),
 button('Editar',async()=>startEdit(l)),albumAction,pasteAction,sharedAction,
 button('Excluir',()=>confirm('Excluir este link definitivamente? Os arquivos já recebidos não são apagados.')&&dashboard('delete-link',{id:l.id}))]))
 }
 if(!$('links').children.length)$('links').append(el('p','Nenhum link ativo.'))
 if(!$('closedLinks').children.length)$('closedLinks').append(el('p','Nenhum link encerrado.'))
 // Recebimentos agrupados por dispositivo: nome fixo do navegador +
 // apelido editável ao lado.
 const nicknames=new Map((d.devices||[]).map(x=>[x.id,x.nickname||'']))
 const groups=new Map()
 for(const j of d.jobs){
 const gid=j.device_id||'desconhecido'
 if(!groups.has(gid))groups.set(gid,{name:j.device_name||'Dispositivo desconhecido',jobs:[]})
 groups.get(gid).jobs.push(j)
 }
 for(const [gid,g] of groups){
 const head=el('div','','row'),label=el('div',(nicknames.get(gid)?nicknames.get(gid)+' · ':'')+g.name)
 label.append(el('em',g.jobs.length+' arquivo(s) nesta página'));head.append(label)
 if(gid!=='desconhecido')head.append(button('Apelido',async()=>{
 const value=prompt('Apelido para '+g.name,nicknames.get(gid)||'')
 if(value!==null)await dashboard('device-nickname',{id:gid,nickname:value})
 }))
 $('jobs').append(head)
 for(const j of g.jobs){
 const r=row('jobs',j.name,(d.links.find(l=>l.id===j.link)?.title||'')+' · '+fmtBytes(j.size)+' · '+j.state+' · tentativas '+j.tries+' '+(j.note==='limpo'?'':j.note))
 const bar=el('progress','');bar.max=100
 bar.value=j.state==='recebendo'&&j.size?Math.floor((j.off||0)/j.size*100):100
 r.firstChild.append(bar)
 if(j.state==='revisar')r.append(button('Confirmar backup',()=>confirm('Você conferiu '+j.name+' na conta correta do Google Fotos? A cópia local será apagada.')&&dashboard('confirm',{id:j.id})))
 if(['revisar','falha'].includes(j.state))r.append(button('Reenviar',()=>dashboard('retry',{id:j.id})))
 }
 }
 $('prev').disabled=!page;$('next').disabled=d.jobs.length<200
}
// ---------- portal do convidado ----------
// Identidade do dispositivo: ID persistente + rótulo fixo derivado do
// navegador (o nome real do aparelho não é acessível pela web). O dono do
// PhotoHub pode dar um apelido no painel; o rótulo em si não é editável.
function deviceInfo(){
 let id=null
 try{id=localStorage.getItem('ph-device-id')}catch{}
 if(!id){
 id=(globalThis.crypto?.randomUUID?crypto.randomUUID():'dev-'+Date.now().toString(36)+'-'+Math.random().toString(36).slice(2,12)).replace(/[^A-Za-z0-9_-]/g,'')
 try{localStorage.setItem('ph-device-id',id)}catch{}
 }
 const ua=globalThis.navigator?.userAgent||''
 let platform='Dispositivo'
 if(/iPhone/.test(ua))platform='iPhone'
 else if(/iPad/.test(ua))platform='iPad'
 else if(/Android/.test(ua)){
 const model=(ua.match(/Android [^;]*;\s*(.+?)(?:\s+Build\/[^)]*)?\)\s+AppleWebKit/)||[])[1]
 platform=model&&!/^K$/.test(model.trim())?'Android '+model.trim():'Android'
 }
 else if(/Windows/.test(ua))platform='Windows'
 else if(/Macintosh|Mac OS/.test(ua))platform='Mac'
 else if(/Linux/.test(ua))platform='Linux'
 let browser=''
 if(/SamsungBrowser/.test(ua))browser='Samsung Internet'
 else if(/Edg\//.test(ua))browser='Edge'
 else if(/Firefox\//.test(ua))browser='Firefox'
 else if(/CriOS|Chrome\//.test(ua))browser='Chrome'
 else if(/Safari\//.test(ua))browser='Safari'
 return {deviceId:id,deviceName:browser?platform+' · '+browser:platform}
}
// SHA-256 incremental em JS puro: crypto.subtle.digest não aceita partes
// e nem existe em HTTP na rede local. Lendo o arquivo em fatias, qualquer
// tamanho (até 4 GiB) é hasheado sem carregar tudo na memória, para o
// /check detectar duplicada antes de subir bytes. Custo honesto: hashear
// um arquivo grande leva tempo no aparelho (o card mostra o %).
const SHA256_K=[0x428a2f98,0x71374491,0xb5c0fbcf,0xe9b5dba5,0x3956c25b,0x59f111f1,0x923f82a4,0xab1c5ed5,0xd807aa98,0x12835b01,0x243185be,0x550c7dc3,0x72be5d74,0x80deb1fe,0x9bdc06a7,0xc19bf174,0xe49b69c1,0xefbe4786,0x0fc19dc6,0x240ca1cc,0x2de92c6f,0x4a7484aa,0x5cb0a9dc,0x76f988da,0x983e5152,0xa831c66d,0xb00327c8,0xbf597fc7,0xc6e00bf3,0xd5a79147,0x06ca6351,0x14292967,0x27b70a85,0x2e1b2138,0x4d2c6dfc,0x53380d13,0x650a7354,0x766a0abb,0x81c2c92e,0x92722c85,0xa2bfe8a1,0xa81a664b,0xc24b8b70,0xc76c51a3,0xd192e819,0xd6990624,0xf40e3585,0x106aa070,0x19a4c116,0x1e376c08,0x2748774c,0x34b0bcb5,0x391c0cb3,0x4ed8aa4a,0x5b9cca4f,0x682e6ff3,0x748f82ee,0x78a5636f,0x84c87814,0x8cc70208,0x90befffa,0xa4506ceb,0xbef9a3f7,0xc67178f2]
function createSha256(){
 let h=[0x6a09e667,0xbb67ae85,0x3c6ef372,0xa54ff53a,0x510e527f,0x9b05688c,0x1f83d9ab,0x5be0cd19]
 let pending=new Uint8Array(0),total=0
 const w=new Int32Array(64)
 function block(bytes,off){
 for(let i=0;i<16;i++)w[i]=(bytes[off+i*4]<<24)|(bytes[off+i*4+1]<<16)|(bytes[off+i*4+2]<<8)|bytes[off+i*4+3]
 for(let i=16;i<64;i++){
 const x=w[i-15],y=w[i-2]
 const s0=((x>>>7)|(x<<25))^((x>>>18)|(x<<14))^(x>>>3)
 const s1=((y>>>17)|(y<<15))^((y>>>19)|(y<<13))^(y>>>10)
 w[i]=(w[i-16]+s0+w[i-7]+s1)|0
 }
 let [a,b,c,d,e,f,g,hh]=h
 for(let i=0;i<64;i++){
 const S1=((e>>>6)|(e<<26))^((e>>>11)|(e<<21))^((e>>>25)|(e<<7))
 const ch=(e&f)^(~e&g)
 const t1=(hh+S1+ch+SHA256_K[i]+w[i])|0
 const S0=((a>>>2)|(a<<30))^((a>>>13)|(a<<19))^((a>>>22)|(a<<10))
 const maj=(a&b)^(a&c)^(b&c)
 const t2=(S0+maj)|0
 hh=g;g=f;f=e;e=(d+t1)|0;d=c;c=b;b=a;a=(t1+t2)|0
 }
 h=[(h[0]+a)|0,(h[1]+b)|0,(h[2]+c)|0,(h[3]+d)|0,(h[4]+e)|0,(h[5]+f)|0,(h[6]+g)|0,(h[7]+hh)|0]
 }
 return {
 update(bytes){
 total+=bytes.length
 let data=bytes
 if(pending.length){data=new Uint8Array(pending.length+bytes.length);data.set(pending);data.set(bytes,pending.length)}
 let off=0
 while(off+64<=data.length){block(data,off);off+=64}
 pending=data.slice(off)
 },
 digestHex(){
 const padLen=pending.length<56?56-pending.length:120-pending.length
 const final=new Uint8Array(pending.length+padLen+8)
 final.set(pending);final[pending.length]=0x80
 const view=new DataView(final.buffer)
 view.setUint32(final.length-8,Math.floor(total*8/2**32))
 view.setUint32(final.length-4,(total<<3)>>>0)
 for(let off=0;off<final.length;off+=64)block(final,off)
 return h.map(x=>(x>>>0).toString(16).padStart(8,'0')).join('')
 }}
}
async function hashFileSha256(file,sliceBytes=4*1024*1024,onProgress,isCancelled){
 const hasher=createSha256()
 for(let off=0;off<file.size;off+=sliceBytes){
 if(isCancelled&&isCancelled())throw Object.assign(Error('Cancelado'),{cancelled:true})
 const end=Math.min(file.size,off+sliceBytes)
 hasher.update(new Uint8Array(await file.slice(off,end).arrayBuffer()))
 if(onProgress)onProgress(end,file.size)
 }
 return hasher.digestHex()
}
// Uploads persistem após atualizar a página: guardamos id/nome/tamanho por
// link e recriamos os cards consultando /status.
const uploadsKey='ph-uploads:'+link
const THUMB_MAX_CHARS=60000
function validThumb(t){return typeof t==='string'&&t.length<=THUMB_MAX_CHARS&&/^data:image\/(jpeg|png|webp);base64,[A-Za-z0-9+/=]+$/.test(t)}
function savedUploads(){
 try{
 const list=JSON.parse(localStorage.getItem(uploadsKey)||'[]')
 const cutoff=Date.now()-30*86400000
 if(!Array.isArray(list))return[]
 return list.filter(x=>x&&x.id&&x.ts>cutoff).map(x=>validThumb(x.thumb)?x:{...x,thumb:undefined})
 }catch{return[]}
}
function storeUploads(list){
 // Miniaturas ocupam espaço: se estourar a quota do localStorage, remove as
 // miniaturas mais antigas (depois todas) e tenta de novo. Nunca quebra o
 // upload por causa da miniatura.
 let attempt=list
 for(;;){
 try{localStorage.setItem(uploadsKey,JSON.stringify(attempt));return}catch{}
 const idx=attempt.findIndex(x=>x.thumb)
 if(idx<0)return
 attempt=attempt.map((x,i)=>i===idx?{...x,thumb:undefined}:x)
 }
}
function rememberUpload(entry){
 const previous=savedUploads().find(x=>x.id===entry.id)
 const list=savedUploads().filter(x=>x.id!==entry.id)
 list.push({thumb:previous?.thumb,...entry,thumb:entry.thumb||previous?.thumb});storeUploads(list)
}
function updateUploadThumb(id,thumb){
 if(!id||!validThumb(thumb))return
 const list=savedUploads()
 const entry=list.find(x=>x.id===id)
 if(entry&&entry.thumb!==thumb){entry.thumb=thumb;storeUploads(list)}
}
function forgetUpload(id){storeUploads(savedUploads().filter(x=>x.id!==id))}
const cards=new Map()

const sessionCards=new Set()
let portalShareUrl='',portalAlbum='',portalAlbumState='',completionGuideOpen=false
// Link do álbum na página da pessoa: SOMENTE link público de
// compartilhamento (photos.app.goo.gl/<algo> ou
// photos.google.com/share/<algo>?key=...). A URL privada
// /album/AF1Qip... só abre para o dono logado e dá 404 para o
// convidado (bug de 31/12/2026) — ela é filtrada aqui também, mesmo
// se um servidor antigo a mandar. O PhotoHub compartilha o álbum
// automaticamente (Colaborações ligado aceito pelo Gustavo em
// 31/12/2026); colar o link público é só reserva.
function validShareUrl(value){
 if(typeof value!=='string')return ''
 const url=value.trim()
 if(!url||url.length>500||/\s/.test(url))return ''
 if(typeof URL==='function'){
 try{const parsed=new URL(url);return parsed.protocol==='https:'&&parsed.hostname?url:''}catch{return ''}
 }
 return /^https:\/\/[A-Za-z0-9.-]+(?::\d+)?(?:[/?#]\S*)?$/.test(url)?url:''
}
// '' se não for link público; o próprio link (trim) se for.
// Parse manual (sem depender do construtor URL, igual ao
// validShareUrl): host, caminho e query por regex.
function parseShareUrl(value){
 const url=validShareUrl(value)
 if(!url)return null
 const m=url.match(/^https:\/\/([^/?#@]+)(\/[^?#]*)?(?:\?([^#]*))?(?:#.*)?$/)
 if(!m)return null
 return {url,host:m[1].toLowerCase(),path:m[2]||'',query:m[3]||''}
}
function publicShareUrl(value){
 const parsed=parseShareUrl(value)
 if(!parsed)return ''
 if(parsed.host==='photos.app.goo.gl')
  return parsed.path.length>1&&!parsed.path.slice(1).includes('/')?parsed.url:''
 if(parsed.host==='photos.google.com'){
  const rest=parsed.path.replace(/^\/u\/\d+(?=\/|$)/,'')
  const key=(parsed.query.split('&').find(q=>q.startsWith('key='))||'').slice(4)
  return rest.startsWith('/share/')&&rest.length>7&&!rest.slice(7).includes('/')
   &&key?parsed.url:''
 }
 return ''
}
function isPrivateAlbumUrl(value){
 const parsed=parseShareUrl(value)
 if(!parsed||parsed.host!=='photos.google.com')return false
 const rest=parsed.path.replace(/^\/u\/\d+(?=\/|$)/,'')
 return rest.startsWith('/album/')&&rest.length>7&&!rest.slice(7).includes('/')
}
// Validação do "Colar link de compartilhamento": null = aceito.
function pasteShareUrlError(value){
 const url=typeof value==='string'?value.trim():''
 if(!url)return 'Cole o link de compartilhamento do álbum (photos.app.goo.gl/…).'
 if(publicShareUrl(url))return null
 if(isPrivateAlbumUrl(url))
  return 'Esse é o endereço privado do álbum (photos.google.com/album/…): ele só abre para você logado e dá erro para o convidado. No Google Fotos, abra o álbum → Compartilhar → criar link, copie o link photos.app.goo.gl e cole aqui.'
 return 'Esse link não parece um link público de compartilhamento do Google Fotos. Copie o link photos.app.goo.gl gerado em Compartilhar no álbum e cole aqui.'
}
function shareAnchor(url,label='Ver suas fotos no Google Fotos',cls='btn share-link'){
 const a=el('a',label,cls);a.href=url;a.target='_blank';a.rel='noopener';return a
}
// Botão do álbum na abertura do convite: só com link público.
// Sem ele (unshared/pending/error): texto discreto, sem botão que
// dá 404 e sem bloquear o envio — enviar é por esta página, sem
// consumir a cota da pessoa; o álbum é só para ver.
function renderAlbumAction(){
 const box=$('albumAction');if(!box||!box.replaceChildren)return
 box.replaceChildren()
 const share=publicShareUrl(portalShareUrl)
 if(share){
  box.append(shareAnchor(share,'Ver álbum no Google Fotos'))
  box.append(el('small','Envie por esta página, sem consumir sua cota.'))
  return
 }
 if(!portalAlbum)return
 if(portalAlbumState==='unshared'||portalAlbumState==='ready')
  box.append(el('small','O álbum "'+portalAlbum+'" já existe. Envie por esta página, sem consumir sua cota. O link para ver as fotos aparece aqui quando o responsável compartilhar o álbum.'))
 else if(portalAlbumState==='pending'||portalAlbumState==='error')
  box.append(el('small','Envie por esta página, sem consumir sua cota. O link para ver o álbum aparece aqui quando ele for criado e compartilhado pelo responsável.'))
}
function finalKind(st){
 if(['confirmado','cópia','duplicado'].includes(st.state))return 'done'
 if(['falha','revisar','expirado'].includes(st.state))return 'problem'
 return null
}
function completionSummary(list){
 const active=list.filter(c=>c&&!c.cancelled)
 const confirmed=active.filter(c=>c.done)
 const problems=active.filter(c=>!c.done&&c.problem).length
 return {total:active.length,confirmed:confirmed.length,problems,
 pending:active.length-confirmed.length-problems,
 confirmedBytes:confirmed.reduce((sum,c)=>sum+(Number(c.size)||0),0),
 allDone:active.length>0&&confirmed.length===active.length}
}
function deleteGuide(ua=''){
 if(/iPhone|iPad|iPod/.test(ua))return {system:'iOS',steps:[
 'Abra o app Fotos e toque em Selecionar.',
 'Marque os arquivos da lista abaixo e toque na lixeira.',
 'Confirme em Apagar. Para liberar o espaço já, esvazie também Álbuns → Apagados recentemente.']}
 if(/Android/.test(ua))return {system:'Android',steps:[
 'Abra a Galeria ou o Google Fotos.',
 'Selecione os arquivos da lista abaixo (toque e segure no primeiro).',
 'Toque na lixeira/Excluir e confirme. No Google Fotos, esvazie também a Lixeira para liberar o espaço já.']}
 return {system:'seu aparelho',steps:[
 'Abra o app de fotos/galeria do aparelho.',
 'Selecione os arquivos da lista abaixo.',
 'Apague pela lixeira/Excluir e confirme; esvazie a lixeira do app se quiser liberar o espaço já.']}
}
// Velocidade por janela móvel dos chunks confirmados pelo servidor.
function createSpeedTracker(windowMs=10000){
 const samples=[]
 return {
 sample(bytes,now=Date.now()){
 samples.push({bytes,now})
 while(samples.length>2&&now-samples[0].now>windowMs)samples.shift()
 },
 rate(){
 if(samples.length<2)return 0
 const first=samples[0],last=samples[samples.length-1]
 const dt=(last.now-first.now)/1000
 return dt>0&&last.bytes>first.bytes?(last.bytes-first.bytes)/dt:0
 }}
}
function fmtSpeed(rate){
 if(!(rate>0)||!Number.isFinite(rate))return ''
 if(rate>=1e6)return (rate/1e6).toFixed(1).replace('.',',')+' MB/s'
 return Math.max(1,Math.round(rate/1e3))+' KB/s'
}
function fmtEta(seconds){
 if(!(seconds>0)||!Number.isFinite(seconds))return ''
 if(seconds<60)return 'faltam ~'+Math.max(1,Math.ceil(seconds))+' s'
 const totalMin=Math.max(1,Math.round(seconds/60))
 if(totalMin<60)return 'faltam ~'+totalMin+' min'
 const h=Math.floor(totalMin/60),m=totalMin%60
 return 'faltam ~'+h+' h'+(m?' '+m+' min':'')
}
function formatUploadStatus(off,size,rate){
 let text='Enviando · '+(size?Math.floor(off/size*100):0)+'%'
 const speed=fmtSpeed(rate)
 if(speed)text+=' · '+speed
 if(rate>0&&size>off){const eta=fmtEta((size-off)/rate);if(eta)text+=' · '+eta}
 return text
}
function renderSessionSpeed(){
 const box=$('sessionSpeed');if(!box)return
 const total=[...sessionCards].reduce((sum,c)=>sum+(!c.done&&!c.cancelled&&c.rate>0?c.rate:0),0)
 const speed=fmtSpeed(total)
 box.hidden=!speed
 box.textContent=speed?'Velocidade total da sessão: '+speed:''
}
function updateCompletion(){
 if(admin)return
 const box=$('completion');if(!box||!box.replaceChildren)return
 const list=[...sessionCards],s=completionSummary(list)
 if(!s.confirmed&&!s.problems){box.hidden=true;box.replaceChildren();completionGuideOpen=false;return}
 box.hidden=false;box.className='completion '+(s.allDone?'done':'partial');box.replaceChildren()
 box.append(el('h2',s.allDone?'Tudo salvo no Google Fotos ✅':s.problems?'Nem tudo foi confirmado ainda':s.confirmed+' de '+s.total+' arquivo(s) já salvo(s)'))
 let summary=s.confirmed+' arquivo(s) confirmado(s) · '+fmtBytes(s.confirmedBytes)
 if(s.allDone)summary+=' · você pode liberar '+fmtBytes(s.confirmedBytes)+' no aparelho'
 box.append(el('p',summary))
 if(s.pending)box.append(el('p',s.pending+' arquivo(s) ainda enviando ou salvando…'))
 if(s.problems)box.append(el('p','⚠️ '+s.problems+' arquivo(s) ainda não confirmado(s) — não apague esses do celular ainda.'))
 const share=publicShareUrl(portalShareUrl)
 if(s.confirmed&&share)box.append(shareAnchor(share))
 if(s.confirmed){
 const guide=el('div','','delete-guide');guide.hidden=!completionGuideOpen
 const info=deleteGuide(globalThis.navigator?.userAgent||'')
 guide.append(el('p','O navegador não consegue apagar os arquivos do aparelho sozinho. Para liberar espaço, apague manualmente ('+info.system+'):'))
 const steps=el('ol','')
 for(const step of info.steps)steps.append(el('li',step))
 guide.append(steps)
 const thumbs=el('div','','delete-list')
 for(const card of list.filter(c=>c.done&&!c.cancelled)){
 const item=el('div','','delete-item'),src=card.thumbData||card.objectUrl
 if(src){const img=el('img','','');img.alt='';img.src=src;item.append(img)}
 item.append(el('span',card.name));thumbs.append(item)
 }
 guide.append(thumbs)
 guide.append(button('Já apaguei',()=>{
 for(const card of [...sessionCards].filter(c=>c.done&&!c.cancelled)){
 if(card.id){forgetUpload(card.id);cards.delete(card.id)}
 sessionCards.delete(card);releaseCard(card);if(card.row.remove)card.row.remove()
 }
 completionGuideOpen=false;updateCompletion()
 }))
 box.append(button('Apagar do aparelho',()=>{completionGuideOpen=!completionGuideOpen;guide.hidden=!completionGuideOpen}),guide)
 }
}
// ---------- miniaturas dos cards ----------
// Imagem exibível usa URL.createObjectURL do arquivo local (nada extra vai
// ao servidor); vídeo mostra um frame; RAW/DNG/HEIC sem suporte e qualquer
// erro de renderização caem para um ícone com o tipo do arquivo. Uma
// miniatura pequena em canvas (~160px, JPEG com teto de tamanho) fica no
// registro local do upload para o card restaurado após atualizar a página
// continuar com imagem.
const THUMB_IMAGE_EXT=new Set(['jpg','jpeg','png','webp','gif','avif','bmp','ico','heic','heif'])
const THUMB_VIDEO_EXT=new Set(['mp4','mov','m4v','webm','3gp','3g2','mkv','avi','mpg','mpeg','wmv','mts','m2ts','ts'])
function fileExt(name){return (String(name).split('.').pop()||'').toLowerCase()}
function thumbIcon(card,label){
 if(card.objectUrl){try{globalThis.URL?.revokeObjectURL(card.objectUrl)}catch{}card.objectUrl=null}
 card.thumb.replaceChildren(el('span',label))
}
function captureThumb(card,source,width,height){
 try{
 if(!width||!height)return
 for(const [side,quality] of [[160,.72],[112,.62],[80,.55]]){
 const canvas=document.createElement('canvas')
 canvas.width=canvas.height=side
 const scale=Math.max(side/width,side/height)
 const w=width*scale,h=height*scale
 const ctx=canvas.getContext('2d')
 if(!ctx)return
 ctx.drawImage(source,(side-w)/2,(side-h)/2,w,h)
 const data=canvas.toDataURL('image/jpeg',quality)
 if(validThumb(data)){
 card.thumbData=data
 if(card.id)updateUploadThumb(card.id,data)
 return
 }
 }
 }catch{}
}
function attachThumb(card,file,savedThumb){
 if(savedThumb&&validThumb(savedThumb)){
 const img=el('img','','');img.alt='';img.src=savedThumb
 card.thumbData=savedThumb;card.thumb.replaceChildren(img);return
 }
 if(!file)return
 const ext=fileExt(file.name||card.name),type=file.type||''
 const isImage=THUMB_IMAGE_EXT.has(ext)||type.startsWith('image/')
 const isVideo=!isImage&&(THUMB_VIDEO_EXT.has(ext)||type.startsWith('video/'))
 if(!isImage&&!isVideo){thumbIcon(card,(ext||'arquivo').toUpperCase().slice(0,5));return}
 if(!globalThis.URL?.createObjectURL){thumbIcon(card,isVideo?'▶':'IMG');return}
 try{card.objectUrl=URL.createObjectURL(file)}catch{thumbIcon(card,isVideo?'▶':'IMG');return}
 if(isImage){
 const img=el('img','','');img.alt=''
 img.onload=()=>captureThumb(card,img,img.naturalWidth,img.naturalHeight)
 img.onerror=()=>thumbIcon(card,(ext||'img').toUpperCase().slice(0,5))
 img.src=card.objectUrl
 card.thumb.replaceChildren(img)
 }else{
 const video=el('video','','')
 video.muted=true;video.playsInline=true;video.preload='metadata'
 video.onloadeddata=()=>{
 const target=Math.min(.1,(video.duration||0)/2)
 if(target>0){try{video.currentTime=target;return}catch{}}
 captureThumb(card,video,video.videoWidth,video.videoHeight)
 }
 video.onseeked=()=>captureThumb(card,video,video.videoWidth,video.videoHeight)
 video.onerror=()=>thumbIcon(card,'▶')
 video.src=card.objectUrl
 card.thumb.replaceChildren(video)
 }
}
function releaseCard(card){
 if(card?.objectUrl){try{globalThis.URL?.revokeObjectURL(card.objectUrl)}catch{}card.objectUrl=null}
}
function uploadCard(name,size,file,savedThumb){
 const r=row('uploads',name,'Preparando…'),status=r.querySelector('em'),bar=el('progress','')
 r.className='row upload-row'
 bar.max=size||1;bar.value=0;r.firstChild.append(bar)
 const thumb=el('div','','thumb');thumb.setAttribute?.('aria-hidden','true')
 thumb.append(el('span','…'))
 if(r.insertBefore)r.insertBefore(thumb,r.firstChild);else r.prepend?.(thumb)
 const card={row:r,status,bar,thumb,name,size:size||0,done:false,problem:false,rate:0,cancel:null,id:null,cancelled:false,controller:null,objectUrl:null,thumbData:null}
 attachThumb(card,file,savedThumb)
 const cancel=button('Cancelar',()=>cancelUpload(card))
 card.cancel=cancel;r.append(cancel)
 sessionCards.add(card);updateCompletion()
 return card
}
async function cancelUpload(card){
 card.cancelled=true;card.rate=0;renderSessionSpeed();refreshWakeLock()
 if(card.controller)card.controller.abort()
 if(!card.id){card.status.textContent='Cancelado';card.cancel.hidden=true;updateCompletion();return}
 try{
 await api('cancel',{},card.id)
 forgetUpload(card.id)
 card.status.textContent='Cancelado — o arquivo não foi salvo.'
 card.bar.value=0;card.cancel.hidden=true;updateCompletion()
 }catch(e){
 if(e.status===409){card.cancelled=false;card.status.textContent=e.message;card.cancel.hidden=true;confirmSaved(card)}
 else card.status.textContent='Não consegui cancelar agora ('+e.message+'). Tente de novo.'
 }
}
function finalMessage(st){
 if(st.state==='confirmado'){
 if(st.note==='já estava no Google Fotos')return '✅ Já estava salvo — pode apagar do celular'
 return st.album?'✅ Salvo no álbum '+st.album+' — pode apagar do celular':'✅ Salvo no Google Fotos — pode apagar do celular'
 }
 if(st.state==='cópia'||st.state==='duplicado')return '✅ Já estava salvo — pode apagar do celular'
 if(st.state==='falha'||st.state==='revisar'||st.state==='expirado')return '⚠️ Ainda não confirmado no Google Fotos — não apague do celular ainda.'
 return null
}
async function confirmSaved(card){
 const deadline=Date.now()+30*60*1000
 while(Date.now()<deadline&&!card.cancelled){
 let st
 try{st=await api('status',{},card.id)}catch(e){
 if(e.status===404){forgetUpload(card.id);card.problem=true;card.status.textContent='Este envio não existe mais no PhotoHub.';card.cancel.hidden=true;updateCompletion();return}
 if(e.status===403){card.problem=true;card.status.textContent='O link expirou antes da confirmação — não apague ainda e fale com quem criou o link.';card.cancel.hidden=true;updateCompletion();return}
 await sleep(3000);continue
 }
 if(st.size)card.size=st.size
 const stShare=st.albumShareUrl||st.shareUrl
 if(stShare&&stShare!==portalShareUrl){portalShareUrl=stShare;renderAlbumAction();updateCompletion()}
 if(st.albumState&&st.albumState!==portalAlbumState){portalAlbumState=st.albumState;renderAlbumAction()}
 const done=finalMessage(st)
 if(done){
 card.done=finalKind(st)==='done';card.problem=!card.done
 card.status.textContent=done;card.bar.value=card.bar.max;card.cancel.hidden=true;updateCompletion();return
 }
 if(st.state==='recebendo'){
 card.bar.value=st.off||0
 card.status.textContent='Envio interrompido — selecione o mesmo arquivo para retomar, ou cancele.'
 }else{
 card.bar.value=card.bar.max
 card.status.textContent='Recebido pelo PhotoHub · salvando no Google Fotos…'
 }
 await sleep(3000)
 }
 if(!card.cancelled){card.problem=true;card.status.textContent='Ainda salvando… não apague do celular até confirmar com quem criou o link.';updateCompletion()}
}
async function upload(f,chunk,card){
 card=card||uploadCard(f.name,f.size,f)
 if(!card.objectUrl&&!card.thumbData)attachThumb(card,f)
 card.bar.max=f.size;card.size=f.size;card.done=false;card.problem=false;updateCompletion()
 const {status,bar}=card
 try{
 const cache=JSON.stringify([link,f.name,f.size,f.lastModified])
 let {id,hashes=[]}=JSON.parse(localStorage.getItem(cache)||'{}'),off=0
 const signature=async start=>{
 const bytes=new Uint8Array(await f.slice(start,start+chunk).arrayBuffer())
 // crypto.subtle só existe em contexto seguro (HTTPS/localhost); no portal
 // aberto por HTTP na rede local ele é undefined. Nesse caso usa cyrb53
 // duplo (Math.imul, rápido em chunks de 2 MiB) só para conferir a retomada.
 if(globalThis.crypto?.subtle)return Array.from(new Uint8Array(await crypto.subtle.digest('SHA-256',bytes))).join('.')
 let h1=0xdeadbeef^bytes.length,h2=0x41c6ce57^bytes.length
 for(let i=0;i<bytes.length;i++){h1=Math.imul(h1^bytes[i],2654435761);h2=Math.imul(h2^bytes[i],1597334677)}
 h1=Math.imul(h1^(h1>>>16),2246822507)^Math.imul(h2^(h2>>>13),3266489909)
 h2=Math.imul(h2^(h2>>>16),2246822507)^Math.imul(h1^(h1>>>13),3266489909)
 return (h2>>>0)+'.'+(h1>>>0)
 }
 if(card.cancelled)throw Object.assign(Error('Cancelado'),{cancelled:true})
 if(id){
 card.id=id
 const state=await api('status',{},id)
 if(state.expired||finalMessage(state))id=null
 else {
 off=state.off
 for(let pos=0;pos<off;pos+=chunk){
 if(hashes[pos/chunk]!==await signature(pos)){id=null;off=0;hashes=[];break}
 }
 }
 }
 if(!id){
 // Duplicada sem subir bytes: hasheia em fatias e pergunta ao /check.
 // Se o hash ou o /check falharem, segue o fluxo normal de upload.
 status.textContent='Verificando…'
 let duplicate=null
 try{
 const hash=await hashFileSha256(f,4*1024*1024,(done,total)=>{
 if(!card.cancelled)status.textContent='Verificando… '+(total?Math.floor(done/total*100):100)+'%'
 },()=>card.cancelled)
 if(card.cancelled)throw Object.assign(Error('Cancelado'),{cancelled:true})
 const checked=await api('check',{name:f.name,size:f.size,hash,...deviceInfo()})
 if(checked&&checked.duplicate&&checked.id)duplicate=checked
 }catch(e){
 if(e.cancelled||card.cancelled)throw Object.assign(Error('Cancelado'),{cancelled:true})
 }
 if(duplicate){
 card.id=duplicate.id
 const previous=cards.get(duplicate.id)
 if(previous&&previous!==card){sessionCards.delete(previous);releaseCard(previous);if(previous.row.remove)previous.row.remove()}
 cards.set(duplicate.id,card)
 rememberUpload({id:duplicate.id,name:f.name,size:f.size,ts:Date.now(),state:'confirmado',thumb:card.thumbData||undefined})
 if(duplicate.albumShareUrl||duplicate.shareUrl)portalShareUrl=duplicate.albumShareUrl||duplicate.shareUrl
 if(duplicate.albumState)portalAlbumState=duplicate.albumState
 renderAlbumAction()
 card.done=true;card.problem=false;card.rate=0;bar.value=f.size
 status.textContent='✅ Já estava salvo — pode apagar do celular'
 card.cancel.hidden=true;renderSessionSpeed();updateCompletion();return
 }
 id=(await api('start',{name:f.name,size:f.size,...deviceInfo()})).id
 card.id=id;localStorage.setItem(cache,JSON.stringify({id,hashes}))
 }
 const previous=cards.get(id);if(previous&&previous!==card){sessionCards.delete(previous);releaseCard(previous);if(previous.row.remove)previous.row.remove()}
 cards.set(id,card)
 rememberUpload({id,name:f.name,size:f.size,ts:Date.now(),thumb:card.thumbData||undefined})
 const tracker=createSpeedTracker();tracker.sample(off);card.rate=0
 let failures=0
 while(off<f.size){
 if(card.cancelled)throw Object.assign(Error('Cancelado'),{cancelled:true})
 status.textContent=formatUploadStatus(off,f.size,card.rate)
 try{
 hashes[off/chunk]=await signature(off)
 localStorage.setItem(cache,JSON.stringify({id,hashes}))
 card.controller=globalThis.AbortController?new AbortController():null
 off=(await api('part',f.slice(off,off+chunk),id,off,card.controller?.signal)).off
 failures=0
 }catch(e){
 if(card.cancelled)throw Object.assign(Error('Cancelado'),{cancelled:true})
 if(++failures>4||[403,415,400].includes(e.status))throw e
 status.textContent='Retomando…';await sleep(1000*2**failures)
 try{off=(await api('status',{},id)).off}catch{}
 }
 bar.value=off
 tracker.sample(off);card.rate=tracker.rate();renderSessionSpeed()
 if(off<f.size&&!card.cancelled)status.textContent=formatUploadStatus(off,f.size,card.rate)
 }
 card.rate=0;renderSessionSpeed()
 localStorage.removeItem(cache);bar.value=f.size;status.textContent='Recebido pelo PhotoHub · salvando no Google Fotos…'
 confirmSaved(card).catch(()=>{}) // não segura a vaga: próximo arquivo já sobe
 }catch(e){
 card.rate=0;renderSessionSpeed()
 if(e.cancelled||card.cancelled){status.textContent='Cancelado — o arquivo não foi salvo.';card.cancel.hidden=true;updateCompletion();return}
 card.problem=true;status.textContent=e.message;updateCompletion()
 card.row.append(button('Tentar novamente',()=>{sessionCards.delete(card);releaseCard(card);if(card.row.remove)card.row.remove();enqueue([f],chunk)}))
 }
}
// Até 3 arquivos subindo ao mesmo tempo (chunks sequenciais por arquivo);
// a confirmação no Google Fotos roda fora da fila e não segura vaga.
const pendingUploads=[]
let activeUploads=0
// Wake Lock: tenta manter a tela ligada enquanto houver upload na fila ou
// enviando (a confirmação no Google Fotos roda fora e não segura a tela).
// Nem todo navegador/contexto permite (ex.: HTTP na rede local, iOS antigo):
// falha em silêncio e o aviso na página continua valendo. Se o sistema
// soltar o lock (ex.: trocou de aba), reobtém ao voltar a ficar visível.
let wakeSentinel=null,wakeRequesting=false
const wakeWanted=()=>pendingUploads.some(p=>!p.card.cancelled)||activeUploads>0
async function refreshWakeLock(){
 const wanted=wakeWanted()
 const note=$('wakeNote');if(note)note.hidden=!wanted
 if(!wanted){
 const sentinel=wakeSentinel;wakeSentinel=null
 try{await sentinel?.release()}catch{}
 return
 }
 if(wakeSentinel||wakeRequesting||!globalThis.navigator?.wakeLock?.request)return
 wakeRequesting=true
 try{
 const sentinel=await navigator.wakeLock.request('screen')
 if(!wakeWanted()){try{await sentinel.release()}catch{}return}
 wakeSentinel=sentinel
 sentinel.addEventListener?.('release',()=>{if(wakeSentinel===sentinel)wakeSentinel=null})
 }catch{}finally{wakeRequesting=false}
}
if(typeof document!=='undefined'&&document.addEventListener)
 document.addEventListener('visibilitychange',()=>{
 if(document.visibilityState?document.visibilityState==='visible':!document.hidden)refreshWakeLock()
 })
function pumpUploads(){
 while(activeUploads<3&&pendingUploads.length){
 const next=pendingUploads.shift()
 activeUploads++
 upload(next.file,next.chunk,next.card).catch(()=>{}).finally(()=>{
 activeUploads--;renderSessionSpeed();pumpUploads();refreshWakeLock()
 })
 }
 refreshWakeLock()
}
function enqueue(files,chunk){
 for(const f of files){
 const card=uploadCard(f.name,f.size,f)
 card.status.textContent='Na fila…'
 pendingUploads.push({file:f,chunk,card})
 }
 refreshWakeLock();pumpUploads()
}
function restoreUploads(){
 const saved=savedUploads()
 storeUploads(saved) // limpa registros/miniaturas com mais de 30 dias
 for(const entry of saved){
 if(cards.has(entry.id))continue
 const card=uploadCard(entry.name,entry.size,null,entry.thumb)
 card.id=entry.id;cards.set(entry.id,card)
 card.status.textContent='Consultando o PhotoHub…'
 confirmSaved(card)
 }
}

// Ajuda dos campos (botão "!" à direita de cada caixa), igual ao app.
const FIELD_HELP={
 evento:['Nome do evento','É o título que a pessoa vê ao abrir o link de envio.\n\nSe preencher: a página mostra esse nome (ex.: "Natal em família").\nSe deixar vazio: vira "Envio de fotos".\n\nO nome do evento não vai para o Google Fotos — ele só aparece lá se você repetir o mesmo nome no campo Álbum. Máximo de 80 caracteres.'],
 album:['Álbum','É o álbum do Google Fotos onde as fotos enviadas por este link vão parar.\n\nSe preencher: as fotos entram nesse álbum. Links diferentes com o mesmo nome de álbum mandam para o mesmo álbum.\nSe deixar vazio: sem álbum — as fotos vão direto para a biblioteca do Google Fotos.\n\nPara o álbum ter o nome do evento, repita o nome aqui. Máximo de 80 caracteres e não pode ser "AUTO".'],
 share:['Link do álbum compartilhado','Campo opcional: o link PÚBLICO do álbum compartilhado (photos.app.goo.gl/…), para a pessoa ver as fotos sem login.\n\nSe deixar vazio: com o álbum preenchido, o PhotoHub cria e compartilha o álbum automaticamente ao criar o link, e o botão "Ver álbum" entra na página da pessoa sem passo manual. Colaborações, comentários/reações e localização nascem ligados. Se o compartilhamento automático falhar, compartilhe uma vez no Google Fotos e cole o link público aqui (menu do link → "Colar link de compartilhamento").\nURL longa (photos.google.com/album/AF1Qip…) é o endereço PRIVADO do álbum: ela só serve aqui para apontar um álbum que já existe (os envios caem nele); ela nunca vai para o convidado, porque sem login ela dá erro.\nLink curto (photos.app.goo.gl) só serve para ver: ele não identifica o álbum — cole-o depois que o álbum deste link já existir, senão o envio pode criar outro com o mesmo nome.'],
 dias:['Dias','Por quantos dias o link aceita envios, contando de hoje. De 1 a 365 dias (o padrão é 7).\n\nNa edição, deixar vazio mantém a validade atual; preencher num link já vencido faz ele voltar a valer pelo novo prazo. Quando o prazo acaba, o link vai para "Links encerrados" e dá para reativar. As fotos já enviadas não são afetadas.'],
 gib:['GiB','O limite total de espaço que este link pode receber, somando todas as pessoas. De 1 a 100 GiB (o padrão é 5).\n\nExemplo: foto de celular tem uns 2–5 MB, então 5 GiB aguenta mais de mil fotos. Quando o limite enche, o link recusa envios novos. Além disso, cada link aceita no máximo 3.000 arquivos e cada arquivo até 4 GiB.'],
 senha:['Senha','A senha do painel do PhotoHub (criada com o senha.sh). Não é a senha do Google nem a do Termux.\n\nEla libera este painel de administração neste aparelho.']
}
function initFieldHelp(){
 if(typeof document.querySelectorAll!=='function')return
 for(const b of document.querySelectorAll('.help-btn')){
  const help=FIELD_HELP[b.dataset?.help]
  if(!help)continue
  b.onclick=e=>{e.preventDefault();e.stopPropagation();alert(help[0]+'\n\n'+help[1])}
 }
}
if(admin){
 initFieldHelp()
 $('mode').textContent='Administração'
 $('login').hidden=!!key
 $('login').onsubmit=async e=>{e.preventDefault();try{
 key=(await api('login',{password:$('pass').value})).key
 sessionStorage.keyPH=key;$('pass').value='';$('error').textContent='';await dashboard()
 }catch(e){error(e)}}
 $('cancelEdit').onclick=()=>stopEdit()
 $('create').onsubmit=e=>{e.preventDefault()
 const daysValue=$('days').value.trim()
 const payload={title:$('title').value,album:$('albumName').value,shareUrl:$('shareUrl')?.value||'',days:daysValue===''?null:+daysValue,gb:+$('gb').value}
 if(editingId)dashboard('edit',{id:editingId,...payload}).then(()=>{const notice=$('error').textContent;stopEdit();if(notice)$('error').textContent=notice}).catch(error)
 else if(payload.days===null)error(Error('Informe a validade em dias (1–365).'))
 else dashboard('create',payload).then(()=>stopEdit()).catch(error)}
 $('logout').onclick=async()=>{await api('logout');sessionStorage.removeItem('keyPH');location.reload()}
 $('prev').onclick=()=>{page--;dashboard().catch(error)}
 $('next').onclick=()=>{page++;dashboard().catch(error)}
 if(key)dashboard().catch(error)
 setInterval(()=>{if(key&&!document.hidden&&!linkMenuOpen)dashboard().catch(error)},10000)
}
function fitEventTitle(){
 const t=$('event');if(!t||!t.textContent||!t.style||typeof innerWidth!='number')return
 const max=Math.min(52,Math.max(30,innerWidth*.11));let size=max
 t.style.fontSize=size+'px'
 while(t.scrollWidth>t.clientWidth&&size>12.5){size=Math.max(12.5,size*(t.clientWidth/t.scrollWidth)*.99);t.style.fontSize=size+'px';if(size<=12.5)break}
}
if(typeof addEventListener=='function'){addEventListener('resize',fitEventTitle);addEventListener('orientationchange',fitEventTitle)}
if(document.fonts&&document.fonts.ready)document.fonts.ready.then(fitEventTitle)
if(!admin){
 $('mode').textContent='Envio de arquivos'
 const loading=$('loading');if(loading)loading.hidden=false
 api('info').then(({title,album,shareUrl,albumShareUrl,albumState,chunk})=>{
 portalShareUrl=albumShareUrl||shareUrl||'';portalAlbum=album||'';portalAlbumState=albumState||''
 renderAlbumAction()
 if(loading)loading.hidden=true
 $('portal').hidden=false;$('event').textContent=album||title;fitEventTitle()
 $('album').textContent=album?'As fotos vão para o álbum “'+album+'” no Google Fotos.':'As fotos vão para a biblioteca do Google Fotos do responsável.'
 const helpToggle=$('helpToggle'),helpBox=$('helpBox')
 if(helpToggle&&helpBox)helpToggle.onclick=()=>{helpBox.hidden=!helpBox.hidden;helpToggle.setAttribute('aria-expanded',String(!helpBox.hidden))}
 for(const id of ['gallery','files']){
 const input=$(id)
 if(input)input.onchange=e=>{enqueue(e.target.files,chunk);e.target.value=''}
 }
 $('drop').ondragover=e=>e.preventDefault()
 $('drop').ondrop=e=>{e.preventDefault();enqueue(e.dataTransfer.files,chunk)}
 restoreUploads()
 }).catch(error)
}
