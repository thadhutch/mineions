import test from 'node:test'
import assert from 'node:assert/strict'
import {readFileSync} from 'node:fs'
import {briefs,design,palettes} from '../studio/architect.js'
import {review} from '../studio/review.js'
import {propose,rotate} from '../studio/survey.js'

test('all layout and palette combinations have unique cells, access and complete assignment',()=>{
  let count=0
  for(const brief of briefs)for(const palette of Object.keys(palettes))
    for(let width=brief.form==='court'?17:13;width<=19;width+=2)
      for(const depth of [9,11])for(const extension of [3,4,5]){
        const p=design({...brief,palette,width,depth,extension})
        const all=[...p.site,...p.blocks]
        assert.equal(new Set(all.map(b=>[b.x,b.y,b.z].join())).size,all.length)
        const audit=review(p)
        assert.deepEqual(audit.issues,[])
        const ids=audit.tasks.flatMap(t=>[...t.Alder,...t.Willow])
        assert.equal(ids.length,p.blocks.length)
        assert.equal(new Set(ids).size,p.blocks.length)
        assert.equal(p.materials.red_bed,2)
        assert.equal(p.materials.wheat_seeds,8)
        assert.equal(p.materials[palettes[palette][3]+'_door'],1)
        for(const b of p.blocks){
          if(b.id.endsWith('_stairs'))assert.ok(['north','south','east','west'].includes(b.state.facing))
          if(b.id.endsWith('_slab'))assert.ok(['top','bottom'].includes(b.state.type))
        }
        count++
      }
  assert.equal(count,180)
})

test('review detects lost access, support and missing furnishings',()=>{
  const p=design(briefs[0])
  p.blocks=p.blocks.filter(b=>b.id!=='red_bed'&&b.id!=='crafting_table'&&b.id!=='wheat'&&b.phase!==3)
  assert.deepEqual(review(p).issues.sort(),['Irrigated plot','Lantern supports','Loft stair clearance','Two accessible beds','Workshop access'])
})

test('proposal keeps every column off unavailable tiles and charges for level foundations',()=>{
  const terrain=Array.from({length:32},(_,z)=>Array.from({length:36},(_,x)=>x<5?null:65-(z%2)))
  terrain[12][12]=null
  const [first,...others]=propose({terrain,approach:[16,0],inventory:{dark_oak_log:10000}})
  assert.equal(others.length,2)
  for(const {plan,site,bill,needs} of [first,...others]){
    assert.ok(site.fill.length>0)
    assert.equal(bill.cobblestone,plan.materials.cobblestone+site.fill.length)
    assert.equal(needs.dark_oak_log,undefined)
    for(const b of plan.blocks){
      const [x,z]=rotate(b.x,b.z,site.turns)
      assert.ok(Number.isInteger(terrain[site.origin[2]+z][site.origin[0]+x]))
    }
  }
  assert.deepEqual(propose({terrain:terrain.map(row=>row.map(()=>null)),approach:[0,0]}),[])
})

test('studio stays self-contained and in sync with the generator',()=>{
  const read=path=>readFileSync(new URL(path,import.meta.url),'utf8')
  const src=['architect.js','review.js','render.js'].map(f=>read('../studio/'+f).replace(/^export /gm,'')).join('\n')
  const html=read('../examples/cottages.html')
  assert.equal(html,read('../studio/studio.html').replace('/* ENGINE */',()=>src))
  assert.doesNotMatch(html,/https?:\/\//)
  assert.deepEqual(design(briefs[0]),design(briefs[0]))
  assert.throws(()=>design({...briefs[0],palette:'lava'}))
})

test('survey replaces scenic footings and prefers stocked designs on level ground',()=>{
  const terrain=Array.from({length:32},()=>Array(36).fill(64))
  const inventory=design(briefs[2]).materials
  const [first]=propose({terrain,inventory,approach:[18,31]})
  assert.equal(first.plan.brief.name,'Rowan Hall')
  assert.equal(first.shortage,0)
  assert.equal(first.site.fill.length,0)
  assert.equal(first.site.origin[1],65)
  assert.ok(first.plan.blocks.every(b=>b.phase!==0||b.y>=0))
  assert.deepEqual(first.audit.tasks.flatMap(t=>[...t.Alder,...t.Willow]).sort((a,b)=>a-b),first.plan.blocks.map((_,i)=>i))
  assert.deepEqual(propose({terrain:terrain.map((row,i)=>row.map(()=>i)),approach:[0,0]}),[])
})
