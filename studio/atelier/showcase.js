import {readFileSync,writeFileSync} from 'node:fs'
import {join} from 'node:path'
const [folder,out]=process.argv.slice(2)
const read=f=>readFileSync(new URL(f,import.meta.url),'utf8')
const json=f=>JSON.parse(readFileSync(join(folder,f),'utf8'))
const jury=json('jury.json')
const designs=['0/draft','1/draft','2/draft','joint/review'].map((file,index)=>{
  const {meta,cells,items}=json(file+'.plot.json')
  const {issues,walk}=json(file+'.report.json')
  const groups=new Map()
  for(const {x,y,z,id,state,natural=false} of cells){
    const k=JSON.stringify([id,state,natural])
    if(!groups.has(k))groups.set(k,[id,state,natural,[]])
    groups.get(k)[3].push(x,y,z)
  }
  return {meta,items,issues,walk,count:cells.filter(b=>!b.natural).length,rows:[...groups.values()]}
})
const code=['../render.js','walk.js','eye.js'].map(f=>read(f).replace(/^export /gm,'')).join('\n')
writeFileSync(out,read('showcase.html').replace('/* ENGINE */',()=>code)
  .replace('/* MODELS */',()=>JSON.stringify({designs,jury}).replaceAll('<','\\u003c')))
