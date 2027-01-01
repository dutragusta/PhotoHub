import vm from 'node:vm'
import fs from 'node:fs'
import test from 'node:test'
import assert from 'node:assert/strict'
import crypto from 'node:crypto'
class Element {
 constructor(tag='div'){this.tagName=tag;this.children=[];this.className='';this.textContent='';this.naturalWidth=400;this.naturalHeight=300;this.videoWidth=320;this.videoHeight=240;this.duration=2}
 append(...children){this.children.push(...children)}
 prepend(...children){this.children.unshift(...children)}
 insertBefore(node,ref){const i=this.children.indexOf(ref);this.children.splice(i<0?this.children.length:i,0,node)}
 replaceChildren(...children){this.children=[...children]}
 remove(){this.removed=true}
 setAttribute(k,v){this[k]=v}
 get firstChild(){return this.children[0]}
 querySelector(sel){
  for(const c of this.children){
   if(c.tagName===sel||c.className===sel.slice(1))return c
   const found=c.querySelector?.(sel);if(found)return found
  }
 }
 getContext(){return {drawImage(){}}}
 toDataURL(){return 'data:image/jpeg;base64,'+'A'.repeat(120)}
}
const fakeURL={createObjectURL:()=>'blob:fake-thumb',revokeObjectURL:()=>{}}
test('Cliente retoma após resposta perdida e separa arquivos com metadados iguais',async()=>{
 const ids={},storage=new Map(),parts=[],files=[],starts=[]
 let lose=true
 const ctx=vm.createContext({document:{documentElement:{dataset:{mode:'portal'}},createElement:tag=>new Element(tag),getElementById:id=>ids[id]??=new Element()},location:{hash:'#abc'},sessionStorage:{},localStorage:{setItem:(k,v)=>storage.set(k,v),getItem:k=>storage.get(k),removeItem:k=>storage.delete(k)},Blob,crypto,URL:fakeURL,AbortSignal,setTimeout:f=>f(),fetch:async(url,opts)=>{
 const i=Number(opts.headers['X-Id'])
 if(url==='/info')return Response.json({title:'Viagem',album:'Viagem',chunk:4})
 if(url==='/start'){files.push('');starts.push(JSON.parse(opts.body));return Response.json({id:String(files.length-1)})}
 if(url==='/part'){
 parts.push(opts.headers['X-Offset']);files[i]+=await opts.body.text()
 if(lose){lose=false;throw Error('resposta perdida')}
 }
 return Response.json({off:files[i].length,state:'confirmado',album:'Viagem',note:'salvo no álbum'})
 }})
 vm.runInContext(fs.readFileSync('app.js','utf8'),ctx)
 ctx.f=Object.assign(new Blob(['12345678']),{name:'foto.jpg',lastModified:1})
 await vm.runInContext('upload(f,4)',ctx)
 assert.deepEqual(parts,['0','4']);assert.equal(files[0],'12345678')
 assert.ok(starts[0].deviceId&&starts[0].deviceName,'start leva o dispositivo')
 assert.ok(storage.has('ph-uploads:abc'),'upload guardado para persistir após atualizar')
 storage.set(JSON.stringify(['abc','foto.jpg',8,1]),JSON.stringify({id:'0',hashes:['diferente']}))
 await vm.runInContext('upload(f,4)',ctx)
 assert.equal(files[1],'12345678')
})

