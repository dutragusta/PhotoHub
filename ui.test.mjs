import vm from 'node:vm'
import fs from 'node:fs'
import test from 'node:test'
import assert from 'node:assert/strict'
class Element {
 constructor(){this.children=[]}
 append(...children){this.children.push(...children)}
 get firstChild(){return this.children[0]}
 querySelector(){return this.firstChild.firstChild}
}
test('Cliente retoma após resposta perdida e separa arquivos com metadados iguais',async()=>{
 const ids={},storage=new Map(),parts=[],files=[],starts=[]
 let lose=true
 const ctx=vm.createContext({document:{documentElement:{dataset:{mode:'portal'}},createElement:()=>new Element(),getElementById:id=>ids[id]??=new Element()},location:{hash:'#abc'},sessionStorage:{},localStorage:{setItem:(k,v)=>storage.set(k,v),getItem:k=>storage.get(k),removeItem:k=>storage.delete(k)},Blob,crypto,AbortSignal,setTimeout:f=>f(),fetch:async(url,opts)=>{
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
 const ctx=vm.createContext({document:{documentElement:{dataset:{mode:'portal'}},createElement:()=>new Element(),getElementById:id=>ids[id]??=new Element()},location:{hash:'#abc'},sessionStorage:{},localStorage:{setItem:(k,v)=>storage.set(k,v),getItem:k=>storage.get(k),removeItem:k=>storage.delete(k)},Blob,crypto:{},AbortSignal,setTimeout:f=>f(),fetch:async(url,opts)=>{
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
 storage.set('ph-uploads:abc',JSON.stringify([{id:'9',name:'antes.jpg',size:8,ts:Date.now()}]))
 const ctx=vm.createContext({document:{documentElement:{dataset:{mode:'portal'}},createElement:()=>new Element(),getElementById:id=>ids[id]??=new Element()},location:{hash:'#abc'},sessionStorage:{},localStorage:{setItem:(k,v)=>storage.set(k,v),getItem:k=>storage.get(k),removeItem:k=>storage.delete(k)},Blob,crypto:{},AbortSignal,setTimeout:f=>f(),fetch:async(url)=>{
 if(url==='/info')return Response.json({title:'Viagem',album:'Viagem',chunk:4})
 return Response.json({off:8,size:8,state:'confirmado',album:'Viagem',note:'salvo no álbum'})
 }})
 vm.runInContext(fs.readFileSync('app.js','utf8'),ctx)
 await new Promise(r=>setImmediate(r));await new Promise(r=>setImmediate(r))
 const uploads=ids.uploads
 assert.equal(uploads.children.length,1,'card recriado ao carregar')
 const status=uploads.children[0].children[0].children[0]
 assert.match(status.textContent,/Salvo no álbum Viagem/)
})
