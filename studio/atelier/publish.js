import {readFileSync,writeFileSync} from 'node:fs'
import {join} from 'node:path'
const [folder,output]=process.argv.slice(2)
const read=name=>readFileSync(new URL(name,import.meta.url),'utf8')
function model(profile,stage){
 const {meta,cells,items}=JSON.parse(readFileSync(join(folder,profile,stage+'.plot.json'),'utf8'))
 if(!Number.isFinite(meta.angle)||!meta.name||!meta.idea)throw Error('Missing design metadata')
 const groups=new Map()
 for(const {id,state,natural=false,x,y,z} of cells){
   const key=JSON.stringify([id,state,natural])
   if(!groups.has(key))groups.set(key,[id,state,natural,[]])
   groups.get(key)[3].push(x,y,z)
 }
 return {meta,items,rows:Array.from(groups.values())}
}
const authors=['Alder','Willow'].map(name=>({
 name,draft:model(name.toLowerCase(),'draft'),review:model(name.toLowerCase(),'review')
}))
// Model code is never embedded in the interactive gallery.
const page=read('gallery.html')
  .replace('/* RENDERER */',()=>read('../render.js').replace(/^export /gm,''))
  .replace('/* DATA */',()=>JSON.stringify(authors).replaceAll('<','\\u003c'))
writeFileSync(output,page)