test('Cliente envia sem crypto.subtle (HTTP na rede local)',async()=>{
 const ids={},storage=new Map(),files=[]
 const ctx=vm.createContext({document:{documentElement:{dataset:{mode:'portal'}},createElement:tag=>new Element(tag),getElementById:id=>ids[id]??=new Element()},location:{hash:'#abc'},sessionStorage:{},localStorage:{setItem:(k,v)=>storage.set(k,v),getItem:k=>storage.get(k),removeItem:k=>storage.delete(k)},Blob,crypto:{},URL:fakeURL,AbortSignal,setTimeout:f=>f(),fetch:async(url,opts)=>{
 const i=Number(opts.headers['X-Id'])
 if(url==='/info')return Response.json({title:'Viagem',album:'Viagem',chunk:4})
 if(url==='/start'){files.push('');return Response.json({id:String(files.length-1)})}
 if(url==='/part')files[i]+=await opts.body.text()
 return Response.json({off:files[i].length,state:'confirmado',album:'Viagem',note:'salvo no álbum'})
 }})
 vm.runInContext(fs.readFileSync('app.js','utf8'),ctx)
 ctx.f=Object.assign(new Blob(['12345678']),{name:'foto.jpg',lastModified:1})
 await vm.runInContext('upload(f,4)',ctx)
 assert.equal(files[0],'12345678')
 // Hash de sessão anterior (outro algoritmo) não trava: reinicia o envio.
 storage.set(JSON.stringify(['abc','foto.jpg',8,1]),JSON.stringify({id:'0',hashes:['1.2.3']}))
 await vm.runInContext('upload(f,4)',ctx)
 assert.equal(files[1],'12345678')
})

test('Portal restaura uploads após atualizar a página',async()=>{
 const ids={},storage=new Map()
 storage.set('ph-uploads:abc',JSON.stringify([{id:'9',name:'antes.jpg',size:8,ts:Date.now(),thumb:'data:image/jpeg;base64,AAAA'}]))
 const ctx=vm.createContext({document:{documentElement:{dataset:{mode:'portal'}},createElement:tag=>new Element(tag),getElementById:id=>ids[id]??=new Element()},location:{hash:'#abc'},sessionStorage:{},localStorage:{setItem:(k,v)=>storage.set(k,v),getItem:k=>storage.get(k),removeItem:k=>storage.delete(k)},Blob,crypto:{},URL:fakeURL,AbortSignal,setTimeout:f=>f(),fetch:async(url)=>{
 if(url==='/info')return Response.json({title:'Viagem',album:'Viagem',chunk:4})
 return Response.json({off:8,size:8,state:'confirmado',album:'Viagem',note:'salvo no álbum'})
 }})
 vm.runInContext(fs.readFileSync('app.js','utf8'),ctx)
 await new Promise(r=>setImmediate(r));await new Promise(r=>setImmediate(r))
 const uploads=ids.uploads
 assert.equal(uploads.children.length,1,'card recriado ao carregar')
 const status=uploads.children[0].querySelector('em')
 assert.match(status.textContent,/Salvo no álbum Viagem/)
 const thumbImg=uploads.children[0].querySelector('img')
 assert.equal(thumbImg?.src,'data:image/jpeg;base64,AAAA','miniatura restaurada do localStorage')
})

