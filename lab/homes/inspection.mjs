import {walkMap} from '../../studio/atelier/walk.js'

const key=({x,y,z})=>[x,y,z].join()
export function inspectLodge({plan,cells,missing,temporary,blocked,extras,singleFloor=false}){
  // Compare against planned stations so a missing bed cannot improve access.
  const expected=walkMap(plan).access
  const {access:actual,levels}=walkMap(cells)
  const found=new Map(actual.map(a=>[key(a),a]))
  const access=expected.map(a=>{
    const fixture=found.get(key(a))
    return {...a,reachable:fixture?.id===a.id&&fixture.reachable}
  })
  const inaccessible=access.filter(a=>!a.reachable)
  const supports=new Set(temporary.map(([x,y,z])=>[x,y-180,z].join()))
  const clear=walkMap(cells.filter(b=>!supports.has(key(b))))
  const restored=inaccessible.filter(a=>clear.access.some(b=>b.id===a.id&&key(b)===key(a)&&b.reachable))
  const complete=missing.length===0&&!temporary.length&&!blocked.length&&!extras.length&&
    !inaccessible.length&&(singleFloor?levels[1]>0:levels.every(n=>n>0))
  return {complete,access,levels,restored}
}
