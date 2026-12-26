// Orthographic software renderer. The same block list drives cutaways and quantities.
const colors={
 alder:0x3d799d,willow:0xe4954c,grass_block:0x90a958,dirt:0x876347,stone:0x817e74,water:0x58a7ac,dirt_path:0xc4a06d,gravel:0xb8a589,
 spruce:0x99502c,dark_oak:0x513330,oak:0xc28a4b,mangrove:0xad4137,oxidized_cut_copper:0x459b90,deepslate_tiles:0x41445b,
 oak_log:0x735037, dark_oak_log:0x573528,spruce_log:0x6b432f,stripped_birch_log:0xffe0ad,calcite:0xf4e9d7,white_terracotta:0xeabda6,
 cobblestone:0x988b7d,mossy_cobblestone:0x898963,stone_bricks:0xa39a8e,glass_pane:0xffbc67,
 spruce_leaves:0x35684a,oak_leaves:0x6c9144,short_grass:0x679440,poppy:0xef4e35,oxeye_daisy:0xfff7db,allium:0xc88cea,wheat:0xffc443,
 lantern:0xffad35,iron:0x39363c,lightning_rod:0xba653f,red_bed:0xb64532,pillow:0xffeacd,
 chest:0xc28133,barrel:0x936242,crafting_table:0xb57542,bookshelf:0x995936,furnace:0x65615c,farmland:0x63442d
}
function style(id){
  if(colors[id])return id
  if(id==='cobblestone_wall')return 'cobblestone'
  if(id==='ladder')return 'oak'
  return id.replace(/_(planks|stairs|slab|fence_gate|fence|door|trapdoor)$/,'').replace(/^deepslate_tile$/,'deepslate_tiles')
}
const dir={north:[0,-1],south:[0,1],east:[1,0],west:[-1,0]}
function geometry(blocks){
  const occupied=new Map(blocks.map(b=>[b.x*4096+b.y*64+b.z,b.id]))
  const boxes=[],cubes=new Set()
  for(const {x,y,z,id,state:s,crew} of blocks){
    const m=style(id), key=x*4096+y*64+z
    function box(a=0,b=0,c=0,w=1,h=1,d=1,color=m){boxes.push([x+a,y+b,z+c,w,h,d,crew||color,key])}
    const [u,v]=dir[s.facing]||[0,1]
    if(id==='potted_poppy'){
      box(.28,0,.28,.44,.38,.44,'mangrove');box(.43,.38,.43,.13,.36,.13,'short_grass');box(.32,.69,.32,.36,.25,.36,'poppy')
    }else if(id.endsWith('_carpet'))box(0,0,0,1,.065,1,'red_bed')
    else if(id.endsWith('_stairs')){
      const t=s.half==='top'?.5:0
      box(0,t,0,1,.5,1);box(u>0?.5:0,.5-t,v>0?.5:0,u?.5:1,.5,v?.5:1)
    }else if(id.endsWith('_slab'))box(0,s.type==='top'?.5:0,0,1,.5,1)
    else if(id==='glass_pane'){
      const side=occupied.has(key-1)&&occupied.has(key+1)&&!(occupied.has(key-4096)&&occupied.has(key+4096))
      box(side?.44:0,0,side?0:.44,side?.12:1,1,side?1:.12)
      for(const k of [0,.9]){
        box(side?.4:k,0,side?k:.4,side?.2:.1,1,side?.1:.2,'dark_oak')
        box(side?.4:0,k,side?0:.4,side?.2:1,.1,side?1:.2,'dark_oak')
      }
    }else if(id.includes('fence')){
      box(.35,0,.35,.3,1,.3)
      for(const e of [-1,1])for(const a of [0,1]){
        if(!occupied.get(key+e*(a?4096:1))?.includes('fence'))continue
        for(const h of [.33,.74])box(a?e<0?0:.5:.43,h,a?.43:e<0?0:.5,a?.5:.14,.14,a?.14:.5)
      }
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
    }else if(id==='bookshelf'){
      box()
      for(const j of [0,.5])for(let i=0;i<5;i++)box(.04+i*.185,.04+j,.99,.15,.37,.04,['mangrove','oak','spruce_leaves','red_bed','oxidized_cut_copper'][i])
    }else if(id==='red_bed')box(0,0,0,1,.56,1,s.part==='head'?'pillow':m)
    else if(id==='lightning_rod'||id==='cobblestone_wall'){
      const w=id==='lightning_rod'?.18:.55;box((1-w)/2,0,(1-w)/2,w,1,w)
    }else if(['poppy','oxeye_daisy','allium','short_grass','wheat'].includes(id)){
      if(id==='wheat'||id==='short_grass'){
        for(let i=0;i<4;i++)box(.1+(i%2)*.45,0,.13+Math.floor(i/2)*.45,.21,id==='wheat'?.8:.23+i*.08,.2)
      }else{box(.43,0,.43,.13,.5,.13,'short_grass');box(.29,.46,.29,.42,.35,.42)}
    }else if(id==='water'||id==='dirt_path'||id==='farmland')box(0,0,0,1,.93,1)
    else {box();cubes.add(key)}
  }
  const lights=blocks.filter(b=>(b.id==='lantern'||b.id==='glass_pane')&&!b.crew)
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
   if(['spruce','dark_oak','mangrove','oak'].includes(id)){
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
export function renderer(canvas){
 const ctx=canvas.getContext('2d')
 let scene
 function load(blocks){scene=geometry(blocks)}
 function draw(angle,pitch,zoom,fast=false,night=false){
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
     const x0=W*.5+(x-.5)*bx[0]+(z-1)*bz[0],y0=H*.5+(x-.5)*bx[1]+(y-3.5)*by[1]+(z-1)*bz[1]
     const d0=x*bx[2]+y*by[2]+z*bz[2]
     const det=A[0]*B[1]-A[1]*B[0]
     if(Math.abs(det)<.0001)return
     const p=A[0]*w,q=B[0]*h,r=A[1]*w,t=B[1]*h
     const l=Math.max(0,Math.ceil(x0+Math.min(0,p)+Math.min(0,q)-.001))
     const right=Math.min(W-1,Math.floor(x0+Math.max(0,p)+Math.max(0,q)+.001))
     const lo=Math.max(0,Math.ceil(y0+Math.min(0,r)+Math.min(0,t)-.001))
     const hi=Math.min(H-1,Math.floor(y0+Math.max(0,r)+Math.max(0,t)+.001))
     const col=colors[id]||0xff00ff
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
       const i=Math.round(W*.5+(x-.5)*bx[0]+(z-1)*bz[0]),j=Math.round(H*.5+(x-.5)*bx[1]+(y-3.5)*by[1]+(z-1)*bz[1])
       if(i<0||i>=W||j<0||j>=H||depth[j*W+i]>x*bx[2]+y*by[2]+z*bz[2]+.8)continue
       const radius=k*(light.id==='lantern'?2.2:1.75)
       const glow=ctx.createRadialGradient(i,j,0,i,j,radius)
       glow.addColorStop(0,'#fff3a67a');glow.addColorStop(.45,'#ffac442b');glow.addColorStop(1,'#ff8a1900')
       ctx.fillStyle=glow;ctx.fillRect(i-radius,j-radius,2*radius,2*radius)
     }
   }
 }
 return {load,draw}
}