test('Card mostra miniatura, guarda no registro local e degrada sem quota',async()=>{
 const ids={},storage=new Map()
 const ctx=vm.createContext({document:{documentElement:{dataset:{mode:'portal'}},createElement:tag=>new Element(tag),getElementById:id=>ids[id]??=new Element()},location:{hash:'#abc'},sessionStorage:{},localStorage:{setItem:(k,v)=>storage.set(k,v),getItem:k=>storage.get(k),removeItem:k=>storage.delete(k)},Blob,crypto:{},URL:fakeURL,AbortSignal,setTimeout:f=>f(),fetch:async(url)=>{
 if(url==='/info')return Response.json({title:'Viagem',album:'Viagem',chunk:4})
 return Response.json({off:8,size:8,state:'confirmado',album:'Viagem',note:'salvo no álbum'})
 }})
 vm.runInContext(fs.readFileSync('app.js','utf8'),ctx)
 ctx.f=Object.assign(new Blob(['12345678'],{type:'image/jpeg'}),{name:'foto.jpg',lastModified:1})
 const card=vm.runInContext("uploadCard('foto.jpg',8,f)",ctx)
 const img=card.row.querySelector('img')
 assert.equal(img?.src,'blob:fake-thumb','miniatura via object URL do arquivo local')
 img.onload()
 assert.match(card.thumbData,/^data:image\/jpeg;base64,/,'miniatura pequena gerada em canvas')
 vm.runInContext("rememberUpload({id:'7',name:'foto.jpg',size:8,ts:Date.now(),thumb:'"+card.thumbData+"'})",ctx)
 assert.match(storage.get('ph-uploads:abc'),/data:image\/jpeg/,'miniatura guardada junto do upload')
 // RAW sem suporte cai para ícone com o tipo.
 const raw=vm.runInContext("uploadCard('foto.dng',8,Object.assign(new Blob(['x']),{name:'foto.dng'}))",ctx)
 assert.equal(raw.row.querySelector('img'),undefined)
 assert.equal(raw.thumb.children[0].textContent,'DNG')
 // Quota estourada: remove miniaturas antigas em vez de quebrar.
 const ctx2=vm.createContext({document:{documentElement:{dataset:{mode:'portal'}},createElement:tag=>new Element(tag),getElementById:id=>ids[id]??=new Element()},location:{hash:'#abc'},sessionStorage:{},localStorage:{setItem:(k,v)=>{if(v.length>400)throw Error('quota');storage.set(k,v)},getItem:k=>storage.get(k),removeItem:k=>storage.delete(k)},Blob,crypto:{},URL:fakeURL,AbortSignal,setTimeout:f=>f(),fetch:async(url)=>{
 if(url==='/info')return Response.json({title:'Viagem',album:'Viagem',chunk:4})
 return Response.json({off:8,size:8,state:'confirmado',album:'Viagem',note:'salvo no álbum'})
 }})
 vm.runInContext(fs.readFileSync('app.js','utf8'),ctx2)
 const big='data:image/jpeg;base64,'+'B'.repeat(500)
 vm.runInContext("storeUploads([{id:'1',name:'a.jpg',size:8,ts:Date.now(),thumb:'"+big+"'},{id:'2',name:'b.jpg',size:8,ts:Date.now(),thumb:'"+big+"'}])",ctx2)
 const saved=JSON.parse(storage.get('ph-uploads:abc'))
 assert.equal(saved.length,2,'registros preservados sem quota para miniaturas')
 assert.ok(saved.every(x=>!x.thumb),'miniaturas removidas para caber')
})

function portalCtx({storage=new Map(),fetchImpl,ua='',navigatorExtra={},documentExtra={}}={}){
 const ids={}
 const ctx=vm.createContext({document:{documentElement:{dataset:{mode:'portal'}},createElement:tag=>new Element(tag),getElementById:id=>ids[id]??=new Element(),...documentExtra},location:{hash:'#abc'},sessionStorage:{},localStorage:{setItem:(k,v)=>storage.set(k,v),getItem:k=>storage.get(k),removeItem:k=>storage.delete(k)},Blob,crypto:{},URL:fakeURL,AbortSignal,setTimeout:f=>f(),navigator:{userAgent:ua,...navigatorExtra},fetch:fetchImpl})
 vm.runInContext(fs.readFileSync('app.js','utf8'),ctx)
 return {ctx,ids,storage}
}
const textOf=node=>node?[node.textContent||'',...node.children.map(textOf)].join(' '):''
function findAll(node,pred,out=[]){if(!node)return out;if(pred(node))out.push(node);for(const c of node.children)findAll(c,pred,out);return out}
const settle=async()=>{for(let i=0;i<4;i++)await new Promise(r=>setImmediate(r))}

