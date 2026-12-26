// This process runs only in a disposable, unprivileged container.
const code=require('node:fs').readFileSync(0,'utf8')
const cells=new Map()
const key=(x,y,z)=>[x,y,z].join(',')
for(let x=-14;x<=14;x++)for(let z=-14;z<=14;z++){
 const top=z<=-12?0:-1
 for(let y=-3;y<=top;y++)cells.set(key(x,y,z),{x,y,z,id:y===top?'grass_block':y===-3?'stone':'dirt',state:{},natural:true})
}
function put(x,y,z,id,state={}){
 if(![x,y,z].every(Number.isInteger)||Math.max(Math.abs(x),Math.abs(z))>14||y< -2||y>19)
   throw Error('Outside plot: '+[x,y,z,id])
 if(typeof id!=='string'||!/^[a-z0-9_]+$/.test(id))throw Error('Invalid block '+id)
 if(id==='air')cells.delete(key(x,y,z))
 else cells.set(key(x,y,z),{x,y,z,id,state:{...state}})
}
function fill(x,y,z,X,Y,Z,id,state={}){
 for(let a=Math.min(x,X);a<=Math.max(x,X);a++)
 for(let b=Math.min(y,Y);b<=Math.max(y,Y);b++)
 for(let c=Math.min(z,Z);c<=Math.max(z,Z);c++)put(a,b,c,id,state)
}
const clear=(x,y,z)=>put(x,y,z,'air')
const get=(x,y,z)=>cells.get(key(x,y,z))?.id??'air'
new Function('put','fill','clear','get','"use strict";\n'+code)(put,fill,clear,get)
process.stdout.write(JSON.stringify([...cells.values()]))
