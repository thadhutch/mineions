// Conservative scouting hints for Java 1.21.4. Absence here means unknown.
import minecraftData from 'minecraft-data'
const mc=minecraftData('1.21.4')
const trees={
  oak:'forest flower_forest dark_forest plains sunflower_plains swamp jungle sparse_jungle savanna savanna_plateau wooded_badlands windswept_forest',
  birch:'birch_forest old_growth_birch_forest forest flower_forest dark_forest',
  spruce:'taiga snowy_taiga old_growth_pine_taiga old_growth_spruce_taiga grove windswept_forest',
  dark_oak:'dark_forest', acacia:'savanna savanna_plateau windswept_savanna',
  jungle:'jungle sparse_jungle bamboo_jungle', cherry:'cherry_grove',
  mangrove:'mangrove_swamp', pale_oak:'pale_garden'
}
const hints=new Map()
for(const [wood,names] of Object.entries(trees)){
  for(const name of names.split(' ')){
    if(!hints.has(name))hints.set(name,[])
    hints.get(name).push(wood+'_log')
  }
}
function estimate(name){
  if(!Object.hasOwn(mc.biomesByName,name))throw Error('Unknown biome '+name)
  const ids=[...(hints.get(name)??[])]
  if(/^(desert|beach|snowy_beach)$/.test(name))ids.push('sand')
  if(name.endsWith('badlands'))ids.push('red_sand','terracotta')
  if(!/ocean|end|nether|basalt|crimson|warped|soul_sand|the_void|deep_dark/.test(name))
    ids.push('stone')
  return ids
}
function counts(input,label){
  if(!input||typeof input!=='object'||Array.isArray(input))throw Error('Invalid '+label)
  for(const [id,n] of Object.entries(input))
    if(!(Object.hasOwn(mc.itemsByName,id)||Object.hasOwn(mc.blocksByName,id))||
       !Number.isSafeInteger(n)||n<0)throw Error('Invalid '+label+' entry '+id)
  return input
}
const rank=['inventory','observed','local estimate','nearby estimate']
export function palette({biome,nearby=[],radius=128,observed={},inventory={}}){
  if(!Number.isSafeInteger(radius)||radius<0||!Array.isArray(nearby))throw Error('Invalid search area')
  counts(observed,'observed')
  counts(inventory,'inventory')
  const raw=new Set([...Object.keys(trees).map(w=>w+'_log'),'stone','sand','red_sand','terracotta','white_wool'])
  for(const id of Object.keys(observed))if(!raw.has(id))throw Error('Unsupported observation '+id)
  const sources=new Map()
  function add(id,evidence,detail){
    if(!sources.has(id))sources.set(id,{id,evidence,...detail})
    else if(evidence==='observed')sources.get(id).alsoObserved=detail.count
  }
  for(const [id,count] of Object.entries(inventory))if(count)add(id,'inventory',{count})
  for(const [id,count] of Object.entries(observed))if(count)add(id,'observed',{count})
  function scout(name,distance,kind){
    for(const id of estimate(name))if(observed[id]!==0)add(id,kind,{biome:name,distance})
  }
  scout(biome,0,'local estimate')
  for(const {biome:name,distance} of [...nearby].sort((a,b)=>a.distance-b.distance)){
    if(!Number.isSafeInteger(distance)||distance<0)throw Error('Invalid distance')
    if(distance<=radius)scout(name,distance,'nearby estimate')
  }
  const roles={walls:[],floor:[],roof:[],trim:[],stairs:[],slabs:[],foundation:[],windows:[],entry:[],light:[],furnishing:[]}
  function offer(role,id,inputs,method){
    // Finished stock can be used even when its recipe is unavailable.
    const stock=inventory[id]>0
    if(!stock&&inputs.some(i=>!sources.has(i)))return
    const refs=(stock?[id]:inputs).map(i=>sources.get(i))
    const evidence=rank[Math.max(...refs.map(r=>rank.indexOf(r.evidence)))]
    roles[role].push({id,evidence,inputs:[...new Set(refs.map(r=>r.id))],method:stock?'Use held items only':method})
  }
  const logs=Object.keys(trees).map(w=>w+'_log').filter(id=>sources.has(id))
  const score=id=>rank.indexOf(sources.get(id).evidence)
  logs.sort((a,b)=>score(a)-score(b)||(sources.get(a).distance??0)-(sources.get(b).distance??0)||
    (sources.get(b).count??0)-(sources.get(a).count??0))
  const timber=Object.keys(inventory).find(id=>inventory[id]&&id.endsWith('_planks'))??logs[0]
  const wood=timber?[timber]:[]
  const table=inventory.crafting_table?['crafting_table']:wood
  const tool=Object.keys(inventory).find(id=>inventory[id]&&id.endsWith('_pickaxe'))
  const pick=tool?[tool]:wood
  const mining=pick.length?pick:['wooden_pickaxe']
  const stone=inventory.cobblestone?['cobblestone']:['stone',...mining]
  const bench=table.length?table:['crafting_table']
  function shaped(base,inputs,note){
    for(const [role,shape] of [['roof','stairs'],['stairs','stairs'],['slabs','slab']])
      offer(role,base+'_'+shape,[...new Set([...inputs,...bench])],note+' + crafting table')
  }
  for(const species of Object.keys(trees)){
    const log=species+'_log',planks=species+'_planks'
    const boards=inventory[planks]?[planks]:[log]
    for(const role of ['walls','floor'])offer(role,planks,boards,'Split logs into planks by hand')
    offer('trim',log,[log],'Keep bark on corner posts')
    offer('trim','stripped_'+log,[log,...boards,...bench],'Craft a wooden axe and strip in place')
    shaped(species,boards,'Use planks')
    offer('entry',species+'_door',[...boards,...bench],'Six planks at table')
    offer('windows',species+'_fence',[...boards,...bench],'Planks and sticks at table for open lattice')
  }
  for(const [base,inputs,note] of [
    ['cobblestone',stone,'Wooden pick or better on stone'],
    ['sandstone',['sand'],'Hand craft four sand per block'],
    ['red_sandstone',['red_sand'],'Hand craft four red sand per block']
  ]){
    for(const role of ['foundation','walls','floor','trim'])offer(role,base,inputs,note)
    shaped(base,inputs,note)
  }
  offer('walls','terracotta',['terracotta',...mining],'Mine exposed terracotta with a pick')
  const boards=wood.length?wood:['oak_planks']
  const kiln=inventory.furnace?['furnace']:[...stone,...bench]
  offer('furnishing','crafting_table',boards,'Four planks')
  offer('furnishing','chest',[...boards,...bench],'Eight planks at table')
  offer('furnishing','barrel',[...boards,...bench],'Six planks and two wooden slabs at table')
  offer('furnishing','furnace',[...stone,...bench],'Eight cobblestone at table')
  if(inventory.white_bed||(inventory.white_wool??0)+(observed.white_wool??0)>=3){
    offer('furnishing','white_bed',[...boards,'white_wool',...bench],'Three white wool and three planks at table per sleeper')
    const bed=roles.furnishing.find(o=>o.id==='white_bed')
    if(bed&&!inventory.white_bed&&(inventory.white_wool??0)<3&&bed.evidence==='inventory')bed.evidence='observed'
  }
  offer('windows','glass_pane',['sand',...kiln,...boards,...bench],'Smelt sand with wood fuel, then six glass at table')
  const fuel=['coal','charcoal'].find(id=>inventory[id])
  const sticks=inventory.stick?['stick']:boards
  offer('light','torch',fuel?[fuel,...sticks]:[logs[0]??'oak_log',...kiln,...boards],
    fuel?'Combine held fuel with sticks':'Smelt logs with plank fuel for charcoal, combine with sticks. Support from below')
  if(inventory.lantern||inventory.iron_nugget>=8)
    offer('light','lantern',['torch','iron_nugget',...bench],'Only with a torch and eight held iron nuggets at table')
  for(const options of Object.values(roles)){
    options.sort((a,b)=>rank.indexOf(a.evidence)-rank.indexOf(b.evidence)||
      Math.max(...a.inputs.map(i=>sources.get(i).distance??0))-Math.max(...b.inputs.map(i=>sources.get(i).distance??0)))
  }
  return {biome,radius,sources:[...sources.values()],roles,
    missing:Object.keys(roles).filter(role=>!roles[role].length)}
}