test('Velocidade/ETA, guia de exclusão e shareUrl (funções puras)',async()=>{
 const {ctx}=portalCtx({fetchImpl:async()=>Response.json({title:'V',album:'',shareUrl:'',chunk:4})})
 const run=code=>vm.runInContext(code,ctx)
 assert.equal(run('fmtSpeed(2400000)'),'2,4 MB/s')
 assert.equal(run('fmtSpeed(850000)'),'850 KB/s')
 assert.equal(run('fmtSpeed(0)'),'')
 assert.match(run('formatUploadStatus(42000000,100000000,2400000)'),/^Enviando · 42% · 2,4 MB\/s · faltam ~\d+ s$/)
 assert.equal(run('formatUploadStatus(0,100,0)'),'Enviando · 0%','sem velocidade, sem ETA')
 assert.equal(run('fmtEta(180)'),'faltam ~3 min')
 assert.equal(run('fmtEta(0)'),'')
 assert.equal(run('(()=>{const t=createSpeedTracker();t.sample(0,0);t.sample(2400000,1000);return t.rate()})()'),2400000)
 assert.equal(Math.round(run('(()=>{const t=createSpeedTracker();t.sample(0,0);t.sample(1000000,1000);t.sample(3000000,20000);return t.rate()})()')),105263,'janela móvel descarta amostras antigas')
 assert.equal(run("validShareUrl('https://photos.app.goo.gl/abc123')"),'https://photos.app.goo.gl/abc123')
 assert.equal(run("validShareUrl('http://photos.app.goo.gl/abc')"),'')
 assert.equal(run("validShareUrl('https://photos.app.goo.gl/a b')"),'')
 assert.equal(run("validShareUrl('')"),'')
 // Classificação público × privado (31/12/2026): só público vai ao convidado.
 assert.equal(run("publicShareUrl('https://photos.app.goo.gl/abc123')"),'https://photos.app.goo.gl/abc123')
 assert.equal(run("publicShareUrl('https://photos.google.com/share/AF1QipX?key=abc')"),'https://photos.google.com/share/AF1QipX?key=abc')
 assert.equal(run("publicShareUrl('https://photos.google.com/share/AF1QipX')"),'','/share sem key não é público')
 assert.equal(run("publicShareUrl('https://photos.google.com/album/AF1QipX')"),'','/album privado nunca é público')
 assert.equal(run("publicShareUrl('https://example.com/share/AF1QipX?key=abc')"),'')
 assert.equal(run("publicShareUrl('lixo')"),'')
 assert.equal(run("isPrivateAlbumUrl('https://photos.google.com/album/AF1QipX')"),true)
 assert.equal(run("isPrivateAlbumUrl('https://photos.google.com/u/0/album/AF1QipX')"),true)
 assert.equal(run("isPrivateAlbumUrl('https://photos.app.goo.gl/abc')"),false)
 assert.equal(run("pasteShareUrlError('https://photos.app.goo.gl/abc')"),null)
 assert.match(run("pasteShareUrlError('https://photos.google.com/album/AF1QipX')"),/privado/)
 assert.match(run("pasteShareUrlError('qualquer coisa')"),/link público/)
 assert.match(run("pasteShareUrlError('')"),/Cole o link/)
 assert.match(run("deleteGuide('Mozilla/5.0 (iPhone; CPU iPhone OS 17_0)').steps.join(' ')"),/Fotos.*Selecionar.*lixeira/)
 assert.match(run("deleteGuide('Mozilla/5.0 (Linux; Android 14)').steps.join(' ')"),/Galeria/)
 assert.match(run("deleteGuide('Mozilla/5.0 (Windows NT 10.0)').steps.join(' ')"),/app de fotos/)
 assert.deepEqual(JSON.parse(run('JSON.stringify(completionSummary([{done:true,size:10},{done:false,problem:true,size:5},{cancelled:true,done:true,size:99}]))')),
 {total:2,confirmed:1,problems:1,pending:0,confirmedBytes:10,allDone:false})
})

