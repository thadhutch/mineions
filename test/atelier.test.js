import {test} from 'node:test'
import assert from 'node:assert/strict'
import {readFileSync} from 'node:fs'

const read=file=>readFileSync(new URL('../examples/'+file,import.meta.url),'utf8')
const log=JSON.parse(read('companion-designs/session.json'))
const html=read('companion-homes.html')
const data=JSON.parse(html.match(/const artists=(.*)\n/)[1])

for(const artist of data)test(artist.name+' has independent archived drafts, corrections and a bounded plot',()=>{
  const profile=artist.name.toLowerCase()
  const load=name=>read('companion-designs/'+profile+'/'+name+'.txt')
  const receipt=log[profile]
  assert.ok(receipt.calls.every(c=>c.agent===profile&&c.models.some(m=>m.includes('opus'))))
  const repairs=receipt.calls.filter(c=>c.turn.startsWith('repair'))
  let source=load('before-repair')
  for(const {turn} of repairs){
    assert.equal(source,load('before-'+turn))
    for(const edit of [JSON.parse(load(turn))].flat()){
      assert.equal(source.split(edit.find).length,2)
      source=source.replace(edit.find,()=>edit.replace)
    }
  }
  assert.equal(source,load('review'))
  assert.notDeepEqual(artist.draft.rows,artist.review.rows)
  for(const stage of ['draft','review']){
    assert.deepEqual(artist[stage].meta,JSON.parse(load(stage).split('\n')[0]))
    const seen=new Set()
    let count=0
    for(const [id,state,natural,list] of artist[stage].rows){
      assert.equal(list.length%3,0)
      for(let j=0;j<list.length;j+=3){
        const [x,y,z]=list.slice(j,j+3)
        assert.ok(Math.abs(x)<=14&&Math.abs(z)<=14&&y>=-3&&y<=19)
        const k=[x,y,z].join()
        assert.ok(!seen.has(k))
        seen.add(k)
        if(!natural)count++
      }
    }
    if(stage==='review')assert.equal(count,receipt.finalCells)
  }
})
test('gallery contains only data and viewer code',()=>{
  assert.equal(data.length,2)
  assert.doesNotMatch(html,/new Function\(|eval\(|https?:\/\//)
})
