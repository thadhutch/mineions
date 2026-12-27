import assert from 'node:assert/strict'

// Require a continuous, fresh run, including a terrain-only first snapshot. A
// resumed repair checkpoint is useful, but cannot establish this property.
export function checkRun({log,history,target,plan,diff,missing}){
  const terminal=log.filter(line=>/ (DONE|STALLED) jobs=0$/.test(line))
  assert.equal(terminal.length,1)
  assert.equal(terminal[0],log.at(-1))
  assert(!log.some(line=>line.includes('resumed_inspection')))
  // Some generators explicitly paint grass back onto the lab's original lawn.
  // Only unmodified topsoil at the known prepared surface can count at startup.
  const grass=['taiga','cherry_grove'].includes(target.biome)
  const initial=grass?plan.filter(b=>b.id==='grass_block'&&b.y===(b.z<=-12?0:-1)&&
    Math.abs(b.x)<=14&&Math.abs(b.z)<=14&&Object.keys(b.state).length===0).length:0
  assert(log.find(line=>line.includes(' matched='))?.endsWith(' EXCAVATE matched='+initial+'/'+plan.length+' temp=0 actions={}'))
  assert.deepEqual(plan,target.plan)
  assert(history.length>1)
  let previous=0
  const series=[]
  for(const row of history){
    assert(row.tick>=previous&&row.tick-previous<=400)
    previous=row.tick
    assert.equal(row.total,plan.length)
    assert.equal(row.matched+Object.values(row.counts).reduce((a,b)=>a+b,0),row.total)
    assert.deepEqual(Object.keys(row.assignments).sort(),['Alder','Willow'])
    series.push([row.tick,row.stage,row.matched,row.supports.length,row.blocked.length,row.assignments.Alder,row.assignments.Willow])
  }
  for(const name of ['Alder','Willow'])assert(history.some(row=>row.assignments[name]!=='-'))
  assert.equal(history.at(-1).stage,terminal[0].split(' ')[2])
  assert.equal(history.at(-1).tick,Number(terminal[0].split(' ')[0]))
  const {differences,...summary}=diff
  assert.deepEqual(summary,history.at(-1))
  assert.deepEqual(differences.map(([x,y,z,id,,actual])=>[x,y,z,id,actual]),missing)
  return series
}