test('Conclusão: tudo salvo, link compartilhado, guia iOS e Já apaguei',async()=>{
 const storage=new Map()
 storage.set('ph-uploads:abc',JSON.stringify([
 {id:'9',name:'a.jpg',size:1048576,ts:Date.now(),thumb:'data:image/jpeg;base64,AAAA'},
 {id:'10',name:'b.jpg',size:1048576,ts:Date.now(),thumb:'data:image/jpeg;base64,BBBB'}]))
 const {ids}=portalCtx({storage,ua:'Mozilla/5.0 (iPhone; CPU iPhone OS 17_0)',fetchImpl:async(url)=>{
 if(url==='/info')return Response.json({title:'Viagem',album:'Viagem',shareUrl:'https://photos.app.goo.gl/abc123',chunk:4})
 return Response.json({off:1048576,size:1048576,state:'confirmado',album:'Viagem',note:'salvo no álbum'})
 }})
 await settle()
 const box=ids.completion
 assert.equal(box.hidden,false,'bloco de conclusão visível')
 assert.match(textOf(box),/Tudo salvo no Google Fotos ✅/)
 assert.match(textOf(box),/2 arquivo\(s\) confirmado\(s\) · 2\.00 MiB/)
 assert.match(textOf(box),/você pode liberar 2\.00 MiB no aparelho/)
 const anchor=findAll(box,n=>n.tagName==='a')[0]
 assert.equal(anchor.href,'https://photos.app.goo.gl/abc123')
 assert.equal(anchor.target,'_blank');assert.equal(anchor.rel,'noopener')
 assert.match(anchor.textContent,/Ver suas fotos no Google Fotos/)
 const guide=findAll(box,n=>n.className==='delete-guide')[0]
 assert.equal(guide.hidden,true,'guia começa fechado')
 const apagar=findAll(box,n=>n.tagName==='button'&&n.textContent==='Apagar do aparelho')[0]
 await apagar.onclick()
 assert.equal(guide.hidden,false,'Apagar do aparelho abre o guia')
 assert.match(textOf(guide),/navegador não consegue apagar/)
 assert.match(textOf(guide),/app Fotos/)
 assert.equal(findAll(guide,n=>n.tagName==='img').length,2,'miniaturas dos confirmados no guia')
 const jaApaguei=findAll(guide,n=>n.tagName==='button'&&n.textContent==='Já apaguei')[0]
 await jaApaguei.onclick()
 assert.ok(ids.uploads.children.every(r=>r.removed),'cards confirmados removidos')
 assert.equal(storage.get('ph-uploads:abc'),'[]','registros locais removidos')
 assert.equal(box.hidden,true,'bloco some após Já apaguei')
})

test('Conclusão parcial: revisar não vira tudo salvo, mas share aparece',async()=>{
 const storage=new Map()
 storage.set('ph-uploads:abc',JSON.stringify([
 {id:'9',name:'a.jpg',size:1048576,ts:Date.now()},
 {id:'10',name:'b.jpg',size:1048576,ts:Date.now()}]))
 const {ids}=portalCtx({storage,fetchImpl:async(url,opts)=>{
 if(url==='/info')return Response.json({title:'Viagem',album:'Viagem',shareUrl:'https://photos.app.goo.gl/abc123',chunk:4})
 return opts.headers['X-Id']==='9'
 ?Response.json({off:1048576,size:1048576,state:'confirmado',album:'Viagem',note:'salvo no álbum'})
 :Response.json({off:1048576,size:1048576,state:'revisar',album:'Viagem',note:'conferir'})
 }})
 await settle()
 const box=ids.completion
 assert.equal(box.hidden,false)
 assert.match(textOf(box),/Nem tudo foi confirmado ainda/)
 assert.doesNotMatch(textOf(box),/Tudo salvo/)
 assert.match(textOf(box),/1 arquivo\(s\) confirmado\(s\)/)
 assert.match(textOf(box),/não apague esses do celular ainda/)
 const anchor=findAll(box,n=>n.tagName==='a')[0]
 assert.equal(anchor?.href,'https://photos.app.goo.gl/abc123','share visível com ao menos 1 confirmado')
})

