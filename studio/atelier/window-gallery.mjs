import {readFileSync,writeFileSync,mkdirSync} from 'node:fs'
import {join} from 'node:path'
import assert from 'node:assert/strict'
import {walkMap} from './walk.js'
import {windowReview} from './windows.js'
const read=f=>readFileSync(f,'utf8')
const here=f=>new URL(f,import.meta.url)
const output=here('../../examples/window-trial/')
mkdirSync(output,{recursive:true})
const models=[2,4].map(i=>{
 const load=name=>JSON.parse(read(join(process.argv[2],String(i),name+'.json')))
 const {round,agent}=load('passed')
 const old=load('round-0.plot'),model=load('round-'+round+'.plot')
 const report=load('round-'+round+'.report'),{issues,views}=windowReview(model.cells)
 assert(!issues.length&&!views.length&&!report.issues.length)
 const {access}=walkMap(model.cells)
 assert(access.length&&access.every(a=>a.reachable))
 const count=m=>m.cells.filter(b=>b.id==='glass_pane').length
 const summary={name:model.meta.name,agent,round,before:count(old),after:count(model),fixtures:access.length}
 console.log(summary)
 writeFileSync(new URL(agent.toLowerCase()+'.json',output),JSON.stringify({...model,summary}))
 return {...summary,sets:[old.cells,model.cells]}
})
const html=read(here('window-gallery.html')).replace('/* engine */',()=>read(here('../render.js')).replace(/^export /gm,''))
 .replace('/* data */',()=>JSON.stringify(models).replaceAll('<','\\u003c'))
writeFileSync(new URL('index.html',output),html)
