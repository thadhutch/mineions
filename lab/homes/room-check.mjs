// Check the actual saved room independently of the blueprint walkability score.
import fs from 'node:fs'
import assert from 'node:assert/strict'
import {roomAccess} from '../../studio/atelier/access.js'
const lab=process.argv[2]
assert(/^homes-[A-Za-z0-9]{6}$/.test(lab))
const read=f=>fs.readFileSync(new URL('../../runtime/'+lab+'/plugins/Workshop/'+f,import.meta.url),'utf8')
const [{team:{room}}]=JSON.parse(read('studio.html').match(/const artists=(.*)\n/)[1])
const [x,z,X,Z,y]=room
const cells=JSON.parse(read('Alder.scan')).map(([x,y,z,data])=>({
  x,y,z,id:data.split('[')[0].slice(10),state:Object.fromEntries([...data.matchAll(/(\w+)=([\w-]+)/g)].map(m=>m.slice(1)))
}))
const inside=b=>b.x>x&&b.x<X&&b.z>z&&b.z<Z&&b.y>=y&&b.y<=y+4
const targets=JSON.parse(read('Alder.json')).filter(inside)
const missing=JSON.parse(read('Alder.missing')).filter(([x,y,z])=>inside({x,y,z}))
const extra=cells.filter(b=>inside(b)&&!targets.some(t=>t.x===b.x&&t.y===b.y&&t.z===b.z))
console.log('Interior including floor:',targets.length-missing.length,'of',targets.length,{missing,extra})
console.log('Saved room',roomAccess(cells,room))
const plan=JSON.parse(read('Alder.json'))
const expected=new Set(plan.map(b=>[b.x,b.y,b.z].join()))
const added=cells.filter(b=>b.y>=0&&!expected.has([b.x,b.y,b.z].join())&&
  !(b.y===0&&b.z<=-12&&['grass_block','dirt'].includes(b.id)))
console.log('Other above-ground additions outside target positions:',added.length,added.slice(0,8))
