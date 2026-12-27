// Read the stopped world's Anvil files independently of the gatherer's ledger.
const fs = require('node:fs')
const path = require('node:path')
const assert = require('node:assert/strict')
const zlib = require('node:zlib')
const nbt = require('prismarine-nbt')
const lab = process.argv[2]
assert(/^homes-[A-Za-z0-9]{6}$/.test(lab))
const base = path.resolve(__dirname,'../../runtime',lab)
const read = file => JSON.parse(fs.readFileSync(path.join(base,'plugins/Gather',file)))
const plan = read('plan.json')
const workers = read('result.json')
const stored = { Alder: {}, Willow: {} }
for (let cx=-8; cx<8; cx++) {
  const region=fs.readFileSync(path.join(base,'world/dimensions/minecraft/overworld/region',`r.${cx>>5}.-1.mca`))
  const pos=region.readUIntBE(4*((cx&31)+32*31),3)*4096
  assert(pos>0)
  assert.equal(region[pos+4],2)
  const raw=zlib.inflateSync(region.subarray(pos+5,pos+4+region.readUInt32BE(pos)))
  const chunk=nbt.simplify(nbt.parseUncompressed(raw))
  assert.equal(chunk.xPos,cx)
  assert.equal(chunk.zPos,-1)
  for(const b of chunk.block_entities){
    if(b.y!==180 || b.z!==-1 || b.id!=='minecraft:barrel')continue
    const tally=b.x<0?stored.Alder:stored.Willow
    for(const stack of b.Items){
      const item=stack.id.replace('minecraft:','')
      tally[item]=(tally[item]||0)+stack.count
    }
  }
}
const available={}
for(const {name,bank} of workers){
  assert.deepEqual(stored[name],Object.fromEntries(Object.entries(bank).map(([k,n])=>[k.toLowerCase(),n])))
  for(const [item,n] of Object.entries(stored[name]))available[item]=(available[item]||0)+n
}
const homes=plan.homes.map(({name,raw})=>{
  let supplied=0
  const missing={}
  for(const [item,n] of Object.entries(raw)){
    const used=Math.min(available[item]||0,n)
    supplied+=used
    available[item]=(available[item]||0)-used
    if(n>used)missing[item]=n-used
  }
  return {name,supplied,missing}
})
const surplus=Object.fromEntries(Object.entries(available).filter(([,n])=>n))
console.log(JSON.stringify({lab,homes,surplus,workers},null,2))
assert(homes.every(h=>!Object.keys(h.missing).length),'shortfall')
