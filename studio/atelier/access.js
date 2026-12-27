// Evidence for the reviewer, not a pathfinder. Treat openable doors as open,
// stairs as a full step and require two clear cells over a walking surface.
export function access(cells){
  const map=new Map(cells.map(b=>[[b.x,b.y,b.z].join(),b]))
  const get=(x,y,z)=>map.get([x,y,z].join())?.id??'air'
  const open=id=>['air','short_grass','poppy','allium','oxeye_daisy'].includes(id)||
    /_(door|carpet)$/.test(id)
  const floor=id=>!open(id)&&!/(fence|wall|pane|lantern|chain|leaves|water|trapdoor|sapling|wheat|carrots|ladder)$/.test(id)
  const dirs=[[1,0],[-1,0],[0,1],[0,-1]]
  const seen=new Set(),todo=[[0,0,14]]
  while(todo.length){
    const [x,y,z]=todo.pop(),k=[x,y,z].join()
    if(seen.has(k)||!floor(get(x,y-1,z))||!open(get(x,y,z))||!open(get(x,y+1,z)))continue
    seen.add(k)
    for(const [dx,dz] of dirs)for(const dy of [0,-1,1]){
      if(dy>0&&!open(get(x,y+2,z)))continue
      if(dy<0&&!open(get(x+dx,y+1,z+dz)))continue
      todo.push([x+dx,y+dy,z+dz])
    }
  }
  const built=cells.filter(b=>!b.natural)
  const water=built.filter(b=>b.id==='water')
  const stations=['crafting_table','furnace','blast_furnace','smoker','stonecutter','anvil','chest']
  return {
    approximation:'From [0,0,14], open doors, 1-block steps, no ladders. Adjacent standing room only. No in-game tests.',
    outerRingCells:built.filter(b=>Math.max(Math.abs(b.x),Math.abs(b.z))===14).length,
    farmlandWithoutNearbyWater:built.filter(b=>b.id==='farmland'&&!water.some(w=>
      Math.max(Math.abs(b.x-w.x),Math.abs(b.z-w.z))<=4&&(w.y===b.y||w.y===b.y+1))).length,
    stations:built.filter(b=>stations.includes(b.id)||b.state.part==='foot').map(({x,y,z,id})=>({
      id,x,y,z,adjacent:dirs.some(([i,j])=>seen.has([x+i,y,z+j].join()))
    }))
  }
}

// Stay inside the requested room and at floor level. This prevents an exterior
// detour or a jump onto furniture from counting as a clear indoor route.
export function roomAccess(cells,[x,z,X,Z,y]){
  const local=cells.filter(b=>b.x>=x&&b.x<=X&&b.z>=z&&b.z<=Z)
  const map=new Map(local.map(b=>[[b.x,b.y,b.z].join(),b.id]))
  const get=(a,h,c)=>map.get([a,h,c].join())
  const clear=id=>!id||/_(door|carpet)$/.test(id)
  const doors=local.filter(b=>b.y===y+1&&b.id.endsWith('_door')).sort((a,b)=>b.z-a.z)
  const reachable=new Set(),queue=doors.length?[[doors[0].x,doors[0].z]]:[]
  const dirs=[[1,0],[-1,0],[0,1],[0,-1]]
  while(queue.length){
    const [a,c]=queue.pop(),key=[a,c].join()
    if(reachable.has(key)||!get(a,y,c)||!clear(get(a,y+1,c))||!clear(get(a,y+2,c)))continue
    reachable.add(key)
    for(const [i,j] of dirs)queue.push([a+i,c+j])
  }
  const targets=local.filter(b=>b.y===y+1&&(b.state.part==='foot'||
    ['chest','barrel','composter','crafting_table','smoker','furnace'].includes(b.id)))
  return {
    doorCount:doors.length,connectedDoors:doors.filter(b=>reachable.has([b.x,b.z].join())).length,
    walkable:reachable.size,targets:targets.length,
    withoutStandingRoom:targets.filter(b=>!dirs.some(([i,j])=>reachable.has([b.x+i,b.z+j].join())))
      .map(b=>[b.id,b.x,b.z])
  }
}
