import test from 'node:test'
import assert from 'node:assert/strict'
import {execFileSync} from 'node:child_process'
import {readFileSync} from 'node:fs'
import minecraftData from 'minecraft-data'
import {palette,commission,checkItems} from '../studio/atelier/palette.js'

const example=name=>JSON.parse(readFileSync(new URL('../examples/palettes/'+name+'.json',import.meta.url)))
const ids=(p,role)=>p.roles[role].map(o=>o.id)

test('observations suppress estimates across the search area, held items remain separate',()=>{
  const p=palette(example('taiga'))
  assert.equal(p.roles.walls[0].evidence,'observed')
  assert.equal(p.roles.roof[0].id,'spruce_stairs')
  assert.ok(ids(p,'slabs').includes('birch_slab'))
  assert.ok(!ids(p,'windows').includes('glass_pane'))
  assert.ok(ids(p,'furnishing').includes('white_bed'))
  assert.deepEqual(checkItems(p,example('sample.report').items).map(i=>[i.status,i.shortfall]),
    [['verify inputs',44],['verify inputs',2],['restock',2],['outside palette',10]])
  assert.equal(checkItems(p,{torch:4})[0].status,'held')
})
test('nearby timber gates masonry shapes and charcoal, never promotes a guess to a sighting',()=>{
  const survey=example('desert')
  const p=palette(survey)
  assert.equal(p.roles.walls[0].id,'sandstone')
  assert.deepEqual(ids(p,'roof'),['acacia_stairs','cobblestone_stairs','sandstone_stairs'])
  assert.equal(p.roles.light[0].evidence,'nearby estimate')
  assert.match(p.roles.light[0].method,/charcoal/)
  assert.match(commission(p),/savanna at 80 blocks/)
  const isolated=palette({...survey,radius:79})
  assert.deepEqual(ids(isolated,'roof'),[])
  assert.ok(isolated.missing.includes('light'))
  assert.deepEqual(ids(palette({...survey,radius:0,inventory:{crafting_table:1}}),'roof'),['sandstone_stairs'])
})
test('held lighting works without trees and optional upgrades require supplies',()=>{
  assert.deepEqual(ids(palette(example('island')),'light'),['torch'])
  const home=inventory=>palette({biome:'forest',inventory})
  assert.deepEqual(ids(home({iron_nugget:7,torch:1}),'light'),['torch'])
  assert.ok(ids(home({iron_nugget:8,torch:1}),'light').includes('lantern'))
  assert.ok(!ids(home({white_wool:2}),'furnishing').includes('white_bed'))
  assert.equal(home({birch_planks:12}).roles.roof[0].id,'birch_stairs')
})
test('registry IDs and evidence references remain valid for every biome',()=>{
  const mc=minecraftData('1.21.4')
  for(const {name} of mc.biomesArray){
    const p=palette({biome:name})
    for(const o of Object.values(p.roles).flat()){
      assert.ok(mc.blocksByName[o.id]&&mc.itemsByName[o.id],o.id)
      assert.ok(o.inputs.length&&o.inputs.every(id=>p.sources.some(s=>s.id===id)))
    }
  }
})
test('bad surveys fail explicitly',()=>{
  for(const bad of [{biome:'unknown'},{radius:-1},{observed:{stone:1.5}},{inventory:{torch:-1}},
    {nearby:[{biome:'forest',distance:'50'}]},{observed:{lantern:3}}])
    assert.throws(()=>palette({biome:'plains',...bad}))
})
test('CLI returns a reusable team commission and checks studio report items',()=>{
  const run=(...args)=>execFileSync(process.execPath,['studio/atelier/materials.js','examples/palettes/taiga.json',...args],
    {cwd:new URL('../',import.meta.url),encoding:'utf8'}).trim()
  const p=JSON.parse(run())
  assert.equal(run('--brief'),commission(p))
  assert.deepEqual(JSON.parse(run('--check','examples/palettes/sample.report.json')),checkItems(p,example('sample.report').items))
})
test('sightings never pay down inventory shortfalls even when both contain the same input',()=>{
  const p=palette({biome:'beach',inventory:{oak_planks:9,white_wool:1,stick:1,coal:1},observed:{white_wool:2}})
  assert.equal(p.roles.furnishing.find(o=>o.id==='white_bed').evidence,'observed')
  assert.equal(checkItems(p,{white_wool:3})[0].shortfall,2)
  assert.match(commission(p),/white_wool \(inventory, 1, also observed 2\)/)
  assert.equal(p.roles.light[0].evidence,'inventory')
})
