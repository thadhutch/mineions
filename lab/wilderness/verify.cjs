const fs = require('node:fs')
const path = require('node:path')
const assert = require('node:assert/strict')
const zlib = require('node:zlib')
const nbt = require('prismarine-nbt')
const lab = process.argv[2]
assert(/^homes-[A-Za-z0-9]{6}$/.test(lab))
const base = path.resolve(__dirname,'../../runtime',lab)
const chunks = new Map(), entities = new Map(), planned = new Map()
function readBlock(x,y,z) {
  const cx = x>>4, cz = z>>4, key = [cx,cz].join(',')
  if (!chunks.has(key)) {
    const file = path.join(base,'world/dimensions/minecraft/overworld/region',`r.${cx>>5}.${cz>>5}.mca`)
    const region = fs.readFileSync(file)
    const start = region.readUIntBE(4*((cx&31)+32*(cz&31)),3)*4096
    assert(start>0)
    assert.equal(region[start+4],2)
    const raw = zlib.inflateSync(region.subarray(start+5,start+4+region.readUInt32BE(start)))
    const chunk = nbt.simplify(nbt.parseUncompressed(raw))
    assert.equal(chunk.xPos,cx)
    assert.equal(chunk.zPos,cz)
    for(const tile of chunk.block_entities)entities.set([tile.x,tile.y,tile.z].join(','),tile)
    chunks.set(key,new Map(chunk.sections.map(s=>[s.Y,s])))
  }
  const section = chunks.get(key).get(y>>4)
  if (!section) return {'':'minecraft:air'}
  const {palette,data} = section.block_states
  if (palette.length===1) return palette[0]
  const bits = Math.max(4,Math.ceil(Math.log2(palette.length)))
  const per = Math.floor(64/bits)
  const index = (y&15)*256+(z&15)*16+(x&15)
  const word = data[Math.floor(index/per)]
  const code = Number(BigInt.asUintN(bits,word>>BigInt(index%per*bits)))
  return palette[code]
}
const read = name => JSON.parse(fs.readFileSync(path.join(base,'plugins/Mineions',name+'.json')))
if(process.argv[3]==='--memory'){
  // A site is the viewing stance. Compare the observed target against the
  // stopped world, including multiple sightings from different approaches.
  for(const bot of ['Alder','Willow']){
    const stale={}
    for(const site of read('sites-'+bot)){
      if(!['iron','wood','coal','bench','furnace'].includes(site.kind))continue
      const [item,...xyz]=site.evidence.split(' ')
      if(xyz.length!==3||!xyz.every(s=>/^-?\d+$/.test(s)))continue
      const b=readBlock(...xyz.map(Number))
      const actual=(b.id??b.Name??b['']??b).replace('minecraft:','').toUpperCase()
      if(actual===item)continue
      const key=site.evidence+' now '+actual
      stale[key]=(stale[key]??0)+1
    }
    console.log(bot,stale)
  }
  process.exit(0)
}
const result=read('result')
const farm=!!result.standingCrops
if(farm){
  result.startingArmor??='iron'
  result.workers=['Alder','Willow'].map(name=>({player:'NPC_'+name,inventory:result[name]}))
}
assert.deepEqual(result.workers.map(h=>h.player).sort(),['NPC_Alder','NPC_Willow'])
if(!farm)assert.deepEqual(result.workers.map(h=>h.house).sort(),['croft','inn'])
if(!farm)for(const hand of result.workers){
  const [x,y,z]=hand.origin
  const cells=read(hand.house).cells.filter(b=>!b.natural)
  const floor=cells.filter(b=>b.y===0&&b.id==='spruce_planks')
  for(const b of cells)if(!floor.includes(b))planned.set([x+b.x,y+b.y,z+b.z].join(','),[b.id.toUpperCase(),hand.house])
  const matches=b=>{
    const v=readBlock(x+b.x,y+b.y,z+b.z)
    return (v.id||v['']||v)==='minecraft:'+b.id
  }
  const n=floor.filter(matches).length
  assert.equal(n,hand.placed)
  assert.equal(n,hand.matched)
  assert.equal(hand.floorLogs,Math.ceil(n/4))
  console.log(hand.house,n,'of',floor.length,'spruce floor blocks in save,',cells.length,'planned cells overall')
}
const players=path.join(base,'world/players/data')
const bags={}
for(const file of fs.readdirSync(players).filter(s=>s.endsWith('.dat'))){
  const bytes=zlib.gunzipSync(fs.readFileSync(path.join(players,file)))
  const player=nbt.simplify(nbt.parseUncompressed(bytes))
  if(result.startingArmor==='iron'&&result.workers.some(h=>h.player===player.bukkit.lastKnownName)){
    const slots={head:'helmet',chest:'chestplate',legs:'leggings',feet:'boots'}
    for(const [slot,piece] of Object.entries(slots)){
      assert.equal(player.equipment?.[slot]?.id,'minecraft:iron_'+piece,player.bukkit.lastKnownName+' '+slot)
    }
    console.log(player.bukkit.lastKnownName,'verified full iron equipment')
  }
  if(farm && result[player.bukkit.lastKnownName.slice(4)+'Armor']){
    const armor=['feet','legs','chest','head'].map(s=>(player.equipment?.[s]?.id??'air').replace('minecraft:','').toUpperCase())
    const offhand=result[player.bukkit.lastKnownName.slice(4)+'Offhand']
    if(offhand)assert.equal((player.equipment?.offhand?.id??'air').replace('minecraft:','').toUpperCase(),offhand)
    assert.deepEqual(armor,result[player.bukkit.lastKnownName.slice(4)+'Armor'])
  }
  const bag={}
  for(const stack of player.Inventory){
    if(stack.Slot<0||stack.Slot>=36)continue
    const key=stack.id.replace('minecraft:','').toUpperCase()
    bag[key]=(bag[key]||0)+stack.count
  }
  bags[player.bukkit.lastKnownName]=bag
}
for(const hand of result.workers)assert.deepEqual(bags[hand.player],hand.inventory)
if(farm){
  const config=fs.readFileSync(path.join(base,'plugins/Mineions/config.yml'),'utf8')
  function block(x,y,z){
    const value=readBlock(x,y,z)
    return (value.id||value['']||value).replace('minecraft:','').toUpperCase()
  }
  function atPlots(key){
    const lines=config.split('\n')
    const counts={}
    const start=lines.indexOf('  '+key+':')
    if(start<0)return counts
    let xyz={}
    for(const line of lines.slice(start+1)){
      if(!/^  (- |  )/.test(line))break
      const part=/^    ([xyz]): (-?[0-9.]+)$/.exec(line)
      if(!part)continue
      xyz[part[1]]=Number(part[2])
      if(Object.keys(xyz).length===3){
        const type=block(xyz.x,xyz.y,xyz.z)
        counts[type]=(counts[type]||0)+1
        xyz={}
      }
    }
    return counts
  }
  assert.deepEqual(atPlots('plots'),result.standingCrops)
  assert.deepEqual(atPlots('trees'),result.treeSites)
  const [,x,y,z]=result.site.split(' ').map(Number)
  let roots=0
  for(let dx=-14;dx<=14;dx++)for(let dz=-14;dz<=14;dz++)for(let dy=-4;dy<=4;dy++)
    if(block(x+dx,y+dy,z+dz)==='SUGAR_CANE'&&block(x+dx,y+dy-1,z+dz)!=='SUGAR_CANE')roots++
  const targets=read('plan').targets
  let total=0,credited=0
  for(const [item,count] of Object.entries(targets)){
    total+=count
    credited+=Math.min(count,result.workers.reduce((sum,w)=>sum+(bags[w.player][item.toUpperCase()]||0),0))
  }
  console.log('Verified crops and tree sites',result.standingCrops,result.treeSites,'cane roots',roots)
  console.log('Matching raw items in both packs',credited,'of',total)
  process.exit(0)
}
const project=result.project
const credit={}
if(project){
  function tileAt(xyz,id){
    readBlock(...xyz)
    const t=entities.get(xyz.join(','))
    assert.equal(t.id,'minecraft:'+id)
    return t.Items
  }
  if(project.chest.length){
    for(const item of tileAt(project.chest,'chest')){
      const key=item.id.replace('minecraft:','').toUpperCase()
      credit[key]=(credit[key]||0)+item.count
    }
  }
  assert.deepEqual(credit,project.stock)
  const balance={}
  for(const [transfer,count] of Object.entries(project.transfers)){
    const [actor,verb,material]=transfer.split(' ')
    assert(bags[actor] && ['stored','took'].includes(verb))
    assert(Number.isSafeInteger(count)&&count>=0)
    balance[material]=(balance[material]||0)+(verb==='stored'?count:-count)
  }
  for(const [key,count] of Object.entries(balance))assert.equal(count,credit[key]||0,key+' transfer balance')
  for(const [role,name] of [['scout','NPC_Alder'],['gardener','NPC_Willow']]){
    const trip=project[role]
    if(!trip)continue
    for(const [item,n] of Object.entries(trip.delivered)){
      assert(Number.isSafeInteger(n)&&n>=0)
      assert(n<=(project.transfers[name+' stored '+item]||0),item+' exceeds deposits')
    }
    console.log(name,trip.trips,'returns,',trip.maxDistance,'blocks from camp')
  }
  let inProgress=0
  for(const xyz of project.furnaces){
    for(const s of tileAt(xyz,'furnace'))if(s.id==='minecraft:stone'||s.id==='minecraft:cobblestone')inProgress+=s.count
  }
  assert.equal(inProgress+project.stoneCollected,project.smeltingInputs)
  const extra={},seen=new Set()
  for(const [x,y,z,m] of project.placed){
    const key=[x,y,z].join(',')
    assert(!seen.has(key));seen.add(key)
    const [expected,house]=planned.get(key)
    assert.equal(expected,m)
    const block=readBlock(x,y,z)
    assert.equal(block.id||block['']||block,'minecraft:'+m.toLowerCase())
    extra[house]??={}
    extra[house][m]=(extra[house][m]||0)+1
    credit[m]=(credit[m]||0)+1
  }
  credit.COBBLESTONE=(credit.COBBLESTONE||0)+project.smeltingInputs
  credit.SPRUCE_LOG=(credit.SPRUCE_LOG||0)+project.logsForBoards
  assert.equal(4*project.brickBatches,(credit.STONE_BRICKS||0)+Object.values(bags).reduce((n,b)=>n+(b.STONE_BRICKS||0),0))
  console.log('Additional blocks verified',extra)
}
const deficit={}
for(const [item,n] of Object.entries(read('plan').targets)){
  const key=item.toUpperCase()
  let have=credit[key]||0
  for(const h of result.workers)have+=(bags[h.player][key]||0)+(key==='SPRUCE_LOG'?h.floorLogs:0)
  if(have<n)deficit[key]=n-have
}
assert.deepEqual(deficit,result.shortfall)
const total=Object.values(read('plan').targets).reduce((a,b)=>a+b,0)
console.log('Raw units credited',total-Object.values(deficit).reduce((a,b)=>a+b,0),'of',total)
console.log('Both saved inventories verified.',Object.keys(deficit).length,'resource types still short.')

if(fs.existsSync(path.join(base,'plugins/Mineions/settlement.json'))){
  const mission=read('settlement')
  assert.equal(mission.tick,result.ticks)
  assert.deepEqual(mission.stock,project.stock)
  assert.deepEqual(mission.remaining,deficit)
  for(const worker of result.workers){
    assert.deepEqual(mission.packs[worker.player.slice(4)],bags[worker.player])
    const extras=project.placed.filter(([x,y,z])=>planned.get([x,y,z].join(','))[1]===worker.house).length
    assert.equal(mission.placed[worker.house],worker.matched+extras)
  }
  console.log('Shared checkpoint matches saved inventories, depot, deficits and placement counts',mission.placed)
}
