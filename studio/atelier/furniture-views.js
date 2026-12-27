// Original block sketches. These intentionally omit entity placement and wiring.
function vignette(name){
 const cells=[]
 function p(x,y,id,z=0,state={}){cells.push({x,y,z,id,state})}
 function line(x,end,y,id,z=0,state={}){for(;x<=end;x++)p(x,y,id,z,state)}
 const plank='spruce_planks',shelf='spruce_trapdoor',top={half:'top'},stone='stone_bricks'
 const seat=(x,z=0)=>p(x,0,'spruce_stairs',z,{facing:'north'})
 for(let z=-1;z<=1;z++)line(-2,2,-1,'birch_planks',z)
 switch(name){
 case 'Fireside settle':
   for(let x=-1;x<=1;x++)seat(x)
   for(const x of [-2,2])p(x,0,shelf,0,{open:true,facing:x===-2?'west':'east'})
   line(-1,1,1,'glass_pane',-1);line(-1,1,0,plank,-1);break
 case 'Food dispenser':
   p(0,0,'dispenser');p(0,1,'iron_block');p(1,0,'barrel');p(-1,0,'iron_block');p(-1,1,'potted_fern');break
 case 'Basin and tap':
   p(-1,0,'quartz_stairs',0,{half:'top'});p(0,0,'hopper');p(1,0,'quartz_stairs',0,{half:'top'})
   for(let y=0;y<=1;y++)line(-1,1,y,stone,-1)
   p(0,1,'lever');break
 case 'Runner table':
   line(-1,1,0,'dark_oak_planks');line(-1,0,1,'red_carpet');p(1,1,'potted_poppy')
   seat(-1,-1);seat(1,-1);break
 case 'Open pantry':
   p(-1,0,'barrel');p(0,0,'barrel');line(-1,0,1,'acacia_trapdoor',0,top)
   p(-1,2,'potted_fern');p(0,2,'lantern')
   for(const x of [-2,1])for(let y=0;y<=1;y++)p(x,y,'acacia_trapdoor',0,{open:true,facing:x===-2?'west':'east'});break
 case 'Foldaway bench':
   p(-2,0,'barrel');p(2,0,'crafting_table');line(-1,1,0,shelf,0,top);p(-2,1,'lantern');break
 case 'Collector cabinet':
   p(0,0,'barrel');p(0,1,'scaffolding');p(0,2,shelf);p(-1,0,'bookshelf');p(1,0,'bookshelf');break
 case 'Smoking grill':
   for(const x of [-1,0]){p(x,0,'campfire');p(x,1,'loom')}
   p(-2,1,shelf);p(1,1,shelf);break
 case 'Bedside drawer':
   p(-1,0,'loom');p(-1,1,shelf)
   for(const z of [0,1])p(0,0,'red_bed',z,{part:z?'foot':'head',facing:'north'})
   p(1,0,'bookshelf');p(1,1,'lantern');break
 case 'Upright piano':
   line(-1,1,0,'loom');line(-1,1,1,'dark_oak_slab');for(const x of [-2,2])p(x,0,'oak_log')
   p(0,0,'dark_oak_slab',1);break
 case 'Wardrobe display':
   for(let y=0;y<2;y++){line(-1,0,y,'barrel');p(0,y,'spruce_door',1,{half:y?'upper':'lower',facing:'south'})}
   line(-1,0,2,'spruce_slab');break
 case 'Game table':
   for(const z of [0,1]){
     line(-1,1,0,'green_wool',z)
     for(const x of [-2,2])p(x,0,shelf,z,{open:true,facing:x===-2?'west':'east'})
   }break
 case 'Automatic smelting wall':
   p(0,0,'chest');p(0,1,'hopper');p(0,2,'furnace');p(0,3,'hopper');p(0,4,'chest');p(1,2,'hopper');p(1,3,'barrel');break
 case 'Book selector':case 'Page switch':
   line(-1,1,0,plank);p(-1,1,name==='Page switch'?'lectern':'chiseled_bookshelf')
   p(0,1,'comparator');p(1,1,'redstone_lamp');break
 case 'Painting passage':
   for(const x of [-1,1])for(let y=0;y<2;y++)p(x,y,'bookshelf')
   line(-1,1,2,plank);p(0,0,'red_carpet');break
 case 'Hopper shutoff':
   p(-1,0,'chest');p(-1,1,'hopper');p(-1,2,'barrel');p(0,0,stone);p(0,1,stone);p(0,1,'lever',1);break
 default:throw Error(name)
 }
 return cells
}
for(const card of cards){
 const c=document.createElement('canvas')
 card.prepend(c)
 const cells=vignette(card.querySelector('h2').textContent)
 const scene=renderer(c);scene.load(cells)
 new ResizeObserver(()=>{
   if(!c.clientWidth)return
   const f=fitModel(cells,-.47,.44,c)
   scene.draw(-.47,.44,f.zoom*.91,false,false,f.focus)
 }).observe(c)
}
