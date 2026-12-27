import {readFileSync,writeFileSync} from 'node:fs'
import {join} from 'node:path'
import {PNG} from 'pngjs'
const read=s=>readFileSync(new URL(s,import.meta.url),'utf8')
const camera=new Function(read('../render.js').replace(/^export /gm,'')+read('eye.js')+';return {eyeScene,eyeView}')()
const [dir,stage,id]=process.argv.slice(2)
const {cells}=JSON.parse(readFileSync(join(dir,stage+'.plot.json')))
const shots=id==='2'?[[0,1,2,.42],[-2,1,-1,.94],[2,6,-1,-.49],[-5,6,1,-2.26]]:[[-4,1,2,.53],[1,1,4,.65],[2,6,0,3.08],[-1,6,2,-1.04]]
const scene=camera.eyeScene(cells)
for(const [i,[x,y,z,yaw]] of shots.entries()){
 let img
 const ctx={createImageData:(width,height)=>({width,height,data:new Uint8ClampedArray(width*height*4)}),putImageData:v=>img=v}
 const canvas={clientWidth:390,clientHeight:255,getContext:()=>ctx}
 camera.eyeView(canvas,scene,[x,y,z],yaw,-.13,false,false)
 writeFileSync(join(dir,stage+'-eye'+i+'.png'),PNG.sync.write({...img,data:Buffer.from(img.data)}))
}
