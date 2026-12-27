// Compare the stopped Paper 26.4.1 Anvil save to every scanned block type,
// including air. Explicit non-default state properties are also compared.
const fs = require('node:fs')
const path = require('node:path')
const assert = require('node:assert/strict')
const zlib = require('node:zlib')
const nbt = require('prismarine-nbt')
const lab = process.argv[2]
assert(/^homes-[A-Za-z0-9]{6}$/.test(lab))
const base = path.resolve(__dirname,'../../runtime',lab)
const chunks = new Map()
const biomeFile=path.join(base,'plugins/Workshop/biome.txt')
const biome=fs.existsSync(biomeFile)?'minecraft:'+fs.readFileSync(biomeFile,'utf8').trim():null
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
    chunks.set(key,new Map(chunk.sections.map(s=>[s.Y,s])))
  }
  const section = chunks.get(key).get(y>>4)
  if (!section) return {'':'minecraft:air'}
  if(biome){
    const {palette,data}=section.biomes
    // This Paper format stores biome entries at block resolution.
    const index=(y&15)*256+(z&15)*16+(x&15)
    const bits=Math.max(1,Math.ceil(Math.log2(palette.length)))
    const per=Math.floor(64/bits)
    if(palette.length>1)assert.equal(data.length,Math.ceil(4096/per))
    const id=palette.length===1?0:Number(BigInt.asUintN(bits,data[Math.floor(index/per)]>>BigInt(index%per*bits)))
    assert.equal(palette[id],biome,'Biome at '+[x,y,z])
  }
  const {palette,data} = section.block_states
  if (palette.length===1) return palette[0]
  const bits = Math.max(4,Math.ceil(Math.log2(palette.length)))
  const per = Math.floor(64/bits)
  const index = (y&15)*256+(z&15)*16+(x&15)
  const word = data[Math.floor(index/per)]
  const code = Number(BigInt.asUintN(bits,word>>BigInt(index%per*bits)))
  return palette[code]
}
const single = fs.existsSync(path.join(base,'plugins/Workshop/studio.html'))
for (const [name,offset] of (single ? [['Alder',0]] : [['Alder',0],['Willow',48]])) {
  const tag = process.argv[3] ? name+'-'+process.argv[3] : name
  assert(/^[a-zA-Z]+(-[a-zA-Z0-9]+)?$/.test(tag))
  const scan = JSON.parse(fs.readFileSync(path.join(base,'plugins/Workshop',tag+'.scan')))
  const map = new Map(scan.map(([x,y,z,data])=>[[x,y,z].join(','),data]))
  let checked=0
  for(let x=-17;x<=17;x++) for(let z=-17;z<=17;z++) for(let y=-3;y<=19;y++) {
    const key=[x,y,z].join(',')
    const expected=map.get(key)||'minecraft:air'
    const saved=readBlock(x+offset,180+y,z)
    assert.equal(typeof saved==='string'?saved:saved.id||saved[''],expected.split('[')[0],name+' '+key+' '+expected)
    for(const [k,v] of Object.entries(saved.properties||{})) {
      assert(expected.includes(k+'='+v),name+' '+key+' '+expected+' '+k+'='+v)
    }
    checked++
  }
  console.log(name, checked, 'positions agree with the saved world')
}