test('SHA-256 incremental em JS puro confere com vetores conhecidos',async()=>{
 const {ctx}=portalCtx({fetchImpl:async()=>Response.json({title:'V',album:'',chunk:4})})
 const run=code=>vm.runInContext(code,ctx)
 // Vetores FIPS 180-4: vazio, "abc" e a mensagem de 56 bytes (fronteira
 // do padding), hasheada em fatias de 3 bytes para forçar o incremental.
 assert.equal(await run("hashFileSha256(new Blob(['']))"),
 'e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855')
 assert.equal(await run("hashFileSha256(new Blob(['abc']),2)"),
 'ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad')
 assert.equal(await run("hashFileSha256(new Blob(['abcdbcdecdefdefgefghfghighijhijkijkljklmklmnlmnomnopnopq']),3)"),
 '248d6a61d20638b8e5c026930c3e6039a33ce45964ff2167f6ecedd419db06c1')
 // Updates picados em tamanhos irregulares = hash de uma vez.
 assert.equal(run("(()=>{const h=createSha256();h.update(new Uint8Array([97]));h.update(new Uint8Array([98,99]));return h.digestHex()})()"),
 'ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad')
})

test('Duplicada pelo /check: sem /start, card confirmado e persistido',async()=>{
 const storage=new Map(),calls=[]
 const {ctx,ids}=portalCtx({storage,fetchImpl:async(url,opts)=>{
 calls.push(url)
 if(url==='/info')return Response.json({title:'Viagem',album:'Viagem',shareUrl:'',chunk:4})
 if(url==='/check'){
 const body=JSON.parse(opts.body)
 assert.equal(body.hash,crypto.createHash('sha256').update('12345678').digest('hex'),'check leva o SHA-256 do arquivo')
 assert.equal(body.name,'foto.jpg');assert.equal(body.size,8)
 assert.ok(body.deviceId&&body.deviceName)
 return Response.json({duplicate:true,id:'dup1',state:'duplicado',album:'Viagem',shareUrl:'https://photos.app.goo.gl/abc123'})
 }
 throw Error('não devia chamar '+url)
 }})
 await settle()
 ctx.f=Object.assign(new Blob(['12345678']),{name:'foto.jpg',lastModified:1})
 await vm.runInContext('upload(f,4)',ctx)
 assert.deepEqual(calls.filter(u=>u!=='/info'),['/check'],'só /check, nenhum byte subiu')
 const status=ids.uploads.children[0].querySelector('em')
 assert.match(status.textContent,/Já estava salvo — pode apagar/)
 const saved=JSON.parse(storage.get('ph-uploads:abc'))
 assert.equal(saved[0].id,'dup1');assert.equal(saved[0].state,'confirmado','persistido como confirmado')
 assert.match(textOf(ids.completion),/Tudo salvo no Google Fotos/)
 assert.match(textOf(ids.completion),/1 arquivo\(s\) confirmado\(s\)/)
 const anchor=findAll(ids.completion,n=>n.tagName==='a')[0]
 assert.equal(anchor?.href,'https://photos.app.goo.gl/abc123','shareUrl do /check aparece')
})

test('/check falhando segue o fluxo normal de upload',async()=>{
 const files=[]
 const {ctx}=portalCtx({fetchImpl:async(url,opts)=>{
 if(url==='/info')return Response.json({title:'Viagem',album:'Viagem',chunk:4})
 if(url==='/check')return Response.json({error:'falhou'},{status:500})
 if(url==='/start'){files.push('');return Response.json({id:'0'})}
 if(url==='/part')files[0]+=await opts.body.text()
 return Response.json({off:files[0].length,state:'confirmado',album:'Viagem',note:'salvo no álbum'})
 }})
 await settle()
 ctx.f=Object.assign(new Blob(['12345678']),{name:'foto.jpg',lastModified:1})
 await vm.runInContext('upload(f,4)',ctx)
 assert.equal(files[0],'12345678')
})

