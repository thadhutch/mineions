// Conservative checks on a local design. This is not a Minecraft pathfinder.
export function review(plan){
  const {blocks,site,door}=plan
  const cells=new Map([...site,...blocks].map(b=>[[b.x,b.y,b.z].join(),b]))
  const get=(...pos)=>cells.get(pos.join())
  const checks=[],issues=[]
  const check=(label,ok)=>{checks.push({label,ok});if(!ok)issues.push(label)}
  const supports=b=>get(b.x,b.y+(b.state.hanging?1:-1),b.z)
  check('Foundation contact',blocks.every(b=>b.y>0||!!supports(b)))
  check('Lantern supports',blocks.every(b=>b.id!=='lantern'||!!supports(b)))
  check('Irrigated plot',blocks.filter(b=>b.id==='wheat').length===8&&blocks.some(b=>b.id==='water'))
  const passable=b=>!b||b.id.endsWith('_door')||b.id.endsWith('_carpet')
  function reachable(x,z,y){
    const result=new Set(),queue=[[x,z]]
    while(queue.length){
      const [i,j]=queue.pop(),key=i+','+j
      if(result.has(key)||!get(i,y-1,j)||!passable(get(i,y,j))||!passable(get(i,y+1,j)))continue
      result.add(key)
      queue.push([i-1,j],[i+1,j],[i,j-1],[i,j+1])
    }
    return result
  }
  const [x,,z]=door
  const downstairs=reachable(x,z+2,1)
  const near=(b,set)=>[[1,0],[-1,0],[0,1],[0,-1]].some(([i,j])=>set.has([b.x+i,b.z+j].join()))
  const stations=['crafting_table','chest','furnace']
  check('Workshop access',stations.every(id=>blocks.some(b=>b.id===id&&near(b,downstairs))))
  const run=blocks.filter(b=>b.phase===3&&b.id.endsWith('_stairs')).sort((a,b)=>a.y-b.y)
  const first=run[0],last=run.at(-1)
  const stairOK=run.length===5&&downstairs.has([first.x,first.z+1].join())&&run.every((b,i)=>
    b.x===first.x&&b.z===first.z-i&&b.y===i+1&&b.state.facing==='north'&&
    passable(get(b.x,b.y+1,b.z))&&passable(get(b.x,b.y+2,b.z)))
  check('Loft stair clearance',stairOK)
  const upstairs=last?reachable(last.x,last.z-1,6):new Set()
  check('Two accessible beds',blocks.filter(b=>b.state.part==='foot'&&near(b,upstairs)).length===2)
  return {checks,issues,tasks:assign(plan),steps:run.length,downstairs:downstairs.size,upstairs:upstairs.size}
}

export function assign({blocks,phases}){
  const tasks=phases.map((label,phase)=>({label,Alder:[],Willow:[]}))
  blocks.forEach((b,i)=>{
    const role=b.phase<=1?'Alder':b.phase>=5?'Willow':b.x<0?'Alder':'Willow'
    tasks[b.phase][role].push(i)
  })
  return tasks
}
