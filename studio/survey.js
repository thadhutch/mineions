// Read-only survey of a supplied height map. It never reads server data.
// Each tile is a safe, buildable ground block's integer Y or null for an
// unavailable column (water, structures, protected land, unknown clearance).
import {briefs,design} from './architect.js'
import {review,assign} from './review.js'

export function rotate(x,z,turns){
  return [[x,z],[-z,x],[-x,-z],[z,-x]][turns]
}

export function propose({terrain,approach,inventory={},options=briefs,seed=7}){
  const rows=terrain.length,cols=terrain[0]?.length
  if(!cols||terrain.some(row=>row.length!==cols||row.some(y=>y!==null&&!Number.isSafeInteger(y)))||
     approach.length!==2||!approach.every(Number.isFinite))throw Error('Invalid survey')
  const proposals=[]
  for(const brief of options){
    const plan=design(brief,seed)
    const audit=review(plan)
    // Replace the illustration's downhill stone courses with actual fill.
    plan.blocks=plan.blocks.filter(b=>{
      if(b.phase!==0||b.y>=0)return true
      if(--plan.materials[b.id]===0)delete plan.materials[b.id]
      return false
    })
    plan.site=[]
    audit.tasks=assign(plan)
    if(audit.issues.length)continue
    // Include the footprint, eaves and the full garden. Keep the illustration's
    // trees and pond out of construction. Surface treatments replace topsoil.
    const columns=new Map()
    for(const {x,y,z} of plan.blocks){
      const key=x+','+z
      if(!columns.has(key)||y<columns.get(key).y)columns.set(key,{x,y,z})
    }
    const [dx,,dz]=plan.door
    let best
    for(let turns=0;turns<4;turns++){
      const [ex,ez]=rotate(dx,dz+3,turns)
      const cells=Array.from(columns.values(),b=>[...rotate(b.x,b.z,turns),b.y])
      const xs=cells.map(c=>c[0]),zs=cells.map(c=>c[1])
      const x0=-Math.min(...xs),x1=cols-Math.max(...xs),z0=-Math.min(...zs),z1=rows-Math.max(...zs)
      for(let x=x0;x<x1;x++)for(let z=z0;z<z1;z++){
        const distance=Math.hypot(approach[0]-x-ex,approach[1]-z-ez)
        if(best&&distance>=best.cost)continue
        let y=-Infinity,lowest=Infinity,valid=true
        // Allow at most two courses of foundation and one of path fill.
        for(const [i,j] of cells){
          const ground=terrain[z+j][x+i]
          if(ground===null){valid=false;break}
          lowest=Math.min(lowest,ground)
          y=Math.max(y,ground+1)
          if(y-lowest>3){valid=false;break}
        }
        if(!valid)continue
        const fill=[]
        for(const [i,j,base] of cells){
          const ground=terrain[z+j][x+i]
          if(base>0)continue
          // Negative local Y represents the path, soil or irrigation layer.
          const bottom=y+base
          for(let h=ground+1;h<bottom;h++)fill.push([x+i,h,z+j])
        }
        const cost=distance+fill.length*2
        if(!best||cost<best.cost)best={origin:[x,y,z],turns,fill,cost}
      }
    }
    if(!best)continue
    const bill={...plan.materials,cobblestone:plan.materials.cobblestone+best.fill.length}
    const needs={}
    for(const [id,qty] of Object.entries(bill))if(qty>(inventory[id]??0))needs[id]=qty-(inventory[id]??0)
    const shortage=Object.values(needs).reduce((a,b)=>a+b,0)
    proposals.push({plan,audit,site:best,bill,needs,shortage})
  }
  return proposals.sort((a,b)=>a.shortage-b.shortage||a.site.cost-b.site.cost)
}