test('Wake Lock: pede ao enfileirar, reobtém ao voltar visível, solta ao terminar',async()=>{
 let requests=0,releases=0,visibilityHandler=null
 const sentinel=()=>({released:false,listeners:{},
 addEventListener(name,fn){this.listeners[name]=fn},
 async release(){releases++;this.released=true;this.listeners.release?.()}})
 let current=null
 const {ctx,ids}=portalCtx({
 navigatorExtra:{wakeLock:{request:async type=>{assert.equal(type,'screen');requests++;current=sentinel();return current}}},
 documentExtra:{visibilityState:'visible',addEventListener:(name,fn)=>{if(name==='visibilitychange')visibilityHandler=fn}},
 fetchImpl:async(url,opts)=>{
 if(url==='/info')return Response.json({title:'Viagem',album:'Viagem',chunk:4})
 if(url==='/check')return Response.json({duplicate:false})
 if(url==='/start')return Response.json({id:'0'})
 if(url==='/part'){await new Promise(r=>setTimeout(r,30));return Response.json({off:8})}
 return Response.json({off:8,size:8,state:'confirmado',album:'Viagem',note:'salvo no álbum'})
 }})
 await settle()
 assert.equal(requests,0,'sem upload, sem wake lock')
 ctx.f=Object.assign(new Blob(['12345678']),{name:'foto.jpg',lastModified:1})
 vm.runInContext('enqueue([f],4)',ctx)
 await settle()
 assert.equal(requests,1,'wake lock pedido com upload ativo')
 assert.equal(ids.wakeNote.hidden,false,'aviso discreto visível durante o envio')
 // Sistema solta (ex.: trocou de aba) e a página volta a ficar visível.
 current.listeners.release()
 visibilityHandler()
 await settle()
 assert.equal(requests,2,'reobtido no visibilitychange visível')
 for(let i=0;i<20&&releases===0;i++)await new Promise(r=>setTimeout(r,20))
 assert.equal(releases,1,'liberado ao terminar o upload')
 assert.equal(ids.wakeNote.hidden,true,'aviso some ao terminar')
})

test('Painel web mostra o histórico por link',async()=>{
 const ids={}
 const dash={enabled:true,notice:'',base:'https://exemplo.test',
 links:[{id:'l1',title:'Viagem',album:'Viagem',share_url:'',album_url:'',expires:Math.floor(Date.now()/1000)+86400,cap:2**30,active:1,files:3,used:1048576,
 history:{confirmedFiles:2,devices:1,savedBytes:1048576,lastAt:Math.floor(Date.now()/1000)}}],
 jobs:[],devices:[],counts:[]}
 const ctx=vm.createContext({document:{documentElement:{dataset:{mode:'admin'}},createElement:tag=>new Element(tag),getElementById:id=>ids[id]??=new Element()},location:{hash:''},sessionStorage:{keyPH:'k'},localStorage:{setItem:()=>{},getItem:()=>null,removeItem:()=>{}},Blob,crypto:{},URL:fakeURL,AbortSignal,setTimeout:f=>f(),setInterval:()=>0,navigator:{userAgent:''},fetch:async()=>Response.json(dash)})
 vm.runInContext(fs.readFileSync('app.js','utf8'),ctx)
 await settle()
 assert.match(textOf(ids.links),/3 arquivo\(s\) · 2 confirmado\(s\) · 1 aparelho\(s\) · 1\.00 MiB de 1 GiB/)
 assert.match(textOf(ids.links),/•••/,'ações do link no menu de três pontinhos')
 assert.match(textOf(ids.links),/Copiar link/)
 assert.match(textOf(ids.links),/Revogar/)
})

