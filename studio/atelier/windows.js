import {paneConnects} from '../render.js'

// Inspect local wall geometry. Keep uncertain sight lines separate from physical gaps.
export function windowReview(cells){
  const map=new Map(cells.map(b=>[[b.x,b.y,b.z].join(),b]))
  const issues=[],views=[]
  const pane=b=>!!b?.id.endsWith('_pane')
  const opaque=b=>b&&!pane(b)&&!/(glass|iron_bars|leaves|ice)$/.test(b.id)&&
    (paneConnects(b,0,0)||/(chest|bed|lectern|anvil|stonecutter)$/.test(b.id))
  for(const b of cells.filter(pane)){
    const {x,y,z,id}=b
    const at=(i,j)=>map.get([x+i,y,z+j].join())
    const sides=[[-1,0],[1,0],[0,-1],[0,1]].map(([i,j])=>{
      const n=at(i,j)
      return {i,j,n,link:paneConnects(n,i,j)}
    })
    const axes=[sides.slice(0,2),sides.slice(2)]
    const score=pair=>pair.reduce((sum,s)=>sum+Number(s.link)+Number(pane(s.n)),0)
    if(score(axes[0])<score(axes[1]))axes.reverse()
    const [along,across]=axes
    const warn=msg=>issues.push([x,y,z,id,msg])
    if(!sides.some(s=>s.link))warn('isolated pane without a horizontal connection')
    for(const dy of [-1,1]){
      const pos=[x,y+dy,z]
      if(!map.has(pos.join())&&pane(map.get([x,y+2*dy,z].join())))
        warn('vertical gap between panes at '+pos)
    }
    for(const {i,j,n,link} of along){
      if(link)continue
      if(!n&&pane(at(2*i,2*j)))warn('open gap between panes at '+[x+i,y,z+j])
      else if(!across.some(s=>s.link)&&sides.some(s=>s.link))
        warn('unframed pane edge toward '+[x+i,y,z+j]+(n?' beside '+n.id:''))
    }
    for(const {i,j,n} of across){
      if(!n){
        // An empty parallel opening with a jamb or matching glass offset on both sides.
        const framed=along.every(({i:u,j:v,n:peer})=>{
          const jamb=at(i+u,j+v)
          return opaque(jamb)||(!jamb&&pane(peer))
        })
        const openVertically=[-1,1].some(dy=>!map.has([x,y+dy,z].join()))
        if(framed&&(!along.every(s=>s.link)||openVertically))
          warn('possible offset from wall opening at '+[x+i,y,z+j])
      }else if(opaque(n)&&!across.some(s=>pane(s.n))){
        views.push([x,y,z,id,'check sightline toward '+[x+i,y,z+j]+' blocked by '+n.id])
      }
    }
  }
  return {issues,views}
}
