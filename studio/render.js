// Orthographic software renderer. The same block list drives cutaways and quantities.
const colors={
 cherry:0xefaeb7,cherry_log:0x532f45,cherry_leaves:0xf5b8cd,acacia:0xbf6036,acacia_log:0x665952,
 jungle:0xc18b62,jungle_log:0x604534,mangrove_log:0x514138,pale_oak:0xe4dfd7,pale_oak_log:0x675f54,
 smooth_sandstone:0xecd7a2,cut_sandstone:0xe2c48d,chiseled_sandstone:0xd8b880,
 orange_terracotta:0xb35b34,red_terracotta:0x974339,yellow_terracotta:0xc18b30,brown_terracotta:0x684437,
 stripped_acacia_log:0xb7653d,stripped_cherry_log:0xe6a093,stripped_dark_oak_log:0x604331,
 loom:0xae8553,iron_block:0xc1c3c0,quartz:0xe1dacd,quartz_block:0xe8e1d9,hopper:0x52575b,
 lever:0x635b51,dispenser:0x74777a,scaffolding:0xd6a54c,lectern:0x966339,comparator:0xbcb5aa,
 chiseled_bookshelf:0xbd8d52,redstone_lamp:0xc57930,redstone_torch:0xef4843,
 grindstone:0x949693,smithing_table:0x55392d,moss:0x789242,sweet_berry_bush:0x476332,
 moss_block:0x758a42,mud_bricks:0x92654d,seagrass:0x489a71,azalea:0x668838,flowering_azalea:0x7d984a,
 azalea_leaves:0x6b973c,flowering_azalea_leaves:0x789949,podzol:0x89603d,
 bamboo:0x8fa14b,lily_pad:0x497345,cactus:0x58853c,dead_bush:0x976337,pink_petals:0xf7a4b7,fern:0x689241,
 smooth_stone:0x9f9c97,stone_brick_wall:0x898883,snow:0xf2f7f9,snow_block:0xe4f0f6,
 sand:0xe6d69d,sandstone:0xead197,red_sandstone:0xbc6332,terracotta:0x995d46,birch_log:0xd4d0bc,
 pale_oak_leaves:0xa0aa98,jungle_leaves:0x417d47,mangrove_leaves:0x457342,acacia_leaves:0x7c913e,
 dark_oak_leaves:0x2d593b,birch_leaves:0x7b9d4f,
 birch:0xe6cb91,stone_brick:0x8a8b85,bricks:0xa55543,brick:0xa55543,polished_andesite:0x989992,andesite:0x80817e,
 white:0xf9ebd1,light_gray:0xbcb7a9,gray:0x4f5458,black:0x282525,brown:0x774830,
 yellow:0xf8bf39,orange:0xee8332,red:0xbb4037,green:0x67742d,lime:0x85be38,
 blue:0x3f508a,light_blue:0x69aacc,cyan:0x208486,purple:0x803fa0,magenta:0xcf549e,pink:0xed98ad,
 composter:0x8d5836,oak_sapling:0x5b843d,carrots:0x8aac37,
 coarse_dirt:0x79543a,stripped_spruce_log:0x855735,stripped_oak_log:0xb68e5a,chain:0x484957,
 smoker:0x675242,stonecutter:0x968574,blast_furnace:0x505359,anvil:0x444449,
 alder:0x3d799d,willow:0xe4954c,grass_block:0x90a958,dirt:0x876347,stone:0x817e74,water:0x58a7ac,dirt_path:0xc4a06d,gravel:0xb8a589,
 spruce:0x765035,dark_oak:0x513330,oak:0xc28a4b,mangrove:0xad4137,oxidized_cut_copper:0x459b90,deepslate_tiles:0x41445b,
 oak_log:0x735037, dark_oak_log:0x573528,spruce_log:0x503728,stripped_birch_log:0xffe0ad,calcite:0xf4e9d7,white_terracotta:0xeabda6,
 cobblestone:0x988b7d,mossy_cobblestone:0x898963,stone_bricks:0xa39a8e,glass_pane:0xffbc67,
 spruce_leaves:0x35684a,oak_leaves:0x6c9144,short_grass:0x679440,poppy:0xef4e35,oxeye_daisy:0xfff7db,allium:0xc88cea,wheat:0xffc443,
 lantern:0xffad35,iron:0x39363c,lightning_rod:0xba653f,red_bed:0xb64532,pillow:0xffeacd,
 chest:0xc28133,barrel:0x936242,crafting_table:0xb57542,bookshelf:0x995936,furnace:0x65615c,farmland:0x63442d
}
function style(id){
  if(colors[id])return id
  if(id.endsWith('_wall'))return id.slice(0,-5)
  if(id==='ladder')return 'oak'
  return id.replace(/_(pressure_plate|carpet|bed|wool|planks|stairs|slab|fence_gate|fence|door|trapdoor)$/,'').replace(/^deepslate_tile$/,'deepslate_tiles')
}
const dir={north:[0,-1],south:[0,1],east:[1,0],west:[-1,0]}
// Direction runs from the pane to its neighbour. Shared by both cameras and review.
export function paneConnects(block,dx,dz){
  if(!block)return false
  const {id,state={}}=block
  if(id.endsWith('_pane')||id==='iron_bars'||id.endsWith('_wall'))return true
  if(id.endsWith('_stairs')){
    const [x,z]=dir[state.facing]||[]
    return x===-dx&&z===-dz
  }
  if(id.endsWith('_slab'))return state.type==='double'
  return !/(door|fence|fence_gate|lantern|ladder|bed|chest|carpet|leaves|chain|torch|wall_sign|flower_pot|campfire|hopper|anvil|rod|sapling|pressure_plate|candle|button|grindstone|lectern|stonecutter)$/.test(id)
    && !/^(air|water|lava|short_grass|fern|wheat|carrots|poppy|oxeye_daisy|allium|lever|potted_.*)$/.test(id)
}
export function geometry(blocks){
  const byKey=new Map(blocks.map(b=>[b.x*4096+b.y*64+b.z,b]))
  const occupied=new Map(blocks.map(b=>[b.x*4096+b.y*64+b.z,b.id]))
  const boxes=[],cubes=new Set()
  for(const {x,y,z,id,state:s,crew} of blocks){
    const m=style(id), key=x*4096+y*64+z
    function box(a=0,b=0,c=0,w=1,h=1,d=1,color=m){boxes.push([x+a,y+b,z+c,w,h,d,crew||color,key])}
    const [u,v]=dir[s.facing]||[0,1]
    if(id.startsWith('potted_')||id==='flower_pot'){
      box(.28,0,.28,.44,.38,.44,'mangrove');if(id!=='flower_pot'){
        box(.43,.38,.43,.13,.36,.13,'short_grass')
        const plant=id.slice(7)
        box(.29,.65,.29,.42,.29,.42,colors[plant]?plant:'oak_leaves')
      }
    }else if(id.endsWith('_carpet'))box(0,0,0,1,.065,1)
    else if(id.endsWith('_stairs')){
      const t=s.half==='top'?.5:0
      box(0,t,0,1,.5,1);box(u>0?.5:0,.5-t,v>0?.5:0,u?.5:1,.5,v?.5:1)
    }else if(id.endsWith('_slab'))box(0,s.type==='top'?.5:0,0,1,.5,1)
    else if(id.endsWith('_pane')){
      const a=7/16,t=2/16
      box(a,0,a,t,1,t,'glass_pane')
      for(const [dx,dz] of Object.values(dir)){
        if(!paneConnects(byKey.get(key+dx*4096+dz),dx,dz))continue
        const X=dx<0?0:dx?1-a:a,Z=dz<0?0:dz?1-a:a
        box(X,0,Z,dx?a:t,1,dz?a:t,'glass_pane')
      }
    }else if(id.includes('fence')){
      box(.35,0,.35,.3,1,.3)
      for(const e of [-1,1])for(const a of [0,1]){
        if(!occupied.get(key+e*(a?4096:1))?.includes('fence'))continue
        for(const h of [.33,.74])box(a?e<0?0:.5:.43,h,a?.43:e<0?0:.5,a?.5:.14,.14,a?.14:.5)
      }
    }else if(id==='chain')box(.43,0,.43,.14,1,.14)
    else if(id==='anvil'){
      box(.15,0,.15,.7,.25,.7);box(.32,.25,.32,.36,.4,.36);box(0,.65,.18,1,.35,.64)
    }else if(id==='stonecutter'){
      box(0,0,0,1,.56,1);box(.2,.56,.46,.6,.36,.08,'iron')
    }else if(id==='torch'){
      box(.43,0,.43,.14,.52,.14,'spruce');box(.41,.5,.41,.18,.18,.18,'lantern')
    }else if(id==='lantern'){
      box(.25,.15,.25,.5,.57,.5);box(.2,.07,.2,.6,.1,.6,'iron');box(.2,.72,.2,.6,.12,.6,'iron');box(.43,.84,.43,.14,.16,.14,'iron')
    }else if(id.endsWith('door')){
      if(id.endsWith('_trapdoor')&&!s.open){box(0,s.half==='top'?.8125:0,0,1,.1875,1);continue}
      const panel=(a,b,c,w,h,d,color)=>u?box(u>0?c:1-c-d,b,a,d,h,w,color):box(a,b,v>0?c:1-c-d,w,h,d,color)
      panel(0,0,0,1,1,.1875)
      for(const k of [.1,.8])panel(0,k,.1875,1,.09,.035,'dark_oak')
      if(s.half==='lower')panel(.72,.77,.19,.14,.13,.06,'lantern')
    }else if(id==='ladder'){
      for(let i=.1;i<1;i+=.26){
        if(u)box(u>0?0:.85,i,0,.15,.1,1)
        else box(0,i,v>0?0:.85,1,.1,.15)
      }
    }else if(id==='loom'){
      box()
      for(let i=0;i<7;i++)box(.065+i*.13,.65,.99,.065,.25,.02,'dark_oak')
      box(.085,.13,.99,.83,.41,.025,'oak');box(.4,.36,1,.2,.06,.05,'iron')
    }else if(id==='hopper'){
      box(0,.47,0,1,.53,1);box(.12,.995,.12,.76,.01,.76,'iron')
      box(.21,.19,.21,.58,.28,.58);box(.37,0,.37,.26,.19,.26)
    }else if(id==='lever'){
      box(.34,.25,.02,.32,.42,.19,'stone');box(.44,.41,.19,.12,.14,.46,'oak')
    }else if(id==='comparator'){
      box(0,0,0,1,.12,1);for(const i of [.2,.68])box(i,.12,.23,.12,.24,.12,'redstone_torch')
    }else if(id==='scaffolding'){
      for(const a of [.02,.88])for(const c of [.02,.88])box(a,0,c,.1,1,.1)
      box(0,.9,0,1,.1,1)
    }else if(id==='lectern'){
      box(0,0,0,1,.14,1);box(.25,.14,.25,.5,.65,.5);box(0,.79,0,1,.2,1)
      box(.1,.99,.12,.8,.08,.76,'pillow')
    }else if(id==='dispenser'){
      box();box(.29,.29,.99,.42,.42,.02,'iron')
    }else if(id==='bookshelf'||id==='chiseled_bookshelf'){
      box()
      for(const j of [0,.5])for(let i=0;i<5;i++)box(.04+i*.185,.04+j,.99,.15,.37,.04,['mangrove','oak','spruce_leaves','red_bed','oxidized_cut_copper'][i])
    }else if(id.endsWith('_bed')){
      for(const a of [.05,.8])for(const c of [.05,.8])box(a,0,c,.15,.23,.15,'oak')
      box(0,.19,0,1,.12,1,'oak');box(0,.31,0,1,.25,1)
      if(s.part==='head')box(.1+Math.max(0,u)*.37,.56,.1+Math.max(0,v)*.37,u?.43:.8,.07,v?.43:.8,'pillow')
    }else if(id==='barrel'){
      box(.01,0,.01,.98,.99,.98)
      for(const k of [.12,.79])box(0,k,0,1,.075,1,'iron')
      box(.085,.99,.085,.83,.01,.83,'oak');box(.19,1,.21,.14,.01,.14,'dark_oak')
    }else if(id==='composter'){
      for(const i of [0,.85]){
        box(i,0,0,.15,1,1);box(.15,0,i,.7,1,.15)
      }
      box(.15,0,.15,.7,.2,.7,'dirt')
    }else if(id==='chest'){
      box(.06,0,.06,.88,.87,.88);box(.05,.53,.05,.9,.05,.9,'dark_oak')
      box(.43+u*.43,.45,.43+v*.43,.14,.24,.14,'light_gray')
    }else if(id==='crafting_table'){
      box();for(const a of [.1,.35,.6])for(const b of [.1,.35,.6])box(a,1,b,.22,.01,.22,'dark_oak')
    }else if(['furnace','smoker','blast_furnace'].includes(id)){
      box();box(.18+u*.19,.2,.18+v*.19,.64,.38,.64,'iron')
    }else if(id==='lightning_rod'||id.endsWith('_wall')){
      const w=id==='lightning_rod'?.18:.55;box((1-w)/2,0,(1-w)/2,w,1,w)
    }else if(id==='azalea'||id==='flowering_azalea'){
      box(.41,0,.41,.18,.42,.18,'oak_log');box(.04,.34,.04,.92,.58,.92)
      if(id==='flowering_azalea')for(const c of [.1,.65])box(c,.85,.3,.22,.12,.24,'pink')
    }else if(id==='seagrass'){
      box(0,0,0,1,.93,1,'water')
      for(const a of [.17,.55])box(a,.81,.35,.16,.15,.21)
    }else if(id.endsWith('_pressure_plate')){
      box(.06,0,.06,.88,.06,.88)
    }else if(id==='grindstone'){
      for(const a of [.16,.7])box(a,0,.42,.14,.7,.16,'oak')
      box(.28,.24,.18,.44,.68,.64)
    }else if(id==='smithing_table'){
      box();box(0,.73,0,1,.27,1,'iron')
    }else if(id==='sweet_berry_bush'){
      box(.1,0,.1,.8,.74,.8)
      for(const a of [.2,.57])for(const c of [.23,.67])box(a,.71,c,.12,.12,.12,'red')
    }else if(id==='campfire'){
      for(const i of [.07,.71]){
        box(i,0,.02,.22,.22,.96,'spruce_log')
        box(.02,.2,i,.96,.22,.22,'spruce_log')
      }
      if(s.lit!==false){
        box(.29,.19,.29,.42,.49,.42,'orange')
        box(.35,.48,.35,.23,.38,.23,'lantern')
      }
    }else if(id==='dead_bush'||id==='fern'){
      box(.44,0,.44,.12,.64,.12)
      for(const i of [-1,1])for(const j of [-1,1]){
        box(.42+i*.13,.24,.42+j*.13,.16,.14,.16)
        box(.43+i*.25,.35,.43+j*.25,.14,.25,.14)
      }
    }else if(id==='cactus'){
      box(.065,0,.065,.87,1,.87)
    }else if(id==='lily_pad'||id==='pink_petals'||id==='snow'){
      box(0,0,0,1,id==='snow'?.125:.025,1)
    }else if(id==='oak_sapling'){
      box(.44,0,.44,.12,.6,.12,'oak_log');box(.21,.37,.21,.58,.52,.58)
    }else if(id==='carrots'){
      for(const a of [.1,.55])for(const c of [.1,.55]){
        box(a+.05,0,c+.05,.19,.14,.19,'lantern');box(a,.13,c,.29,.4,.29)
      }
    }else if(['poppy','oxeye_daisy','allium','short_grass','wheat'].includes(id)){
      if(id==='wheat'||id==='short_grass'){
        for(let i=0;i<4;i++)box(.1+(i%2)*.45,0,.13+Math.floor(i/2)*.45,.21,id==='wheat'?.8:.23+i*.08,.2)
      }else{box(.43,0,.43,.13,.5,.13,'short_grass');box(.29,.46,.29,.42,.35,.42)}
    }else if(id==='water'||id==='dirt_path'||id==='farmland')box(0,0,0,1,.93,1)
    else {box();cubes.add(key)}
  }
  const lights=blocks.filter(b=>(b.id==='lantern'||b.id==='torch'||b.id==='glass_pane')&&!b.crew)
  return {boxes,occupied,cubes,lights}
}
function hash(x,y,z){
 let v=Math.imul(x,1597334677)^Math.imul(y,3812015801)^Math.imul(z,2798796415)
 v=Math.imul(v^(v>>>16),2246822519);return ((v^(v>>>13))>>>0)/4294967296
}
const tiles=new Map()
function texture(id,top){
 const key=id+top
 if(tiles.has(key))return tiles.get(key)
 const pixels=new Float32Array(256)
 for(let i=0;i<256;i++){
   const x=i%16,y=i>>4
   let a=1+(hash(x,y,13)-.5)*.13
   if(['spruce','dark_oak','mangrove','oak','birch','acacia','cherry','jungle'].includes(id)){
     a+=(hash(x>>2,y,1)-.5)*.13
     if(y%4===3||(x+(y>>2)*7)%16===0)a-=.19
     else if(y%4===0)a+=.06
   }else if(id.endsWith('_log')){
     a+=top?Math.max(Math.abs(x-8),Math.abs(y-8))%3===1?-.1:0:(hash(x,y>>3,5)-.5)*.23
   }else if(id.includes('stone')||id==='deepslate_tiles'){
     const row=y>>2,col=x+row*5
     a+=(hash(col>>3,row,4)-.5)*.23
     if(y%4===3||col%8===0)a-=.19
   }else if(id.endsWith('leaves')||id==='grass_block')a+=(hash(x>>1,y>>1,12)-.5)*.27
   else if(id==='oxidized_cut_copper')a+=x%8===0||y%8===0?-.19:.02
   else if(id==='glass_pane')a+=y*.014
   else if(id==='barrel'||id==='chest')a+=y===2||y===13?-.5:0
   else if(id==='furnace'&&!top&&x>2&&x<13&&y>3&&y<10)a-=.7
   pixels[i]=a
 }
 tiles.set(key,pixels);return pixels
}
// Inclusive room bounds. Expose the near two walls for the initial southwest view.
function cutaway([x,z,X,Z,y]){
  return {
    center:[(x+X+1)/2,y+2.1,(z+Z+1)/2],
    zoom:Math.min(33/(X-x+1),24/(Z-z+3))*.86,
    visible:b=>b.x>=x&&b.x<=X&&b.z>=z&&b.z<=Z&&b.y>=y&&(b.y===y||b.z!==Z&&b.x!==x)
  }
}
export function renderer(canvas,overrides={}){
 const ctx=canvas.getContext('2d')
 let scene
 function load(blocks){scene=geometry(blocks)}
 function draw(angle,pitch,zoom,fast=false,night=false,[cx,cy,cz]=[.5,3.5,1]){
   const scale=fast?.85:Math.min(2.4,Math.max(1.6,window.devicePixelRatio||1))
   const W=canvas.width=Math.round(canvas.clientWidth*scale),H=canvas.height=Math.round(canvas.clientHeight*scale)
   const k=Math.min(W/37,H/27)*zoom,cs=Math.cos(angle),sn=Math.sin(angle),v=Math.sin(pitch),u=Math.cos(pitch)
   const image=ctx.createImageData(W,H),rgba=image.data,depth=new Float32Array(W*H).fill(-1e5)
   const bx=[cs*k,sn*v*k,sn*u],by=[0,-u*k,v],bz=[-sn*k,cs*v*k,cs*u]
   const {boxes,occupied,cubes,lights}=scene
   let warmth=0
   const solid=key=>{
     const id=occupied.get(key)
     return id&&!['short_grass','allium','poppy','oxeye_daisy','lantern','wheat','glass_pane'].includes(id)&&!id.includes('fence')
   }
   // Rasterize each visible box face in its local axes. Depth is per pixel,
   // including crossed roofs, narrow frames and partial blocks.
   function face(x,y,z,A,B,w,h,id,shade,top){
     const x0=W*.5+(x-cx)*bx[0]+(z-cz)*bz[0],y0=H*.5+(x-cx)*bx[1]+(y-cy)*by[1]+(z-cz)*bz[1]
     const d0=x*bx[2]+y*by[2]+z*bz[2]
     const det=A[0]*B[1]-A[1]*B[0]
     if(Math.abs(det)<.0001)return
     const p=A[0]*w,q=B[0]*h,r=A[1]*w,t=B[1]*h
     const l=Math.max(0,Math.ceil(x0+Math.min(0,p)+Math.min(0,q)-.001))
     const right=Math.min(W-1,Math.floor(x0+Math.max(0,p)+Math.max(0,q)+.001))
     const lo=Math.max(0,Math.ceil(y0+Math.min(0,r)+Math.min(0,t)-.001))
     const hi=Math.min(H-1,Math.floor(y0+Math.max(0,r)+Math.max(0,t)+.001))
     const col=overrides[id]??colors[id]??0xff00ff
     const dark=night&&id!=='lantern'&&id!=='glass_pane'
     const red=(col>>16)*(dark?.38+warmth:1)
     const green=((col>>8)&255)*(dark?.46+warmth*.68:1)
     const blue=(col&255)*(dark?.72+warmth*.24:1)
     const tile=texture(id,top)
     for(let j=lo;j<=hi;j++)for(let i=l;i<=right;i++){
       const a=((i-x0)*B[1]-(j-y0)*B[0])/det
       if(a<-.0001||a>w+.0001)continue
       const b=((j-y0)*A[0]-(i-x0)*A[1])/det
       if(b<-.0001||b>h+.0001)continue
       const at=j*W+i,d=d0+a*A[2]+b*B[2]
       if(depth[at]>d)continue
       depth[at]=d
       const f=shade*tile[((Math.floor(b*16)&15)<<4)+(Math.floor(a*16)&15)]
       const off=at*4
       rgba[off]=red*f;rgba[off+1]=green*f;rgba[off+2]=blue*f+Math.max(0,1-f)*18;rgba[off+3]=255
     }
   }
   for(const [x,y,z,w,h,d,m,key] of boxes){
     const full=w===1&&h===1&&d===1
     const glow=m==='lantern'||m==='glass_pane'
     warmth=0
     if(night&&!glow)for(const light of lights){
       const dist=(x-light.x)**2+(y-light.y)**2+(z-light.z)**2
       if(dist<20)warmth+=((light.id==='lantern'?3.5:1.2)/(2+dist))*(1-dist/20)
     }
     warmth=Math.min(1.25,warmth)
     let shade=.94+hash(Math.floor(x),Math.floor(y),Math.floor(z))*.12
     if(!glow){
       let shadow=0
       for(let i=1;i<=11;i++){
         if(solid(key+Math.round(i*.58)*4096+64*i+Math.round(i*.36))){shadow=.23;break}
       }
       shade-=shadow
     }
     if(m==='grass_block'&&solid(key+64))shade*=.8
     const side=m==='grass_block'?'dirt':m
     if(!full||!cubes.has(key+64))face(x,y+h,z,bx,bz,w,d,m,glow?1.12:shade*1.15,true)
     if(!full||!cubes.has(key+(cs>0?1:-1)))face(x,y,z+(cs>0?d:0),bx,by,w,h,side,glow?1.04:shade*(cs>0?.98:.72),false)
     if(!full||!cubes.has(key+(sn>0?4096:-4096)))face(x+(sn>0?w:0),y,z,bz,by,d,h,side,glow?1.04:shade*(sn>0?.86:.68),false)
   }
   ctx.putImageData(image,0,0)
   if(night){
     for(const light of lights){
       const x=light.x+.5,y=light.y+.5,z=light.z+.5
       const i=Math.round(W*.5+(x-cx)*bx[0]+(z-cz)*bz[0]),j=Math.round(H*.5+(x-cx)*bx[1]+(y-cy)*by[1]+(z-cz)*bz[1])
       if(i<0||i>=W||j<0||j>=H||depth[j*W+i]>x*bx[2]+y*by[2]+z*bz[2]+.8)continue
       const radius=k*(light.id==='lantern'?2.2:1.75)
       const glow=ctx.createRadialGradient(i,j,0,i,j,radius)
       glow.addColorStop(0,'#fff3a67a');glow.addColorStop(.45,'#ffac442b');glow.addColorStop(1,'#ff8a1900')
       ctx.fillStyle=glow;ctx.fillRect(i-radius,j-radius,2*radius,2*radius)
     }
   }
 }
 return {load,draw,cutaway}
}