test('Convite mostra botão do álbum na abertura, sem enviar antes',async()=>{
 // Botão só com link PÚBLICO (a URL /album/ privada dava 404).
 const ready=portalCtx({fetchImpl:async(url)=>{
 if(url==='/info')return Response.json({title:'Maceió',album:'maceió',shareUrl:'https://photos.app.goo.gl/teste123',albumShareUrl:'https://photos.app.goo.gl/teste123',albumState:'ready',chunk:4})
 return Response.json({})}})
 await settle()
 const anchor=ready.ids.albumAction.children[0]
 assert.equal(anchor.tagName,'a')
 assert.equal(anchor.textContent,'Ver álbum no Google Fotos')
 assert.equal(anchor.href,'https://photos.app.goo.gl/teste123')
 const pending=portalCtx({fetchImpl:async(url)=>{
 if(url==='/info')return Response.json({title:'Maceió',album:'maceió',shareUrl:'',albumShareUrl:'',albumState:'pending',chunk:4})
 return Response.json({})}})
 await settle()
 assert.match(textOf(pending.ids.albumAction),/sem consumir sua cota/)
 assert.equal(findAll(pending.ids.albumAction,n=>n.tagName==='a').length,0,'pendente não mostra botão morto')
})

test('Portal unshared: sem botão 404, texto discreto; público mostra botão',async()=>{
 // Servidor novo: álbum criado, sem link público (unshared).
 const unshared=portalCtx({fetchImpl:async(url)=>{
 if(url==='/info')return Response.json({title:'maceió',album:'maceió',shareUrl:'',albumShareUrl:'',albumState:'unshared',chunk:4})
 return Response.json({off:8,size:8,state:'confirmado',album:'maceió',note:''})
 }})
 await settle()
 let box=unshared.ids.albumAction
 assert.equal(findAll(box,n=>n.tagName==='a').length,0,'unshared não mostra botão de álbum')
 assert.match(textOf(box),/já existe/)
 assert.match(textOf(box),/sem consumir sua cota/)
 assert.match(textOf(box),/quando o responsável compartilhar/)
 // Servidor antigo mandando a URL privada: filtrada, sem botão 404.
 const legado=portalCtx({fetchImpl:async(url)=>{
 if(url==='/info')return Response.json({title:'maceió',album:'maceió',shareUrl:'https://photos.google.com/album/AF1QipPrivado',albumShareUrl:'https://photos.google.com/album/AF1QipPrivado',albumState:'ready',chunk:4})
 return Response.json({off:8,size:8,state:'confirmado',album:'maceió',note:''})
 }})
 await settle()
 box=legado.ids.albumAction
 assert.equal(findAll(box,n=>n.tagName==='a').length,0,'URL privada de servidor antigo não vira botão')
 assert.match(textOf(box),/sem consumir sua cota/)
 // Com link público: botão + álbum só para ver.
 const pronto=portalCtx({fetchImpl:async(url)=>{
 if(url==='/info')return Response.json({title:'maceió',album:'maceió',shareUrl:'https://photos.app.goo.gl/abc123',albumShareUrl:'https://photos.app.goo.gl/abc123',albumState:'ready',chunk:4})
 return Response.json({off:8,size:8,state:'confirmado',album:'maceió',note:''})
 }})
 await settle()
 box=pronto.ids.albumAction
 const anchor=findAll(box,n=>n.tagName==='a')[0]
 assert.equal(anchor?.href,'https://photos.app.goo.gl/abc123','botão com link público')
 assert.match(textOf(box),/sem consumir sua cota/)
 assert.match(textOf(box),/Envie por esta página/)
})

test('Portal abre em navegador real (com document.fonts) — regressão 2.10.15',async()=>{
 // Safari/Chrome têm document.fonts; o else do portal não pode
 // depender disso, senão a página fica só com o cabeçalho.
 const {ids}=portalCtx({documentExtra:{fonts:{ready:Promise.resolve()}},fetchImpl:async(url)=>{
  if(url==='/info')return Response.json({title:'maceió',album:'maceió',shareUrl:'',albumShareUrl:'https://photos.app.goo.gl/abc123',albumState:'ready',chunk:4})
  return Response.json({off:8,size:8,state:'confirmado',album:'maceió',note:''})
 }})
 await settle()
 assert.equal(ids.portal.hidden,false,'portal visível com document.fonts presente')
 assert.equal(ids.event.textContent,'maceió','título do álbum preenchido')
 assert.equal(ids.loading.hidden,true,'carregando some após abrir')
})
