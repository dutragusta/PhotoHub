import vm from 'node:vm'
import fs from 'node:fs'
import test from 'node:test'
import assert from 'node:assert/strict'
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

function portalCtx({storage=new Map(),fetchImpl,ua=''}={}){
 const ids={}
 const ctx=vm.createContext({document:{documentElement:{dataset:{mode:'portal'}},createElement:tag=>new Element(tag),getElementById:id=>ids[id]??=new Element()},location:{hash:'#abc'},sessionStorage:{},localStorage:{setItem:(k,v)=>storage.set(k,v),getItem:k=>storage.get(k),removeItem:k=>storage.delete(k)},Blob,crypto:{},URL:fakeURL,AbortSignal,setTimeout:f=>f(),navigator:{userAgent:ua},fetch:fetchImpl})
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
