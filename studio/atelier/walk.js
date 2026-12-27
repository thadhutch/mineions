// Shared player-height clearance model for the tour and the review report.
export function walkMap(cells){
  const key=(x,y,z)=>x*4096+64*y+z
  const blocks=new Map(cells.map(b=>[key(b.x,b.y,b.z),b]))
  const at=(x,y,z)=>blocks.get(key(x,y,z))?.id||'air'
  const open=id=>['air','ladder','short_grass','poppy','oxeye_daisy','allium'].includes(id)||/_(door|carpet)$/.test(id)
  function stand(x,y,z){
    const base=at(x,y-1,z)
    return open(at(x,y,z))&&open(at(x,y+1,z))&&(at(x,y,z)==='ladder'||base==='ladder'||
      (!open(base)&&!/(fence|wall|chain|lantern|pane|water|sapling|wheat|carrots|pot|leaves)$/.test(base)))
  }
  function step([x,y,z],dx,dz){
    for(const h of [0,1,-1]){
      if(h===1&&!open(at(x,y+2,z))||h===-1&&!open(at(x+dx,y+1,z+dz)))continue
      if(stand(x+dx,y+h,z+dz))return [x+dx,y+h,z+dz]
    }
    return null
  }
  function climb([x,y,z],dy){
    if((at(x,y,z)==='ladder'||at(x,y+dy,z)==='ladder')&&stand(x,y+dy,z))return [x,y+dy,z]
    return null
  }
  const dirs=[[1,0],[-1,0],[0,1],[0,-1]]
  const seen=new Set(), queue=[[0,0,14]]
  while(queue.length){
    const pos=queue.pop()
    if(!pos||seen.has(key(...pos))||!stand(...pos))continue
    seen.add(key(...pos))
    for(const [i,j] of dirs)queue.push(step(pos,i,j))
    queue.push(climb(pos,1),climb(pos,-1))
  }
  const fixtures=cells.filter(b=>b.state.part==='foot'||['chest','smoker','furnace','crafting_table','anvil'].includes(b.id))
  const access=fixtures.map(({id,x,y,z})=>({id,x,y,z,reachable:dirs.some(([i,j])=>seen.has(key(x+i,y,z+j)))}))
  const levels=[-2,1,6].map(y=>cells.filter(b=>b.y===y-1&&stand(b.x,y,b.z)&&seen.has(key(b.x,y,b.z))).length)
  return {stand,step,climb,at,access,levels}
}
