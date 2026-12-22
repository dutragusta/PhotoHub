const $=id=>document.getElementById(id), admin=document.documentElement.dataset.mode==='admin'
const link=location.hash.slice(1), sleep=ms=>new Promise(r=>setTimeout(r,ms))
let key=sessionStorage.keyPH||'',page=0,chain=Promise.resolve()
function el(tag,text,cls=''){
 const node=document.createElement(tag);node.textContent=text;node.className=cls;return node
}
function error(e){$('error').textContent=e.message||String(e)}
async function api(url,data={},id='',off=0){
 const res=await fetch('/'+url,{method:'POST',headers:{'X-PH':'1','X-Link':link,'X-Id':id,'X-Offset':String(off),Authorization:key},body:data instanceof Blob?data:JSON.stringify(data),signal:AbortSignal.timeout(120000)})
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
async function dashboard(url='dashboard',args={}){
 const d=await api(url,{...args,page})
 $('login').hidden=true;$('panel').hidden=false
 $('service').textContent=(d.enabled?'CLI habilitado':'Backup pausado · confira o CLI e PH_BACKUP')+(d.base.startsWith('http:')?' · Links válidos apenas neste aparelho':'')
 for(const id of ['stats','links','jobs'])$(id).replaceChildren()
 for(const c of d.counts){const box=el('div',c.state);box.append(el('b',c.n));$('stats').append(box)}
 for(const l of d.links){
 const active=l.active&&l.expires*1000>Date.now()
 const r=row('links',l.title,'Álbum: '+(l.album||l.title)+' · '+(active?l.cap/2**30+' GiB · até '+new Date(l.expires*1000).toLocaleString('pt-BR'):'Encerrado'))
 if(active)r.append(button('Copiar link',async()=>{
 const value=d.base+'/#'+l.id
 try{await navigator.clipboard.writeText(value);$('error').textContent='Link copiado'}catch{prompt('Copie o link',value)}
 }),button('Revogar',()=>confirm('Encerrar os envios deste link?')&&dashboard('revoke',{id:l.id})))
 }
 for(const j of d.jobs){
 const r=row('jobs',j.name,(d.links.find(l=>l.id===j.link)?.title||'')+' · '+(j.size/2**20).toFixed(2)+' MiB · '+j.state+' · tentativas '+j.tries+' '+(j.note==='limpo'?'':j.note))
 if(j.state==='revisar')r.append(button('Confirmar backup',()=>confirm('Você conferiu '+j.name+' na conta correta do Google Fotos? A cópia local será apagada.')&&dashboard('confirm',{id:j.id})))
 if(['revisar','falha'].includes(j.state))r.append(button('Reenviar',()=>dashboard('retry',{id:j.id})))
 }
 $('prev').disabled=!page;$('next').disabled=d.jobs.length<200
}
async function upload(f,chunk){
 const r=row('uploads',f.name,'Preparando…'),status=r.querySelector('em'),bar=el('progress','')
 bar.max=f.size;bar.value=0;r.firstChild.append(bar)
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
 if(id){
 const state=await api('status',{},id)
 if(state.expired)id=null
 else {
 off=state.off
 for(let pos=0;pos<off;pos+=chunk){
 if(hashes[pos/chunk]!==await signature(pos)){id=null;off=0;hashes=[];break}
 }
 }
 }
 if(!id){id=(await api('start',{name:f.name,size:f.size})).id;localStorage.setItem(cache,JSON.stringify({id,hashes}))}
 let failures=0
 while(off<f.size){
 status.textContent='Enviando · '+Math.floor(off/f.size*100)+'%'
 try{
 hashes[off/chunk]=await signature(off)
 localStorage.setItem(cache,JSON.stringify({id,hashes}))
 off=(await api('part',f.slice(off,off+chunk),id,off)).off
 failures=0
 }catch(e){
 if(++failures>4||[403,415,400].includes(e.status))throw e
 status.textContent='Retomando…';await sleep(1000*2**failures)
 try{off=(await api('status',{},id)).off}catch{}
 }
 bar.value=off
 }
 localStorage.removeItem(cache);bar.value=f.size;status.textContent='Recebido pelo PhotoHub · salvando no Google Fotos…'
 await confirmSaved(id,status)
 }catch(e){status.textContent=e.message;r.append(button('Tentar novamente',()=>{r.remove();enqueue([f],chunk)}))}
}
async function confirmSaved(id,status){
 const deadline=Date.now()+30*60*1000
 while(Date.now()<deadline){
 await sleep(3000)
 let st
 try{st=await api('status',{},id)}catch(e){
  if(e.status===403){status.textContent='O link expirou antes da confirmação — não apague ainda e fale com quem criou o link.';return}
  continue
 }
 if(st.state==='confirmado'){status.textContent=st.note==='já estava no Google Fotos'?'✅ Já estava salvo — pode apagar do celular':'✅ Salvo no álbum '+(st.album||'')+' — pode apagar do celular';return}
 if(st.state==='cópia'||st.state==='duplicado'){status.textContent='✅ Já estava salvo — pode apagar do celular';return}
 if(st.state==='falha'||st.state==='revisar'||st.state==='expirado'){status.textContent='⚠️ Ainda não confirmado no Google Fotos — não apague do celular ainda.';return}
 }
 status.textContent='Ainda salvando… não apague do celular até confirmar com quem criou o link.'
}
function enqueue(files,chunk){for(const f of files)chain=chain.then(()=>upload(f,chunk))}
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
 $('portal').hidden=false;$('event').textContent=title;$('album').textContent='As fotos vão para o álbum “'+(album||title)+'” no Google Fotos.'
 $('files').onchange=e=>{enqueue(e.target.files,chunk);e.target.value=''}
 $('drop').ondragover=e=>e.preventDefault()
 $('drop').ondrop=e=>{e.preventDefault();enqueue(e.dataTransfer.files,chunk)}
 }).catch(error)
}
