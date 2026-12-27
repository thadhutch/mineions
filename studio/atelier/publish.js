import {existsSync,readFileSync,writeFileSync} from 'node:fs'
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
const team=process.argv[4]==='--team'?JSON.parse(readFileSync(join(folder,'team.json'),'utf8')):null
if(team){
 const json=file=>JSON.parse(readFileSync(join(folder,file),'utf8').trim().replace(/^```json\s*([\s\S]*?)```$/, '$1'))
 if(existsSync(join(folder,'room.json')))team.room=json('room.json')
 const report=json('review.report.json')
 team.access=report.access
 team.walk=report.room
 team.history=Array.from({length:team.corrections},(_,i)=>{
   const {assignee,reason}=json('check-'+i+'.txt')
   return {assignee,reason,revision:json('fix-'+i+'.txt').revision}
 })
}
const authors=team?[{
 name:team.lead+' & '+team.partner,team,draft:model('.','draft'),review:model('.','review')
}]:['Alder','Willow'].map(name=>({
 name,draft:model(name.toLowerCase(),'draft'),review:model(name.toLowerCase(),'review')
}))
// Model code is never embedded in the interactive gallery.
const page=read('gallery.html')
  .replace('/* RENDERER */',()=>read('../render.js').replace(/^export /gm,''))
  .replace('/* DATA */',()=>JSON.stringify(authors).replaceAll('<','\\u003c'))
writeFileSync(output,page)
