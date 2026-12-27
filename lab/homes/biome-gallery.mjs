// Build a portable comparison from inspected world scans. No design edits.
import {readFileSync,writeFileSync,mkdirSync,copyFileSync} from 'node:fs'
import assert from 'node:assert/strict'
const read=p=>readFileSync(new URL(p,import.meta.url),'utf8')
const dir=new URL('../../examples/biome-survival/',import.meta.url)
mkdirSync(dir,{recursive:true})
const homes=process.argv.slice(2).map(lab=>{
 assert(/^homes-[A-Za-z0-9]{6}$/.test(lab))
 const base='../../runtime/'+lab+'/'
 const [plan,world]=JSON.parse(read(base+'trial.html').match(/const \{designs,jury\}=(.*)\n/)[1]).designs
 const {biome,name,angle}=world.meta
 assert(['taiga','desert','cherry_grove'].includes(biome))
 const {complete,temporary,extras}=JSON.parse(read(base+'inspection.json'))
 copyFileSync(new URL(base+'trial.html',import.meta.url),new URL(biome+'.html',dir))
 return {biome,name:name.split(' (')[0],angle,complete,temporary:temporary.length,extras:extras.length,
  score:world.count+' / '+plan.count,rows:world.rows}
})
const html=read('biome-gallery.html').replace('/* data */',()=>JSON.stringify(homes).replaceAll('<','\\u003c'))
 .replace('/* engine */',()=>read('../../studio/render.js').replace(/^export /gm,''))
writeFileSync(new URL('index.html',dir),html)
