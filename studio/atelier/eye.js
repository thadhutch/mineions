// Software perspective view of the same textured boxes used in the cutaways.
// Each screen ray intersects a visible plane at its true depth.
function eyeScene(cells){
  const {boxes,lights}=geometry(cells.filter(b=>!b.id.endsWith('_door')))
  return boxes.map(([x,y,z,w,h,d,m])=>{
    let light=0
    for(const b of lights){
      const dist=(b.x-x)**2+(b.y-y)**2+(b.z-z)**2
      if(dist<30)light+=(b.id==='lantern'?3.7:1)/(2+dist)
    }
    return {min:[x,y,z],max:[x+w,y+h,z+d],m,light:Math.min(1,light)}
  })
}

function eyeView(canvas,scene,feet,yaw,pitch,night,fast){
  const W=canvas.width=Math.min(fast?340:940,canvas.clientWidth*1.5)|0
  const H=canvas.height=Math.round(W*canvas.clientHeight/canvas.clientWidth)
  const ctx=canvas.getContext('2d'),image=ctx.createImageData(W,H),pixels=image.data
  const depths=new Float32Array(W*H).fill(48)
  const eye=[feet[0]+.5,feet[1]+1.62,feet[2]+.5]
  const s=Math.sin(yaw),c=Math.cos(yaw),p=Math.sin(pitch),q=Math.cos(pitch)
  const right=[c,0,s],up=[-p*s,q,p*c],fwd=[s*q,p,-c*q]
  const lens=W*.47,near=.035
  const dot=(a,b)=>a[0]*b[0]+a[1]*b[1]+a[2]*b[2]
  const rays=[0,1,2].map(()=>new Float32Array(W*H))
  for(let j=0;j<H;j++)for(let i=0;i<W;i++){
    const k=j*W+i
    for(let a=0;a<3;a++)rays[a][k]=fwd[a]+(right[a]*(i+.5-W/2)+up[a]*(H/2-j-.5))/lens
  }
  for(const {min,max,m,light} of scene){
    const lo=min.map((v,i)=>v-eye[i]),hi=max.map((v,i)=>v-eye[i])
    if(dot(fwd,lo)<-3)continue
    const color=colors[m]||0x897760,glow=m==='glass_pane'||m==='lantern'
    for(let a=0;a<3;a++){
      const face=lo[a]>0?lo[a]:hi[a]<0?hi[a]:0
      if(!face)continue
      const b=a===0?2:0,d=a===1?2:1
      const corners=[]
      for(const [u,v] of [[0,0],[1,0],[1,1],[0,1]]){
        const t=[0,0,0];t[a]=face;t[b]=u?hi[b]:lo[b];t[d]=v?hi[d]:lo[d]
        corners.push([dot(t,right),dot(t,up),dot(t,fwd)])
      }
      let l=W,r=0,t=H,h=0
      for(let n=0;n<4;n++){
        let [x,y,z]=corners[n]
        const [X,Y,Z]=corners[(n+1)%4]
        function project(x,y,z){
          const i=W/2+lens*x/z,j=H/2-lens*y/z
          l=Math.min(i,l);r=Math.max(i,r);t=Math.min(t,j);h=Math.max(h,j)
        }
        if(z>=near)project(x,y,z)
        if((z>=near)!==(Z>=near)){
          const f=(near-z)/(Z-z)
          project(x+(X-x)*f,y+(Y-y)*f,near)
        }
      }
      if(l>=r||t>=h)continue
      const tile=texture(m,a===1)
      const bright=glow?1.14:(a===1?(face<0?1.12:.65):a===2?.96:.81)*((night?.36:.78)+light*.42)
      const R=(color>>16)*bright,G=((color>>8)&255)*bright,B=(color&255)*bright
      for(let j=Math.max(0,Math.floor(t));j<Math.min(H,h);j++)for(let i=Math.max(0,Math.floor(l));i<Math.min(W,r);i++){
        const k=j*W+i,D=face/rays[a][k]
        if(D<near||D>=depths[k])continue
        const U=D*rays[b][k],V=D*rays[d][k]
        if(U<lo[b]||U>hi[b]||V<lo[d]||V>hi[d])continue
        depths[k]=D
        const f=tile[(Math.floor((U+eye[b])*16)&15)+16*(Math.floor((V+eye[d])*16)&15)]
        pixels[4*k]=R*f;pixels[4*k+1]=G*f;pixels[4*k+2]=B*f;pixels[4*k+3]=255
      }
    }
  }
  ctx.putImageData(image,0,0)
}
