import test from 'node:test'
import assert from 'node:assert/strict'
import fs from 'node:fs'
import os from 'node:os'
import path from 'node:path'
import {spawn,execFileSync} from 'node:child_process'
import {setTimeout as wait} from 'node:timers/promises'
import {DatabaseSync} from 'node:sqlite'
test('PhotoHub HTTP + SQLite',async t=>{
 const root=fs.mkdtempSync(path.join(os.tmpdir(),'ph-'))
 const cli=root+'/fake', password='senha-teste-local',port=26000+Math.floor(Math.random()*8000)
 const env={...process.env,PH_HOME:root,PH_CLI:cli,PH_BACKUP:'1',PH_DELAY:'0',PH_PAIR_WAIT:'2',PORT:String(port),ADMIN_PORT:String(port+1)}
 fs.writeFileSync(cli,'#!'+process.execPath+'\n'+`
 const fs=require('fs'),a=process.argv.slice(2)
 if(a[1]==='--help'){console.log('--threads');process.exit()}
 if(a[0]==='creds'&&a[1]==='add'){const v=fs.readFileSync(0,'utf8').trim();if(v.length<20)process.exit(4);fs.writeFileSync(process.env.PH_HOME+'/creds-ok',String(v.length));console.log('ok');process.exit()}
 if(a[0]==='creds'&&a[1]==='list'){console.log('Credentials:');console.log('  * teste@example.com');process.exit()}
 if(a[0]!=='upload')process.exit(3)
 fs.appendFileSync(process.env.PH_HOME+'/cli-args.log',JSON.stringify(a)+String.fromCharCode(10))
 const paths=a.slice(1).filter(x=>x.startsWith('/'))
 if(!a.includes('--threads')||!a.includes('--no-tui')||paths.some(x=>!fs.existsSync(x)))process.exit(3)
 const f=process.env.PH_HOME+'/attempt'
 if(!fs.existsSync(f)){fs.writeFileSync(f,'1');process.exit(1)}
 const album=a.includes('--album')?a[a.indexOf('--album')+1]:null
 const base=x=>x.split('/').pop()
 const results=a.includes('--pair-live-photos')
  ?[{path:paths[0],paths,success:true,mediaKey:'live-key'}]
  :paths.map(x=>base(x).includes('remota')
    ?{path:x,success:false,skipped:true,skipCode:'remote-duplicate'}
    :{path:x,success:true,mediaKey:'key-'+base(x)})
 console.log('progresso do upload...')
 const albumJson=!album?undefined:(album==='ErroAlbum'||album==='AF1QipApagado')?{name:album,error:'album access denied'}:{name:album,itemsAdded:results.length,albumKeys:[album.startsWith('AF1Qip')?album:'AF1Qip'+album.replace(/\W/g,'')]}
 console.log(JSON.stringify({total:results.length,succeeded:results.filter(r=>r.success).length,failed:0,skipped:results.filter(r=>r.skipped).length,results,...(albumJson?{album:albumJson}:{})}))
 `,{mode:0o700})
 execFileSync(process.execPath,['server.mjs','password'],{env,input:password+'\n'})
 let child,key='',link='',id=''
 async function start(){
 child=spawn(process.execPath,['server.mjs'],{env,stdio:'inherit'})
 for(let i=0;i<80;i++){try{if((await fetch('http://127.0.0.1:'+port)).ok)return}catch{}await wait(50)}
 throw Error('Inicialização falhou')
 }
 async function stop(){if(child.exitCode===null&&!child.signalCode)await new Promise(resolve=>{child.once('exit',resolve);child.kill()})}
 t.after(async()=>{await stop();fs.rmSync(root,{recursive:true,force:true})})
 await start()
 async function call(url,b={},code=200,off=0){
 const a=url.startsWith('@')
 const r=await fetch('http://127.0.0.1:'+(port+Number(a))+'/'+url.replace('@',''),{method:'POST',headers:{'X-PH':'1','X-Link':link,Authorization:key,'X-Offset':String(off),'X-Id':id},body:Buffer.isBuffer(b)?b:JSON.stringify(b)})
 const j=await r.json();assert.equal(r.status,code,url+JSON.stringify(j.error));return j
 }
 const login=async()=>{key=(await call('@login',{password})).key}
 const buf=Buffer.alloc(2**21+30,42);buf.set([255,216,255])
 const meta={name:'viagem.jpg',size:buf.length}
 await t.test('autenticação, isolamento e convite',async()=>{
 await call('@dashboard',{},401);await call('@login',{password:'x'},401);await login()
 await call('@create',{title:'X',album:'AUTO',days:2,gb:1},400)
 const created=await call('@create',{title:'Viagem',album:'Viagem',days:2,gb:1})
 link=created.links[0].id;assert.equal(created.links[0].album,'Viagem')
 await call('dashboard',{},404)
 const info=await call('info');assert.equal(info.title,'Viagem');assert.equal(info.album,'Viagem')
 })
 await t.test('link do álbum compartilhado: validação, /info e migração',async()=>{
 const savedLink=link
 await call('@create',{title:'Share',album:'Share',shareUrl:'http://photos.app.goo.gl/abc',days:2,gb:1},400)
 await call('@create',{title:'Share',album:'Share',shareUrl:'https://photos.app.goo.gl/a b',days:2,gb:1},400)
 await call('@create',{title:'Share',album:'Share',shareUrl:'não é url',days:2,gb:1},400)
 await call('@create',{title:'Share',album:'Share',shareUrl:'https://photos.app.goo.gl/'+'a'.repeat(500),days:2,gb:1},400)
 await call('@create',{title:'Share',album:'Share',shareUrl:123,days:2,gb:1},400)
 const created=await call('@create',{title:'Share',album:'Share',shareUrl:' https://photos.app.goo.gl/abc123 ',days:2,gb:1})
 assert.equal(created.links[0].share_url,'https://photos.app.goo.gl/abc123','dashboard expõe share_url')
 link=created.links[0].id
 assert.equal((await call('info')).shareUrl,'https://photos.app.goo.gl/abc123','/info expõe shareUrl')
 const empty=await call('@create',{title:'Sem share',album:'',shareUrl:'',days:2,gb:1})
 assert.equal(empty.links[0].share_url,'','shareUrl vazio é aceito')
 link=empty.links[0].id
 assert.equal((await call('info')).shareUrl,'')
 // Migração: banco antigo sem a coluna ganha share_url sem perder os links.
 await stop()
 const db=new DatabaseSync(root+'/hub.sqlite')
 db.exec('ALTER TABLE links DROP COLUMN share_url');db.close()
 await start();await login()
 const dash=await call('@dashboard')
 assert.equal(dash.links.find(x=>x.title==='Viagem').album,'Viagem','migração preserva álbum')
 assert.equal(dash.links.find(x=>x.title==='Viagem').share_url,'','migração cria share_url vazio')
 link=savedLink
 assert.equal((await call('info')).shareUrl,'')
 })
 await t.test('extensão, assinatura e cota',async()=>{
 await call('start',{...meta,name:'a.exe'},400);await call('start',{...meta,size:2**31},507)
 id=(await call('start',{...meta,size:20})).id;await call('part',Buffer.alloc(20),415)
 })
 await t.test('retomada após reinício e ordem das partes',async()=>{
 id=(await call('start',meta)).id
 await call('part',buf.subarray(0,2**21));await call('part',buf.subarray(0,2**21),409)
 await stop();await start();await login()
 assert.equal((await call('status')).off,2**21)
 await call('part',buf.subarray(2**21),200,2**21)
 assert.deepEqual(fs.readFileSync(root+'/'+id),buf)
 })
 await t.test('repetição automática e confirmação pelo JSON do CLI',async()=>{
 let j
 for(let i=0;i<100;i++){j=(await call('@dashboard')).jobs[0];if(j.state==='confirmado')break;await wait(100)}
 assert.equal(j.tries,2);assert.equal(j.state,'confirmado');assert.equal(j.mediakey,'key-viagem.jpg')
 assert.ok(!fs.existsSync(root+'/'+id),'cópia local apagada após confirmar')
 const calls=fs.readFileSync(root+'/cli-args.log','utf8').trim().split('\n').map(JSON.parse)
 const last=calls.at(-1)
 assert.equal(last[last.indexOf('--album')+1],'Viagem')
 assert.equal(last[last.indexOf('--threads')+1],'4')
 assert.ok(last.some(x=>x.endsWith('/viagem.jpg')),'nome original preservado: '+last)
 const st=await call('status');assert.equal(st.state,'confirmado');assert.equal(st.album,'Viagem')
 })
 await t.test('login google pelo app companheiro',async()=>{
 const saved=key;key='';await call('@google-login',{token:'x'.repeat(40)},401);key=saved
 const r=await call('@google-login',{token:'oauth2_4/'+'x'.repeat(40)})
 assert.equal(r.account,'teste@example.com');assert.ok(!JSON.stringify(r).includes('oauth2_4'))
 assert.equal(fs.readFileSync(root+'/creds-ok','utf8'),'49')
 await call('@google-login',{token:'curto'},400)
 })
 const sendFile=async(name,content)=>{
 id=(await call('start',{name,size:content.length})).id
 await call('part',content)
 for(let i=0;i<150;i++){const j=(await call('@dashboard')).jobs.find(x=>x.id===id);if(['confirmado','revisar','falha','cópia'].includes(j.state))return j;await wait(100)}
 throw Error('job não concluiu: '+name+' enabled='+(await call('@dashboard')).enabled+' jobs='+JSON.stringify((await call('@dashboard')).jobs.map(j=>[j.name,j.state,j.tries]))+' cli='+(fs.existsSync(root+'/cli-args.log')?fs.readFileSync(root+'/cli-args.log','utf8'):'none'))
 }
 await t.test('formatos novos aceitos e inválido rejeitado',async()=>{
 const gif=Buffer.alloc(64,7);gif.write('GIF89a')
 assert.equal((await sendFile('anim.gif',gif)).state,'confirmado')
 const dng=Buffer.alloc(64,7);dng.set([0x49,0x49,0x2a,0])
 assert.equal((await sendFile('raw.dng',dng)).state,'confirmado')
 const mkv=Buffer.alloc(64,7);mkv.set([0x1a,0x45,0xdf,0xa3])
 assert.equal((await sendFile('video.mkv',mkv)).state,'confirmado')
 id=(await call('start',{name:'falso.gif',size:20})).id
 await call('part',Buffer.alloc(20),415)
 })
 await t.test('duplicado remoto confirma sem mediaKey',async()=>{
 const b=Buffer.alloc(64,9);b.set([255,216,255])
 const j=await sendFile('remota.jpg',b)
 assert.equal(j.state,'confirmado');assert.equal(j.note,'já estava no Google Fotos')
 })
 await t.test('erro de álbum vai para revisar e mantém cópia',async()=>{
 const created=await call('@create',{title:'Erro',album:'ErroAlbum',days:2,gb:1})
 const savedLink=link;link=created.links[0].id
 const b=Buffer.alloc(64,11);b.set([255,216,255])
 const j=await sendFile('album-erro.jpg',b)
 assert.equal(j.state,'revisar');assert.ok(fs.existsSync(root+'/'+id))
 link=savedLink
 })
 await t.test('live photo pareada sobe junta',async()=>{
 const heic=Buffer.alloc(64,13);heic.write('ftypheic',4)
 const mov=Buffer.alloc(64,14);mov.write('ftypqt  ',4)
 id=(await call('start',{name:'IMG_1.heic',size:heic.length})).id;await call('part',heic)
 const heicId=id
 const j=await sendFile('IMG_1.mov',mov)
 assert.equal(j.state,'confirmado')
 const hj=(await call('@dashboard')).jobs.find(x=>x.id===heicId)
 assert.equal(hj.state,'confirmado');assert.equal(hj.mediakey,'live-key')
 const calls=fs.readFileSync(root+'/cli-args.log','utf8').trim().split('\n').map(JSON.parse)
 const pair=calls.find(c=>c.includes('--pair-live-photos'))
 assert.ok(pair&&pair.some(x=>x.endsWith('/IMG_1.heic'))&&pair.some(x=>x.endsWith('/IMG_1.mov')),'par no mesmo upload')
 })
 await t.test('álbum reutilizado pela key entre links',async()=>{
 const created=await call('@create',{title:'Outro evento',album:' viagem ',days:2,gb:1})
 const savedLink=link;link=created.links[0].id
 const b=Buffer.alloc(64,31);b.set([255,216,255])
 const j=await sendFile('reuso.jpg',b)
 assert.equal(j.state,'confirmado')
 const calls=fs.readFileSync(root+'/cli-args.log','utf8').trim().split('\n').map(JSON.parse)
 const last=calls.at(-1)
 assert.equal(last[last.indexOf('--album')+1],'AF1QipViagem','segundo upload usa a key, não o nome')
 link=savedLink
 })
 await t.test('key de álbum apagado limpa e recria pelo nome',async()=>{
 const db=new DatabaseSync(root+'/hub.sqlite')
 db.prepare("UPDATE albums SET album_key='AF1QipApagado' WHERE name='viagem'").run();db.close()
 const b=Buffer.alloc(64,33);b.set([255,216,255])
 const j=await sendFile('recria.jpg',b)
 assert.equal(j.state,'confirmado')
 const calls=fs.readFileSync(root+'/cli-args.log','utf8').trim().split('\n').map(JSON.parse)
 const albumArgs=calls.map(c=>c.includes('--album')?c[c.indexOf('--album')+1]:null)
 assert.deepEqual(albumArgs.slice(-2),['AF1QipApagado','Viagem'])
 })
 await t.test('evento e álbum vazios: título padrão e sem álbum',async()=>{
 const created=await call('@create',{title:'',album:'',days:2,gb:1})
 const savedLink=link;link=created.links[0].id
 assert.equal(created.links[0].title,'Envio de fotos')
 assert.equal(created.links[0].album,'')
 const info=await call('info')
 assert.equal(info.title,'Envio de fotos');assert.equal(info.album,'')
 const b=Buffer.alloc(64,35);b.set([255,216,255])
 const j=await sendFile('biblioteca.jpg',b)
 assert.equal(j.state,'confirmado');assert.equal(j.note,'salvo no Google Fotos')
 const calls=fs.readFileSync(root+'/cli-args.log','utf8').trim().split('\n').map(JSON.parse)
 assert.ok(!calls.at(-1).includes('--album'),'upload sem --album')
 const st=await call('status');assert.equal(st.album,'')
 link=savedLink
 })
 await t.test('lote do mesmo álbum numa invocação só',async()=>{
 const created=await call('@create',{title:'Lote',album:'Lote',days:2,gb:1})
 const savedLink=link;link=created.links[0].id
 const png=seed=>{const b=Buffer.alloc(64,seed);b.set([0x89,0x50,0x4e,0x47,0x0d,0x0a,0x1a,0x0a]);return b}
 const jobs=[]
 for(let i=0;i<3;i++){
 const content=png(40+i)
 id=(await call('start',{name:'lote'+i+'.png',size:content.length})).id
 jobs.push({id,content})
 }
 for(const j of jobs){id=j.id;await call('part',j.content)}
 for(const j of jobs){
 let done
 for(let i=0;i<150;i++){done=(await call('@dashboard')).jobs.find(x=>x.id===j.id);if(done.state==='confirmado')break;await wait(100)}
 assert.equal(done.state,'confirmado')
 }
 const calls=fs.readFileSync(root+'/cli-args.log','utf8').trim().split('\n').map(JSON.parse)
 const lote=calls.filter(c=>c.some(x=>x.includes('/lote')))
 assert.equal(lote.length,1,'uma invocação para os 3 arquivos')
 assert.equal(lote[0].filter(x=>x.startsWith('/')).length,3)
 link=savedLink
 })
 await t.test('dispositivo, cancelamento e reativação',async()=>{
 const b=Buffer.alloc(64,21);b.set([255,216,255])
 id=(await call('start',{name:'cancelar.jpg',size:buf.length,deviceId:'dev-teste-123',deviceName:'iPhone · Safari'})).id
 await call('part',buf.subarray(0,2**21))
 let dash=await call('@dashboard')
 let j=dash.jobs.find(x=>x.id===id)
 assert.equal(j.device_id,'dev-teste-123');assert.equal(j.device_name,'iPhone · Safari')
 assert.equal(j.off,2**21)
 const cancelled=await call('cancel');assert.equal(cancelled.cancelled,true)
 assert.ok(!fs.existsSync(root+'/'+id),'parcial apagado no cancelamento')
 dash=await call('@dashboard');assert.ok(!dash.jobs.some(x=>x.id===id))
 await call('cancel',{},404)
 // Confirmado não cancela mais.
 const done=await sendFile('confirmado.jpg',b);id=done.id
 await call('cancel',{},409)
 // Apelido do dispositivo persiste sem trocar o nome fixo.
 dash=await call('@device-nickname',{id:'dev-teste-123',nickname:'Meu iPhone'})
 assert.equal(dash.devices.find(x=>x.id==='dev-teste-123').nickname,'Meu iPhone')
 assert.equal(dash.devices.find(x=>x.id==='dev-teste-123').name,'iPhone · Safari')
 // Revogar -> reativar pelo prazo restante; excluir não apaga jobs.
 const created=await call('@create',{title:'Temp',days:2,gb:1})
 const temp=created.links[0].id
 await call('@revoke',{id:temp})
 dash=await call('@reactivate',{id:temp})
 assert.equal(dash.links.find(x=>x.id===temp).active,1)
 assert.ok(dash.links.find(x=>x.id===temp).expires>Date.now()/1000+86400)
 await call('@delete-link',{id:temp})
 dash=await call('@dashboard')
 assert.ok(!dash.links.some(x=>x.id===temp))
 assert.ok(dash.jobs.some(x=>x.name==='confirmado.jpg'))
 })
 await t.test('deduplicação e revogação',async()=>{
 id=(await call('start',meta)).id
 await call('part',buf.subarray(0,2**21));await call('part',buf.subarray(2**21),200,2**21)
 assert.ok(!fs.existsSync(root+'/'+id))
 await call('@revoke',{id:link});await call('info',{},403)
 })
})
