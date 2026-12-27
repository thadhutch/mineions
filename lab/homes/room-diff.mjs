// Verify that selected interior changes survived construction, including removals.
import assert from 'node:assert/strict'
import {readFileSync} from 'node:fs'
const [lab,id]=process.argv.slice(2)
assert(/^homes-[a-zA-Z0-9]{6}$/.test(lab)&&['croft','inn'].includes(id))
const read=f=>JSON.parse(readFileSync(new URL('../../'+f,import.meta.url)))
const key=b=>[b.x,b.y,b.z].join()
const map=m=>new Map(m.cells.map(b=>[key(b),b]))
const earlier=map(read('examples/window-trial/'+(id==='croft'?'alder':'willow')+'.json'))
const folder=process.argv[4]==='--sequence'?'room-sequence':'room-studies'
const target=map(read('examples/'+folder+'/'+id+'.json'))
const data='runtime/'+lab+'/plugins/Workshop/Alder.'
const scan=new Map(read(data+'scan').map(([x,y,z,v])=>[[x,y,z].join(),v]))
const plan=read(data+'json')
assert.equal(plan.length,[...target.values()].filter(b=>!b.natural).length)
for(const b of plan){
 const t=target.get(key(b))
 assert.equal(t.id,b.id)
 assert.deepEqual(t.state,b.state)
}
const same=(a,b)=>a?.id===b?.id&&JSON.stringify(a?.state)===JSON.stringify(b?.state)
const changes=[...new Set([...target.keys(),...earlier.keys()])].filter(k=>!same(earlier.get(k),target.get(k)))
const gaps=[]
for(const k of changes){
 const b=target.get(k)??{id:'air',state:{}}
 const raw=scan.get(k)??'minecraft:air'
 const props=Object.fromEntries([...raw.matchAll(/(\w+)=([\w-]+)/g)].map(m=>[m[1],m[2]]))
 if(raw.split('[')[0]!=='minecraft:'+b.id||Object.entries(b.state).some(([p,v])=>String(v)!==props[p]))
   gaps.push([k,b.id,raw])
}
console.log({id,changes:changes.length,matched:changes.length-gaps.length,gaps})
