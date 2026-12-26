// Design coordinates: +z south, +y up, ground surface at y=0.
// Coordinates name occupied cells. Door and bed halves share one item cost.
export const briefs = [
  {name:'Foxglove', form:'ell', palette:'Hearth', width:13, depth:9, extension:4,
    note:'A projecting cross gable shelters the garden. A small dormer breaks up the long roof above the porch.'},
  {name:'Reedwatch', form:'tower', palette:'Verdigris', width:15, depth:9, extension:3,
    note:'A stone lookout rises above the covered walk. A broad overhang shades the upper windows.'},
  {name:'Rowan Hall', form:'court', palette:'Rowan', width:17, depth:9, extension:3,
    note:'Twin gables frame a sheltered entrance court. Each wing has a reading nook overlooking the garden.'}
]
export const palettes = {
  Hearth:['spruce','dark_oak','stripped_birch_log','oak'],
  Verdigris:['oxidized_cut_copper','deepslate_tiles','calcite','spruce'],
  Rowan:['mangrove','dark_oak','white_terracotta','spruce']
}
export const phases=['Footings','Frame','Walls','Loft','Roof','Fittings','Garden']
export function design(brief,seed=7) {
  const {width,depth,extension,form,palette}=brief
  if(!Object.hasOwn(palettes,palette)||!['ell','tower','court'].includes(form)||
    ![13,15,17,19].includes(width)||width< (form==='court'?17:13)||
    ![9,11].includes(depth)||![3,4,5].includes(extension)||!Number.isInteger(seed))throw Error('Invalid cottage brief')
  let n=seed>>>0
  const rnd=()=> (n=(Math.imul(n,1664525)+1013904223)>>>0)/4294967296
  const [roof,edge,wall,trim]=palettes[palette]
  const cells=new Map(), key=(x,y,z)=>[x,y,z].join(',')
  function put(x,y,z,id,phase=2,state={}){
    cells.set(key(x,y,z),{x,y,z,id,phase,state})
  }
  const get=(x,y,z)=>cells.get(key(x,y,z))
  const clear=(x,y,z)=>cells.delete(key(x,y,z))
  const rock=()=>rnd()<.18?'mossy_cobblestone':rnd()<.47?'stone_bricks':'cobblestone'
  const log='dark_oak_log', plank=trim+'_planks'
  const shape=(id,suffix)=>id.replace(/tiles$/,'tile')+'_'+suffix
  function post(x,z,a,b,id=log,phase=1){for(let y=a;y<=b;y++)put(x,y,z,id,phase)}
  function stair(x,y,z,material,facing,phase=4,half='bottom'){
    put(x,y,z,shape(material,'stairs'),phase,{facing,half})
  }
  function beam(x,y,z,axis='x'){put(x,y,z,log,1,{axis})}
  function light(x,y,z,hanging=false){put(x,y,z,'lantern',5,{hanging})}
  function slab(x,y,z,material,phase=4,type='bottom'){put(x,y,z,shape(material,'slab'),phase,{type})}
  const X=(width-1)/2,Z=(depth-1)/2,F=Z+extension
  const tower=form==='tower', twin=form==='court', door=twin?0:tower?-2:3
  const wings=twin?[-X+3,X-3]:[tower?X-3:-X+3]
  const wing=x=>wings.some(c=>Math.abs(x-c)<=3)
  // The union of the hall and wings defines both perimeter and internal openings.
  const inside=(x,z)=>Math.abs(x)<=X&&z>=-Z&&(z<=Z||z<=F&&wing(x))
  const boundary=(x,z)=>inside(x,z)&&[[1,0],[-1,0],[0,1],[0,-1]].some(([a,b])=>!inside(x+a,z+b))
  const ground=(x,z)=>-1-(x<-X+2&&z>1&&(!tower||z<F-1)?1:0)-(z<-Z-1?1:0)

  for(let x=-X;x<=X;x++)for(let z=-Z;z<=F;z++){
    if(!inside(x,z))continue
    const outer=boundary(x,z),end=z===F||z===-Z||z===Z&&!wing(x)
    const center=wings.find(c=>Math.abs(x-c)<=3)
    const strong=end?(Math.abs(x)===X||z===F&&Math.abs(x-center)===3||
      z===Z&&Math.abs(x-door)===2||z===-Z&&(x+X)%4===0):[Z,0,-Z,F].includes(z)
    for(let y=ground(x,z)+1;y<=0;y++)put(x,y,z,outer||y<0?rock():plank,0)
    if(!outer)continue
    put(x,1,z,rock(),0)
    for(let y=2;y<=4;y++)put(x,y,z,wall)
    beam(x,5,z,end?'x':'z')
    if(end||z>Z)put(x,6,z,wall,2)
    if(strong){post(x,z,1,5);continue}
    const window=end?(z===F?Math.abs(x-center)<=1:z===-Z?(x+X)%4===2:Math.abs(x-door)===3):Math.abs(z)===2
    if(window){
      post(x,z,2,3,'glass_pane',2)

    }
  }
  // The stairwell rises toward the back. Keep its run clear of loft flooring.
  const ladderX=-X+1,start=tower?2:3
  for(let x=-X+1;x<X;x++)for(let z=-Z+1;z<F;z++)
    if(inside(x,z)&&!boundary(x,z)&&!(x===ladderX&&z>=start-4&&z<=start))put(x,5,z,plank,3)
  for(let i=0;i<5;i++)stair(ladderX,1+i,start-i,'spruce','north',3)
  // Hall roof and the infill between its two slopes.
  for(let z=-Z;z<=Z;z++){
    for(const side of [-X,X])for(let y=6;y<=6+Z-Math.abs(z);y++)
      put(side,y,z,z===0||y===6?log:wall,1)
    if(Math.abs(z)<=1)for(const side of [-X,X])post(side,z,7,8,'glass_pane',2)
  }
  function hallRoof(r,from,to,base){
    for(let i=from;i<=to;i++)for(let j=-r;j<=r;j++){
      const x=i,z=j
      const y=base+r-Math.abs(j),m=i===from||i===to?edge:roof
      if(get(x,y+1,z)?.phase===4)continue
      if(!j)slab(x,y,z,edge)
      else stair(x,y,z,m,j<0?'south':'north')
    }
  }
  hallRoof(Z+1,-X-1,X+1,6)
  function face(c,z,r,base){
    for(let j=-r;j<=r;j++)for(let y=base;y<=base+r-Math.abs(j);y++)
      put(c+j,y,z,y===base||!j||Math.abs(j)===base+r-y?log:wall,1)
    for(let j=-1;j<=1;j++)for(let y=base+1;y<base+r;y++)
      if(Math.abs(j)<base+r-y+1)put(c+j,y,z,'glass_pane',2)
    for(const j of [-2,2])post(c+j,z,base,base+1,log)
    for(let j=-1;j<=1;j++)slab(c+j,base,z+1,trim,5,'top')
  }
  if(!tower)for(const c of wings){
    face(c,F,3,6)
    // Merge the two pitched surfaces at their valley, leaving headroom inside.
    for(let x=c-4;x<=c+4;x++)for(let z=1;z<=Z+1;z++){
      const high=10-Math.abs(x-c),low=6+Z+1-z
      if(high>low&&get(x,low,z)?.phase===4)clear(x,low,z)
    }
    for(let j=-4;j<=4;j++){
      const start=Math.max(1,Z+1-4+Math.abs(j))
      gableStrip(c,j,start,F+1,10)
    }
  }
  function gableStrip(c,j,start,end,ridge){
    for(let z=start;z<=end;z++){
      if(!j)slab(c,ridge,z,edge)
      else stair(c+j,ridge-Math.abs(j),z,z===end?edge:roof,j<0?'east':'west')
    }
  }
  if(form==='ell'){
    // Small south dormer with a recessed two-block window.
    for(let j=-1;j<=1;j++){
      for(let z=Z-1;z<=Z+1;z++){
        for(let y=6+Z+1-z;y<=8-Math.abs(j);y++)clear(door+j,y,z)
        if(z===Z+1||j)post(door+j,z,6,8-Math.abs(j),j?log:'glass_pane',j?1:2)
      }
    }
    for(let j=-2;j<=2;j++)gableStrip(door,j,Z-2+Math.abs(j),Z+2,9)
    slab(door,6,Z+2,trim,5,'top')
  }
  if(tower){
    const c=wings[0],tz=F-3
    for(let dx=-3;dx<=3;dx++)for(let dz=-3;dz<=3;dz++){
      const r=Math.max(Math.abs(dx),Math.abs(dz)),x=c+dx,z=tz+dz
      for(let y=6;y<=12;y++){
        if(r<3){clear(x,y,z);continue}
        put(x,y,z,y===10||y===12?log:rock(),1)
        if((!dx||!dz)&&[7,8,11].includes(y))put(x,y,z,'glass_pane',2)
        if(y===11&&Math.abs(dx*dz)===9)put(x,y,z,log,1)
      }
      if(r<3&&!(dx===-2&&dz===-1))put(x,10,z,plank,3)
    }
    for(let y=6;y<=10;y++)put(c-2,y,tz-1,'ladder',3,{facing:'east'})
    for(let dx=-4;dx<=4;dx++)for(let dz=-4;dz<=4;dz++){
      const r=Math.max(Math.abs(dx),Math.abs(dz)),x=c+dx,z=tz+dz
      const facing=Math.abs(dx)>Math.abs(dz)?dx>0?'west':'east':dz>0?'north':'south'
      if(r===4)slab(x,12,z,edge,4,'top')
      else if(r)stair(x,16-r,z,edge,facing)
      else{put(x,16,z,'deepslate_tiles',4);put(x,17,z,'lightning_rod',4,{facing:'up'})}
    }
  }
  // A stone flue runs continuously from the hearth through the roof.
  const flue=tower?-X+2:X-2
  for(let y=1;y<=12;y++)put(flue,y,-2,y===11?'stone_bricks':rock(),1)
  put(flue,1,-1,'furnace',5,{facing:'south'})
  put(flue,13,-2,'cobblestone_wall',4)
  // Recessed doorway and a bracketed porch.
  for(let y=1;y<=2;y++)put(door,y,Z,trim+'_door',5,{facing:'north',half:y===1?'lower':'upper',hinge:'left'})
  for(let dx=-2;dx<=2;dx++){
    const x=door+dx
    for(let z=Z+1;z<=Z+2;z++){
      put(x,0,z,plank,0)
      if(z===Z+1)slab(x,5,z,edge)
      else stair(x,4,z,roof,'north')
    }
    if(Math.abs(dx)===2){
      put(x,1,Z+2,'stone_bricks',0);post(x,Z+2,2,3,trim+'_fence',1)
      stair(x,4,Z+1,trim,'south',1,'top')
    }
    if(Math.abs(dx)===1)light(x,3,Z+2,true)
  }
  for(const c of wings){
    for(const dx of [-2,2])for(let y=2;y<=3;y++)put(c+dx,y,F+1,trim+'_trapdoor',5,{facing:'south',open:true,half:'bottom'})
    for(let dx=-1;dx<=1;dx++)put(c+dx,1,F+1,'oak_leaves',5,{persistent:true})
    for(const dx of [-2,2])stair(c+dx,5,F+1,trim,'north',5,'top')
  }
  // Timber knee braces and deep window boxes on the garden front.
  for(const c of wings){
    for(const dx of [-3,3]){
      post(c+dx,F+1,1,4,log)
      for(let y=ground(c+dx,F+1)+1;y<=0;y++)put(c+dx,y,F+1,rock(),0)
      beam(c+dx,5,F+1,'z')
      if(!tower)stair(c+dx,6,F+1,edge,dx<0?'west':'east',5,'top')
    }
    for(const dx of [-1,1])put(c+dx,2,F+1,'potted_poppy',5)
    for(const dx of [-2,2])light(c+dx,4,F+1,true)
    for(const dx of [-2,2])if(!get(c+dx,1,F-1))put(c+dx,1,F-1,'bookshelf',5)
    for(let x=c-1;x<=c+1;x++)for(let z=F-2;z<=F-1;z++)put(x,1,z,'red_carpet',5)
  }
  // Functional furniture. A clear central aisle connects porch and stairs.
  put(0,1,-Z+1,'crafting_table',5)
  put(1,1,-Z+1,'barrel',5,{facing:'south'})
  put(-1,1,-Z+1,'chest',5,{facing:'south'})
  for(const x of [-2,2]){put(x,1,-Z+1,'bookshelf',5);light(x,2,-Z+1)}
  for(const x of [-1,0,1])slab(x,1,1,'dark_oak',5,'top')
  for(const x of [-1,0,1])put(x,1,2,'red_carpet',5)
  for(const x of [-2,2])stair(x,1,1,'dark_oak',x<0?'west':'east',5)
  for(const x of [-2,1]){
    for(let z=-2;z<=-1;z++)put(x,6,z,'red_bed',5,{part:z===-2?'head':'foot',facing:'north'})
    put(x+1,6,-2,'barrel',5,{facing:'up'});light(x+1,7,-2)
  }
  light(0,4,0,true)

  for(let z=Z+3;z<=F+5;z++){
    const x=door+(z>Z+3?1:0)-(z>F+2?1:0)
    for(const dx of [-1,0,1]){
      put(x+dx,-1,z,rnd()<.3?'gravel':'dirt_path',6)

    }
  }
  const gx=tower?-X-1:X+3,gz=F+1
  for(let x=gx-2;x<=gx+2;x++)for(let z=gz-2;z<=gz+2;z++){
    if(get(x,0,z)||get(x,-1,z))continue
    if(Math.abs(x-gx)===2||Math.abs(z-gz)===2){
      if(x===gx&&z===gz+2)put(x,0,z,'oak_fence_gate',6,{facing:'south'})
      else put(x,0,z,'oak_fence',6)
    }else if(x===gx&&z===gz)put(x,-1,z,'water',6)
    else{put(x,-1,z,'farmland',6);put(x,0,z,'wheat',6,{age:7})}
  }
  for(let x=door-1;x<=door+1;x++)stair(x,0,Z+3,trim,'north',0)
  for(const [x,z] of [[door-2,Z+4],[door+3,F+4]]){
    if(get(x,0,z)||get(x,-1,z))continue
    post(x,z,0,1,'spruce_fence',6);put(x,2,z,'lantern',6)
  }
  // Site dressing is separate from the construction bill.
  const site=new Map()
  function natural(x,y,z,id){if(!get(x,y,z))site.set(key(x,y,z),{x,y,z,id,phase:-1,state:{}})}
  for(let x=-X-6;x<=X+6;x++)for(let z=-Z-6;z<=F+5;z++){
    const radius=(x/(X+6.8))**2+((z-1)/(F+6))**2
    if(radius>1.12+rnd()*.13&&!(Math.abs(x-gx)<=2&&Math.abs(z-gz)<=2)&&!get(x,0,z)&&!get(x,-1,z))continue
    let y=ground(x,z)
    const pond=(x+X+2)**2/12+(z-1)**2/10<1&&z<Z
    if(pond&&x<=-X-1)y=-2
    const grass=pond&&x<=-X-1?'water':'grass_block'
    natural(x,y,z,grass)
    for(let k=y-1;k>=-3;k--)natural(x,k,z,k===-3?'stone':'dirt')
    if(grass==='grass_block'&&!inside(x,z)&&!get(x,y,z)&&!get(x,0,z)&&!get(x,-1,z)&&rnd()<.21)
      natural(x,y+1,z,['poppy','oxeye_daisy','allium','short_grass','short_grass'][Math.floor(rnd()*5)])
  }
  for(const [x,z,h] of [[-X-3,-Z,11],[-X-1,-Z-3,8],[X+3,-Z+1,10],[X+4,1,7],[-X-4,F-2,6]]){
    const base=ground(x,z)+1
    for(let y=0;y<h;y++){
      natural(x,y+base,z,'spruce_log')
      const r=y<3?0:y===h-1?1:y%2===0?2:1
      for(let i=-r;i<=r;i++)for(let j=-r;j<=r;j++)
        if((i||j)&&Math.abs(i)+Math.abs(j)<=r+1&&rnd()>.1)natural(x+i,y+base,z+j,'spruce_leaves')
    }
    natural(x,h+base,z,'spruce_leaves')
  }
  const blocks=[...cells.values()]
  const materials={}
  for(const {id,state} of blocks){
    if(state.half==='upper'||state.part==='head')continue
    if(id==='potted_poppy'){materials.flower_pot=(materials.flower_pot||0)+1;materials.poppy=(materials.poppy||0)+1;continue}
    const item=({farmland:'dirt',dirt_path:'dirt',water:'water_bucket',wheat:'wheat_seeds'})[id]||id
    materials[item]=(materials[item]||0)+1
  }
  return {brief,seed,blocks,site:[...site.values()],materials,door:[door,1,Z],wings,front:F,phases}
}