export function commission(p){
  return [
    'Alder & Willow — design a compact early survival home for two. Site biome — '+p.biome+'.',
    'Recess the entry and repeat corner details. Keep storage accessible and leave a two-wide route through the room.',
    p.roles.roof.length&&p.roles.slabs.length?'Overhang the walls with stair eaves and cap the ridge with matching slabs.':
      'Use full wall blocks for a flat roof if needed. Leave space to extend the shelter after scouting.',
    'Scouting notes — '+p.sources.map(s=>s.id+' ('+s.evidence+', '+(s.count??(s.biome+' at '+s.distance+' blocks'))+(s.alsoObserved?', also observed '+s.alsoObserved:'')+')').join(', '),
    'Use only listed materials. Include available furnishings and light the entry and work area where possible. Prefer the first workable finish per role. Estimates require scouting within '+p.radius+' blocks. Observations are sightings only. Check quantities before building. Flag missing roles, reserve bed space if wool is unavailable and never hang torches.',
    ...Object.entries(p.roles).map(([role,list])=>role+' — '+(list.map(o=>o.id+' ('+o.evidence+', '+o.method+')').join(' or ')||'unresolved'))
  ].join('\n')
}

export function checkItems(p,items){
  const allowed=new Map(Object.values(p.roles).flat().map(o=>[o.id,o]))
  return Object.entries(counts(items,'items')).map(([id,count])=>{
    const option=allowed.get(id)
    const held=p.sources.find(s=>s.id===id&&s.evidence==='inventory')?.count??0
    return {id,count,held,shortfall:Math.max(0,count-held),status:held>=count?'held':
      !option?'outside palette':option.evidence==='inventory'&&option.inputs[0]===id?'restock':'verify inputs'}
  })
}
