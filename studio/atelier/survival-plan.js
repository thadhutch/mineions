// Inspect design geometry only. Never infer a correction from the built world.
export function survivalPlan(blocks){
  const at=new Map(blocks.map(b=>[[b.x,b.y,b.z].join(),b]))
  const changes=[]
  const plan=blocks.map(b=>{
    if(b.id!=='dirt_path')return b
    const above=at.get([b.x,b.y+1,b.z].join())
    if(!above?.id.endsWith('_stairs'))return b
    changes.push({x:b.x,y:b.y,z:b.z,from:b.id,to:'dirt',above:above.id})
    return {...b,id:'dirt',state:{}}
  })
  return {plan,changes}
}
