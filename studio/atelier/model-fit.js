// Match the renderer's orthographic projection and keep a margin around
// tall towers and roofs near the far edge of a plot.
export function fitModel(cells,angle,pitch,canvas){
 const sn=Math.sin(angle),cs=Math.cos(angle),u=Math.cos(pitch),v=Math.sin(pitch)
 const halfW=(Math.abs(cs)+Math.abs(sn))/2,halfH=halfW*v+u/2
 let w=0,lo=Infinity,hi=-Infinity
 for(const {x,y,z} of cells){
   w=Math.max(w,Math.abs(x*cs-z*sn)+halfW)
   const offset=(x*sn+z*cs)*v-(y+.5)*u
   lo=Math.min(lo,offset-halfH)
   hi=Math.max(hi,offset+halfH)
 }
 const unit=Math.min(canvas.clientWidth/37,canvas.clientHeight/27)
 return {zoom:.94*Math.min(canvas.clientWidth/(2*w),canvas.clientHeight/(hi-lo))/unit,
   focus:[.5,-(hi+lo)/(2*u),.5]}
}
