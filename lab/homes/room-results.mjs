import {readFileSync,writeFileSync,copyFileSync,mkdirSync} from 'node:fs'
import assert from 'node:assert/strict'
const read=p=>readFileSync(new URL(p,import.meta.url),'utf8')
const sequence=process.argv[2]==='--sequence'
const folder=sequence?'room-sequence':'room-studies'
const output=new URL('../../examples/'+folder+'/',import.meta.url)
mkdirSync(output,{recursive:true})
const homes=process.argv.slice(sequence?3:2).map((lab,i)=>{
 assert(/^homes-[A-Za-z0-9]{6}$/.test(lab))
 const d='../../runtime/'+lab+'/',id=i?'inn':'croft'
 const original=JSON.parse(read('../../examples/'+folder+'/'+id+'.json'))
 const [target,world]=JSON.parse(read(d+'trial.html').match(/const \{designs,jury\}=(.*)\n/)[1]).designs
 const {complete,temporary,extras,missing}=JSON.parse(read(d+'inspection.json'))
 assert.equal(original.meta.name,target.meta.name)
 assert.equal(target.count,original.cells.filter(b=>!b.natural).length)
 if(sequence){
   const blocks=JSON.parse(read(d+'target.json')).plan
   const expected=new Map(original.cells.filter(b=>!b.natural).map(b=>[[b.x,b.y,b.z].join(),b]))
   assert.equal(expected.size,blocks.length)
   for(const b of blocks){
     const c=expected.get([b.x,b.y,b.z].join())
     assert.equal(c.id,b.id)
     assert.deepEqual(c.state,b.state)
   }
   copyFileSync(new URL(d+'Alder-and-Willow.zip',import.meta.url),new URL(id+'-world.zip',output))
 }
 copyFileSync(new URL(d+'trial.html',import.meta.url),new URL(id+'-survival.html',output))
 return {biome:world.meta.biome,name:world.meta.name,angle:world.meta.angle,complete,temporary:temporary.length,extras:extras.length,missing:missing.length,
  roomBounds:i?[-6,-5,6,6]:[-8,-5,8,5],score:world.count+' / '+target.count,rows:world.rows}
})
const code=['../../studio/render.js','../../studio/atelier/model-fit.js'].map(f=>read(f).replace(/^export /gm,'')).join('\n')
const html=read('biome-gallery.html').replace('Three biome homes','Woodland homes').replace('repeat(3,1fr)','repeat(2,1fr)')
 .replace('/* data */',()=>JSON.stringify(homes).replaceAll('<','\\u003c')).replace('/* engine */',()=>code)
writeFileSync(new URL('survival.html',output),html)
