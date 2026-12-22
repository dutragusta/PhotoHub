const $=id=>document.getElementById(id), admin=document.documentElement.dataset.mode==='admin'
const link=location.hash.slice(1), sleep=ms=>new Promise(r=>setTimeout(r,ms))
let key=sessionStorage.keyPH||'',page=0
function el(tag,text,cls=''){
 const node=document.createElement(tag);node.textContent=text;node.className=cls;return node
}
function error(e){$('error').textContent=e.message||String(e)}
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
async function dashboard(url='dashboard',args={}){
 const d=await api(url,{...args,page})
 $('login').hidden=true;$('panel').hidden=false
 $('service').textContent=(d.enabled?'CLI habilitado':'Backup pausado · confira o CLI e PH_BACKUP')+(d.base.startsWith('http:')?' · Links válidos apenas neste aparelho':'')
 for(const id of ['stats','links','closedLinks','jobs'])$(id).replaceChildren()
 for(const c of d.counts){const box=el('div',c.state);box.append(el('b',c.n));$('stats').append(box)}
 for(const l of d.links){
 const active=l.active&&l.expires*1000>Date.now()
 const usage=(l.files||0)+' arquivo(s) · '+fmtBytes(l.used||0)+' de '+(l.cap/2**30)+' GiB'
 const r=row(active?'links':'closedLinks',l.title,(l.album?'Álbum: '+l.album:'Sem álbum (biblioteca)')+' · '+usage+' · '+(active?'até '+new Date(l.expires*1000).toLocaleString('pt-BR'):'Encerrado'))
 if(active)r.append(button('Copiar link',async()=>{
 const value=d.base+'/#'+l.id
 try{await navigator.clipboard.writeText(value);$('error').textContent='Link copiado'}catch{prompt('Copie o link',value)}
 }),button('Revogar',()=>confirm('Encerrar os envios deste link? Ele vai para Links encerrados.')&&dashboard('revoke',{id:l.id})))
 else r.append(button('Reativar',()=>dashboard('reactivate',{id:l.id})),
 button('Excluir',()=>confirm('Excluir este link definitivamente? Os arquivos já recebidos não são apagados.')&&dashboard('delete-link',{id:l.id})))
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
// Uploads persistem após atualizar a página: guardamos id/nome/tamanho por
// link e recriamos os cards consultando /status.
const uploadsKey='ph-uploads:'+link
function savedUploads(){
 try{
 const list=JSON.parse(localStorage.getItem(uploadsKey)||'[]')
 const cutoff=Date.now()-30*86400000
 return Array.isArray(list)?list.filter(x=>x&&x.id&&x.ts>cutoff):[]
 }catch{return[]}
}
function storeUploads(list){
 try{localStorage.setItem(uploadsKey,JSON.stringify(list))}catch{}
}
function rememberUpload(entry){
 const list=savedUploads().filter(x=>x.id!==entry.id)
 list.push(entry);storeUploads(list)
}
function forgetUpload(id){storeUploads(savedUploads().filter(x=>x.id!==id))}
const cards=new Map()
function uploadCard(name,size){
 const r=row('uploads',name,'Preparando…'),status=r.querySelector('em'),bar=el('progress','')
 bar.max=size||1;bar.value=0;r.firstChild.append(bar)
 const card={row:r,status,bar,cancel:null,id:null,cancelled:false,controller:null}
 const cancel=button('Cancelar',()=>cancelUpload(card))
 card.cancel=cancel;r.append(cancel)
 return card
}
async function cancelUpload(card){
 card.cancelled=true
 if(card.controller)card.controller.abort()
 if(!card.id){card.status.textContent='Cancelado';card.cancel.hidden=true;return}
 try{
 await api('cancel',{},card.id)
 forgetUpload(card.id)
 card.status.textContent='Cancelado — o arquivo não foi salvo.'
 card.bar.value=0;card.cancel.hidden=true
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
 if(e.status===404){forgetUpload(card.id);card.status.textContent='Este envio não existe mais no PhotoHub.';card.cancel.hidden=true;return}
 if(e.status===403){card.status.textContent='O link expirou antes da confirmação — não apague ainda e fale com quem criou o link.';card.cancel.hidden=true;return}
 await sleep(3000);continue
 }
 const done=finalMessage(st)
 if(done){card.status.textContent=done;card.bar.value=card.bar.max;card.cancel.hidden=true;return}
 if(st.state==='recebendo'){
 card.bar.value=st.off||0
 card.status.textContent='Envio interrompido — selecione o mesmo arquivo para retomar, ou cancele.'
 }else{
 card.bar.value=card.bar.max
 card.status.textContent='Recebido pelo PhotoHub · salvando no Google Fotos…'
 }
 await sleep(3000)
 }
 if(!card.cancelled)card.status.textContent='Ainda salvando… não apague do celular até confirmar com quem criou o link.'
}
async function upload(f,chunk,card){
 card=card||uploadCard(f.name,f.size)
 card.bar.max=f.size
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
 id=(await api('start',{name:f.name,size:f.size,...deviceInfo()})).id
 card.id=id;localStorage.setItem(cache,JSON.stringify({id,hashes}))
 }
 const previous=cards.get(id);if(previous&&previous!==card&&previous.row.remove)previous.row.remove()
 cards.set(id,card)
 rememberUpload({id,name:f.name,size:f.size,ts:Date.now()})
 let failures=0
 while(off<f.size){
 if(card.cancelled)throw Object.assign(Error('Cancelado'),{cancelled:true})
 status.textContent='Enviando · '+Math.floor(off/f.size*100)+'%'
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
 }
 localStorage.removeItem(cache);bar.value=f.size;status.textContent='Recebido pelo PhotoHub · salvando no Google Fotos…'
 confirmSaved(card).catch(()=>{}) // não segura a vaga: próximo arquivo já sobe
 }catch(e){
 if(e.cancelled||card.cancelled){status.textContent='Cancelado — o arquivo não foi salvo.';card.cancel.hidden=true;return}
 status.textContent=e.message
 card.row.append(button('Tentar novamente',()=>{if(card.row.remove)card.row.remove();enqueue([f],chunk)}))
 }
}
// Até 3 arquivos subindo ao mesmo tempo (chunks sequenciais por arquivo);
// a confirmação no Google Fotos roda fora da fila e não segura vaga.
const pendingUploads=[]
let activeUploads=0
function pumpUploads(){
 while(activeUploads<3&&pendingUploads.length){
 const next=pendingUploads.shift()
 activeUploads++
 upload(next.file,next.chunk,next.card).catch(()=>{}).finally(()=>{
 activeUploads--;pumpUploads()
 })
 }
}
function enqueue(files,chunk){
 for(const f of files){
 const card=uploadCard(f.name,f.size)
 card.status.textContent='Na fila…'
 pendingUploads.push({file:f,chunk,card})
 }
 pumpUploads()
}
function restoreUploads(){
 for(const entry of savedUploads()){
 if(cards.has(entry.id))continue
 const card=uploadCard(entry.name,entry.size)
 card.id=entry.id;cards.set(entry.id,card)
 card.status.textContent='Consultando o PhotoHub…'
 confirmSaved(card)
 }
}
if(admin){
 $('mode').textContent='Administração'
 $('login').hidden=!!key
 $('login').onsubmit=async e=>{e.preventDefault();try{
 key=(await api('login',{password:$('pass').value})).key
 sessionStorage.keyPH=key;$('pass').value='';$('error').textContent='';await dashboard()
 }catch(e){error(e)}}
 $('create').onsubmit=e=>{e.preventDefault();dashboard('create',{title:$('title').value,album:$('albumName').value,days:+$('days').value,gb:+$('gb').value}).then(()=>$('create').reset()).catch(error)}
 $('logout').onclick=async()=>{await api('logout');sessionStorage.removeItem('keyPH');location.reload()}
 $('prev').onclick=()=>{page--;dashboard().catch(error)}
 $('next').onclick=()=>{page++;dashboard().catch(error)}
 if(key)dashboard().catch(error)
 setInterval(()=>{if(key&&!document.hidden)dashboard().catch(error)},10000)
}else{
 $('mode').textContent='Envio de arquivos'
 api('info').then(({title,album,chunk})=>{
 $('portal').hidden=false;$('event').textContent=title
 $('album').textContent=album?'As fotos vão para o álbum “'+album+'” no Google Fotos.':'As fotos vão para a biblioteca do Google Fotos do responsável.'
 const tip=$('liveTip')
 if(tip&&/iPhone|iPad/.test(globalThis.navigator?.userAgent||''))tip.hidden=false
 for(const id of ['gallery','files']){
 const input=$(id)
 if(input)input.onchange=e=>{enqueue(e.target.files,chunk);e.target.value=''}
 }
 $('drop').ondragover=e=>e.preventDefault()
 $('drop').ondrop=e=>{e.preventDefault();enqueue(e.dataTransfer.files,chunk)}
 restoreUploads()
 }).catch(error)
}
