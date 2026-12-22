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
 const env={...process.env,PH_HOME:root,PH_CLI:cli,PH_BACKUP:'1',PH_DELAY:'0',PORT:String(port),ADMIN_PORT:String(port+1)}
 fs.writeFileSync(cli,'#!'+process.execPath+'\n'+`
 const fs=require('fs'),a=process.argv.slice(2)
 if(a[1]==='--help'){console.log('--threads');process.exit()}
 if(a[0]==='creds'&&a[1]==='add'){const v=fs.readFileSync(0,'utf8').trim();if(v.length<20)process.exit(4);fs.writeFileSync(process.env.PH_HOME+'/creds-ok',String(v.length));console.log('ok');process.exit()}
 if(a[0]==='creds'&&a[1]==='list'){console.log('Credentials:');console.log('  * teste@example.com');process.exit()}
 if(a[0]!=='upload'||a[2]!=='--threads'||a[3]!=='1'||!fs.existsSync(a[1]))process.exit(3)
 const f=process.env.PH_HOME+'/attempt'
 if(!fs.existsSync(f)){fs.writeFileSync(f,'1');process.exit(1)}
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
 link=(await call('@create',{title:'Viagem',days:2,gb:1})).links[0].id
 await call('dashboard',{},404);assert.equal((await call('info')).title,'Viagem')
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
 await t.test('repetição automática, retenção e limpeza',async()=>{
 let j
 for(let i=0;i<65;i++){j=(await call('@dashboard')).jobs[0];if(j.state==='revisar')break;await wait(100)}
 assert.equal(j.tries,2);assert.equal(j.state,'revisar');assert.ok(fs.existsSync(root+'/'+id))
 await call('@confirm',{id});assert.ok(!fs.existsSync(root+'/'+id))
 })
 await t.test('login google pelo app companheiro',async()=>{
 const saved=key;key='';await call('@google-login',{token:'x'.repeat(40)},401);key=saved
 const r=await call('@google-login',{token:'oauth2_4/'+'x'.repeat(40)})
 assert.equal(r.account,'teste@example.com');assert.ok(!JSON.stringify(r).includes('oauth2_4'))
 assert.equal(fs.readFileSync(root+'/creds-ok','utf8'),'49')
 await call('@google-login',{token:'curto'},400)
 })
 await t.test('deduplicação e revogação',async()=>{
 id=(await call('start',meta)).id
 await call('part',buf.subarray(0,2**21));await call('part',buf.subarray(2**21),200,2**21)
 assert.ok(!fs.existsSync(root+'/'+id))
 await call('@revoke',{id:link});await call('info',{},403)
 })
})
