import test from 'node:test'
import assert from 'node:assert/strict'
import fs from 'node:fs'
import os from 'node:os'
import path from 'node:path'
import {spawn,execFileSync} from 'node:child_process'
import {setTimeout as wait} from 'node:timers/promises'
import {DatabaseSync} from 'node:sqlite'
import crypto from 'node:crypto'
test('PhotoHub HTTP + SQLite',async t=>{
 const root=fs.mkdtempSync(path.join(os.tmpdir(),'ph-'))
 const cli=root+'/fake', password='senha-teste-local',port=26000+Math.floor(Math.random()*8000)
 const env={...process.env,PH_HOME:root,PH_CLI:cli,PH_BACKUP:'1',PH_DELAY:'0',PH_PAIR_WAIT:'2',PORT:String(port),ADMIN_PORT:String(port+1)}
 fs.writeFileSync(cli,'#!'+process.execPath+'\n'+`
 const fs=require('fs'),a=process.argv.slice(2)
 if(a[1]==='--help'){console.log('--threads');process.exit()}
 if(a[0]==='creds'&&a[1]==='add'){const v=fs.readFileSync(0,'utf8').trim();if(v.length<20)process.exit(4);fs.writeFileSync(process.env.PH_HOME+'/creds-ok',String(v.length));console.log('ok');process.exit()}
 if(a[0]==='creds'&&a[1]==='list'){console.log('Credentials:');console.log('  * teste@example.com');process.exit()}
 if(a[0]==='album'&&a[1]==='create'){fs.appendFileSync(process.env.PH_HOME+'/album-create.log',JSON.stringify(a)+String.fromCharCode(10));if(a[2]==='ErroAlbum'){console.error('Error: creating album: album access denied');process.exit(1)}console.log(JSON.stringify({albumKey:'AF1Qip'+a[2].replace(/\W/g,''),album:a[2]}));process.exit()}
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
 // Álbum criado ao criar o link (antes de qualquer upload), mas sem
 // link público colado: estado unshared e NENHUMA URL privada para o
 // convidado (a /album/... dá 404 sem login). A URL privada fica só
 // no dashboard (album_url, para o dono abrir/compartilhar).
 let albumLink
 for(let i=0;i<50;i++){albumLink=(await call('@dashboard')).links.find(x=>x.title==='Viagem');if(albumLink.album_state==='unshared')break;await wait(100)}
 assert.equal(albumLink.album_state,'unshared','álbum criado sem link público = unshared')
 assert.equal(albumLink.album_share_url,'','sem link público, nada para o convidado')
 assert.equal(albumLink.album_url,'https://photos.google.com/album/AF1QipViagem','URL privada só no painel do dono')
 const info2=await call('info')
 assert.equal(info2.albumState,'unshared');assert.equal(info2.albumShareUrl,'');assert.equal(info2.shareUrl,'')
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
 // Álbum já criado, ainda sem link público: /info NÃO expõe a URL
 // privada (convidado sem login receberia 404).
 const infoMig=await call('info')
 assert.equal(infoMig.shareUrl,'');assert.equal(infoMig.albumState,'unshared')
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
 assert.equal(last[last.indexOf('--album')+1],'AF1QipViagem','upload usa a key do álbum criado na criação do link')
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
 await t.test('editar link preserva token/jobs e share_url longo mapeia a key',async()=>{
 const before=(await call('@dashboard')).links.find(x=>x.id===link)
 const jobsBefore=(await call('@dashboard')).jobs.filter(j=>j.link===link).length
 assert.ok(jobsBefore>0,'link já tem jobs para preservar')
 // Validações iguais às da criação + link inexistente.
 await call('@edit',{id:link,title:'X',album:'AUTO',days:null,gb:1},400)
 await call('@edit',{id:link,title:'X',album:'Manual',days:0,gb:1},400)
 await call('@edit',{id:link,title:'X',album:'Manual',days:366,gb:1},400)
 await call('@edit',{id:link,title:'X',album:'Manual',days:null,gb:101},400)
 await call('@edit',{id:link,title:'X',album:'Manual',days:null,gb:1,shareUrl:'http://photos.google.com/album/AF1QipManual123'},400)
 await call('@edit',{id:'nao-existe',title:'X',album:'Manual',days:null,gb:1},404)
 const edited=await call('@edit',{id:link,title:'Viagem editada',album:'Manual',days:null,gb:2,shareUrl:'https://photos.google.com/album/AF1QipManual123'})
 const after=edited.links.find(x=>x.id===link)
 assert.ok(after,'token do link preservado na edição')
 assert.equal(after.title,'Viagem editada');assert.equal(after.album,'Manual')
 assert.equal(after.expires,before.expires,'days vazio mantém a validade')
 assert.equal(after.cap,2*2**30)
 assert.match(edited.notice,/URL privada do álbum guardada/,'URL /album/ avisa que é privada')
 assert.match(edited.notice,/NÃO vai para o convidado/)
 assert.equal(edited.jobs.filter(j=>j.link===link).length,jobsBefore,'jobs antigos preservados')
 const info=await call('info')
 assert.equal(info.title,'Viagem editada');assert.equal(info.album,'Manual')
 assert.equal(info.shareUrl,'','URL privada salva não vai para o convidado')
 assert.equal(info.albumState,'unshared','link com URL privada cai em unshared')
 // Upload seguinte vai para o álbum manual existente, pela key extraída.
 const b=Buffer.alloc(64,51);b.set([255,216,255])
 assert.equal((await sendFile('manual.jpg',b)).state,'confirmado')
 const calls=fs.readFileSync(root+'/cli-args.log','utf8').trim().split('\n').map(JSON.parse)
 assert.equal(calls.at(-1)[calls.at(-1).indexOf('--album')+1],'AF1QipManual123','upload usa a key do share_url, não cria álbum novo')
 // Editar com dias preenchido conta a partir de hoje.
 const renewed=await call('@edit',{id:link,title:'Viagem editada',album:'Manual',days:10,gb:2,shareUrl:'https://photos.google.com/album/AF1QipManual123'})
 assert.ok(renewed.links.find(x=>x.id===link).expires>Date.now()/1000+9*86400)
 })
 await t.test('extração de key: variantes, link curto avisa sem mapear',async()=>{
 const albumKeyOf=name=>{
 const db=new DatabaseSync(root+'/hub.sqlite',{readOnly:true})
 const row=db.prepare('SELECT album_key FROM albums WHERE name=?').get(name)
 db.close();return row?.album_key||null
 }
 // /share/AF1Qip...?key=... também traz a key no caminho.
 const share=await call('@create',{title:'ShareKey',album:'ShareKey',shareUrl:'https://photos.google.com/share/AF1QipShareKey9?key=abc123',days:2,gb:1})
 assert.equal(share.notice,'')
 assert.equal(albumKeyOf('sharekey'),'AF1QipShareKey9')
 // /u/0/album/AF1Qip... idem.
 const u0=await call('@create',{title:'U0',album:'U0Album',shareUrl:'https://photos.google.com/u/0/album/AF1QipU0Key',days:2,gb:1})
 assert.match(u0.notice,/URL privada/);assert.equal(albumKeyOf('u0album'),'AF1QipU0Key')
 // Link curto: aviso claro e nenhum mapeamento inventado.
 const curto=await call('@create',{title:'Curto',album:'Curto',shareUrl:'https://photos.app.goo.gl/abc123',days:2,gb:1})
 assert.match(curto.notice,/link público/)
 assert.match(curto.notice,/OUTRO álbum/)
 assert.equal(albumKeyOf('curto'),null,'link curto não mapeia key')
 // URL longa sem key e host errado também avisam sem mapear.
 const semKey=await call('@create',{title:'SemKey',album:'SemKey',shareUrl:'https://photos.google.com/album/12345',days:2,gb:1})
 assert.match(semKey.notice,/URL privada/);assert.equal(albumKeyOf('semkey'),null)
 const hostErrado=await call('@create',{title:'Host',album:'HostErrado',shareUrl:'https://example.com/album/AF1QipFake',days:2,gb:1})
 assert.match(hostErrado.notice,/não é um link público/);assert.equal(albumKeyOf('hosterrado'),null)
 // Sem álbum nomeado, share_url curto não gera aviso (só serve p/ ver).
 const semAlbum=await call('@create',{title:'SoVer',album:'',shareUrl:'https://photos.app.goo.gl/xyz',days:2,gb:1})
 assert.equal(semAlbum.notice,'')
 // Editar link encerrado: salva, mas continua encerrado.
 const temp=curto.links[0].id
 await call('@revoke',{id:temp})
 const editedClosed=await call('@edit',{id:temp,title:'Curto editado',album:'Curto',days:null,gb:3,shareUrl:'https://photos.google.com/album/AF1QipCurtoKey'})
 const closed=editedClosed.links.find(x=>x.id===temp)
 assert.equal(closed.title,'Curto editado');assert.equal(closed.active,0,'encerrado continua encerrado após editar')
 assert.equal(albumKeyOf('curto'),'AF1QipCurtoKey','edição com URL longa mapeia a key')
 })
 await t.test('link automático do álbum, nome repetido e renomear mantendo destino',async()=>{
 const savedLink=link
 const albumKeyOf=name=>{
 const db=new DatabaseSync(root+'/hub.sqlite',{readOnly:true})
 const row=db.prepare('SELECT album_key FROM albums WHERE name=?').get(name)
 db.close();return row?.album_key||null
 }
 // Álbum preenchido sem key ainda: nenhum link automático (nada quebra).
 const created=await call('@create',{title:'Auto',album:'AutoLink',days:2,gb:1})
 assert.equal(created.notice,'')
 assert.equal(created.links[0].album_url,'','sem key, dashboard sem album_url')
 link=created.links[0].id
 assert.equal((await call('info')).shareUrl,'','antes do 1º upload, sem link automático')
 // Álbum criado e key guardada, sem link público: unshared, /status e
 // /info sem URL para o convidado; URL privada só no painel do dono.
 const b1=Buffer.alloc(64,61);b1.set([255,216,255])
 assert.equal((await sendFile('auto1.jpg',b1)).state,'confirmado')
 const autoUrl='https://photos.google.com/album/AF1QipAutoLink'
 const stAuto=await call('status')
 assert.equal(stAuto.shareUrl,'','/status não expõe URL privada ao convidado')
 assert.equal(stAuto.albumState,'unshared')
 assert.equal((await call('info')).shareUrl,'')
 const dashAuto=(await call('@dashboard')).links.find(x=>x.id===link)
 assert.equal(dashAuto.album_url,autoUrl,'painel do dono tem a URL privada')
 assert.equal(dashAuto.album_share_url,'')
 assert.equal(dashAuto.album_state,'unshared')
 // Colar o link público: vira ready e o convite ganha o botão.
 const pasted=await call('@edit',{id:link,title:'Auto',album:'AutoLink',days:null,gb:1,shareUrl:'https://photos.app.goo.gl/manual1'})
 assert.equal(pasted.notice,'','link público com álbum conhecido não gera aviso')
 const infoReady=await call('info')
 assert.equal(infoReady.shareUrl,'https://photos.app.goo.gl/manual1','link público vai para o convidado')
 assert.equal(infoReady.albumState,'ready','álbum + link público = ready')
 await call('@edit',{id:link,title:'Auto',album:'AutoLink',days:null,gb:1,shareUrl:''})
 const infoUnshared=await call('info')
 assert.equal(infoUnshared.shareUrl,'','sem link público, volta a não expor nada')
 assert.equal(infoUnshared.albumState,'unshared')
 // Nome de álbum repetido: aviso informativo de mesmo destino, sem bloquear.
 const dup=await call('@create',{title:'Auto2',album:'autolink',days:2,gb:1})
 assert.match(dup.notice,/MESMO álbum/)
 const dupLink=dup.links[0].id
 // Álbum vazio: nenhum link automático.
 const empty=await call('@create',{title:'SemAlbumAuto',album:'',days:2,gb:1})
 link=empty.links[0].id
 assert.equal((await call('info')).shareUrl,'','álbum vazio = sem link automático')
 // Renomear mantém a key/destino e não quebra o outro link do nome antigo.
 link=created.links[0].id
 const renamed=await call('@edit',{id:link,title:'Auto',album:'Renomeado',days:null,gb:1,shareUrl:''})
 assert.match(renamed.notice,/mesmo destino/)
 assert.match(renamed.notice,/título lá dentro não muda/)
 assert.equal(albumKeyOf('renomeado'),'AF1QipAutoLink','key copiada para o novo nome')
 assert.equal(albumKeyOf('autolink'),'AF1QipAutoLink','mapeamento antigo preservado')
 assert.equal((await call('info')).shareUrl,'','link renomeado segue sem expor URL privada')
 const b2=Buffer.alloc(64,62);b2.set([255,216,255])
 assert.equal((await sendFile('auto2.jpg',b2)).state,'confirmado')
 let calls=fs.readFileSync(root+'/cli-args.log','utf8').trim().split('\n').map(JSON.parse)
 assert.equal(calls.at(-1)[calls.at(-1).indexOf('--album')+1],'AF1QipAutoLink','upload pós-renomear usa a mesma key')
 link=dupLink
 const b3=Buffer.alloc(64,63);b3.set([255,216,255])
 assert.equal((await sendFile('auto3.jpg',b3)).state,'confirmado')
 calls=fs.readFileSync(root+'/cli-args.log','utf8').trim().split('\n').map(JSON.parse)
 assert.equal(calls.at(-1)[calls.at(-1).indexOf('--album')+1],'AF1QipAutoLink','outro link do nome antigo continua no mesmo álbum')
 link=savedLink
 })
 await t.test('/check: duplicada com prova, sem bytes e sem cota; sem prova não marca',async()=>{
 const sha=b=>crypto.createHash('sha256').update(b).digest('hex')
 const dashBefore=await call('@dashboard')
 const linkBefore=dashBefore.links.find(x=>x.id===link)
 const proof=dashBefore.jobs.find(j=>j.name==='viagem.jpg'&&j.state==='confirmado')
 assert.ok(proof&&proof.mediakey,'job-prova confirmado com mediakey')
 const jobsBefore=dashBefore.jobs.length
 // Com prova (mediakey): marca duplicado sem subir bytes.
 const dup=await call('check',{name:'viagem-copia.jpg',size:buf.length,hash:sha(buf),deviceId:'dev-check-123',deviceName:'Android · Chrome'})
 assert.equal(dup.duplicate,true);assert.equal(dup.state,'duplicado')
 assert.equal(dup.album,'Manual');assert.equal(dup.shareUrl,'','duplicada não expõe URL privada');assert.equal(dup.albumState,'unshared')
 assert.ok(!fs.existsSync(root+'/'+dup.id),'nenhum byte gravado para a duplicada')
 let dash=await call('@dashboard')
 const dupJob=dash.jobs.find(j=>j.id===dup.id)
 assert.equal(dupJob.state,'duplicado');assert.equal(dupJob.note,proof.id,'note = id do job-prova')
 assert.equal(dupJob.off,buf.length);assert.equal(dupJob.device_id,'dev-check-123')
 const db1=new DatabaseSync(root+'/hub.sqlite',{readOnly:true})
 assert.equal(db1.prepare('SELECT digest FROM jobs WHERE id=?').get(dup.id).digest,null,'digest NULL (índice único)')
 db1.close()
 // Não consome cota: arquivos/bytes do link iguais aos de antes.
 const linkAfter=dash.links.find(x=>x.id===link)
 assert.equal(linkAfter.files,linkBefore.files,'duplicada não conta como arquivo na cota')
 assert.equal(linkAfter.used,linkBefore.used,'duplicada não conta bytes na cota')
 // Repetir o /check continua apontando para a prova original.
 const dup2=await call('check',{name:'viagem.jpg',size:buf.length,hash:sha(buf)})
 assert.equal(dup2.duplicate,true)
 dash=await call('@dashboard')
 assert.equal(dash.jobs.find(j=>j.id===dup2.id).note,proof.id)
 // Sem prova: duplicate:false e nenhum job novo.
 const unknown=Buffer.alloc(64,77);unknown.set([255,216,255])
 assert.deepEqual(await call('check',{name:'nova.jpg',size:unknown.length,hash:sha(unknown)}),{duplicate:false})
 // Tamanho diferente do job-prova também não marca.
 assert.deepEqual(await call('check',{name:'viagem.jpg',size:buf.length+1,hash:sha(buf)}),{duplicate:false})
 // Validações iguais às do /start + hash sha256 hex minúsculo.
 await call('check',{name:'a.exe',size:64,hash:sha(unknown)},400)
 await call('check',{name:'a.jpg',size:5,hash:sha(unknown)},400)
 await call('check',{name:'a.jpg',size:64,hash:sha(unknown).toUpperCase()},400)
 await call('check',{name:'a.jpg',size:64,hash:'xyz'},400)
 await call('check',{name:'a.jpg',size:64},400)
 // Prova fraca não marca: duplicado/cópia com digest, confirmado sem
 // mediakey e sem note de duplicado remoto. Prova forte alternativa:
 // confirmado note='já estava no Google Fotos' mesmo sem mediakey.
 const db=new DatabaseSync(root+'/hub.sqlite')
 const insert=(id2,state,note,mediakey,content)=>db.prepare(
  'INSERT INTO jobs(id,link,name,size,off,state,updated,digest,note,mediakey,device_id,device_name) VALUES(?,?,?,?,?,?,?,?,?,?,?,?)')
  .run(id2,link,id2,content.length,content.length,state,Math.floor(Date.now()/1000),sha(content),note,mediakey,'dev-sintetico-1','Sintético')
 const cDup=Buffer.alloc(64,81),cCopia=Buffer.alloc(64,82),cSemProva=Buffer.alloc(64,83),cRemota=Buffer.alloc(64,84)
 insert('sint-duplicado.jpg','duplicado','qualquer','key-x',cDup)
 insert('sint-copia.jpg','cópia','limpo','key-x',cCopia)
 insert('sint-sem-prova.jpg','confirmado','salvo no álbum','',cSemProva)
 insert('sint-remota.jpg','confirmado','já estava no Google Fotos',null,cRemota)
 db.close()
 for(const c of [cDup,cCopia,cSemProva])
  assert.deepEqual(await call('check',{name:'x.jpg',size:c.length,hash:sha(c)}),{duplicate:false},'sem prova real não marca')
 const remota=await call('check',{name:'remota2.jpg',size:cRemota.length,hash:sha(cRemota)})
 assert.equal(remota.duplicate,true,'note de duplicado remoto confirmado é prova')
 dash=await call('@dashboard')
 assert.equal(dash.jobs.find(j=>j.id===remota.id).note,'sint-remota.jpg')
 // Histórico por link confere com o banco, pela definição documentada.
 const db2=new DatabaseSync(root+'/hub.sqlite',{readOnly:true})
 const expected={
 confirmedFiles:db2.prepare("SELECT count(*) n FROM jobs WHERE link=? AND state='confirmado'").get(link).n,
 devices:db2.prepare("SELECT count(DISTINCT device_id) n FROM jobs WHERE link=? AND state!='expirado' AND device_id IS NOT NULL AND device_id!=''").get(link).n,
 savedBytes:db2.prepare("SELECT coalesce(sum(size),0) n FROM jobs WHERE link=? AND state='confirmado'").get(link).n,
 lastAt:db2.prepare('SELECT max(updated) n FROM jobs WHERE link=?').get(link).n}
 db2.close()
 assert.deepEqual(dash.links.find(x=>x.id===link).history,expected)
 assert.ok(expected.confirmedFiles>0&&expected.devices>=2&&expected.savedBytes>0&&expected.lastAt>0)
 // Link novo, sem jobs: histórico zerado com lastAt null.
 const fresh=await call('@create',{title:'HistoricoVazio',album:'',days:2,gb:1})
 assert.deepEqual(fresh.links[0].history,{confirmedFiles:0,devices:0,savedBytes:0,lastAt:null})
 assert.ok(dash.jobs.length>jobsBefore)
 })
 await t.test('deduplicação e revogação',async()=>{
 id=(await call('start',meta)).id
 await call('part',buf.subarray(0,2**21));await call('part',buf.subarray(2**21),200,2**21)
 assert.ok(!fs.existsSync(root+'/'+id))
 await call('@revoke',{id:link});await call('info',{},403)
 })
})
