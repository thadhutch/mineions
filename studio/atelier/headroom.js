// Probe a copy of the model. No cells in the design are changed.
import {walkMap} from './walk.js'
export function headroom(cells){
  const base=walkMap(cells)
  const blocked=base.access.filter(a=>!a.reachable)
  if(!blocked.length)return []
  const hints=[]
  const ids=new Map(cells.map(b=>[[b.x,b.y,b.z].join(),b.id]))
  for(const b of cells){
    if(b.natural||![0,5].includes(b.y)||!/(planks|stone|bricks|log|slab)$/.test(b.id))continue
    const get=dy=>ids.get([b.x,b.y+dy,b.z].join())
    if(get(-1)||get(-2))continue
    if(!get(-3))continue
    const {access}=walkMap(cells.filter(c=>c!==b))
    const gain=blocked.filter(a=>access.some(t=>t.reachable&&t.x===a.x&&t.y===a.y&&t.z===a.z))
    if(gain.length)hints.push({at:[b.x,b.y,b.z],block:b.id,additionalReachable:gain.length})
  }
  return hints
}
