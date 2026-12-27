// Freeze a repaired Studio plot in the existing joint workshop import format.
import {readFileSync} from 'node:fs'
import assert from 'node:assert/strict'
import {walkMap} from '../../studio/atelier/walk.js'
import {windowReview} from '../../studio/atelier/windows.js'
const {cells,meta,summary}=JSON.parse(readFileSync(process.argv[2],'utf8'))
const {issues,views}=windowReview(cells)
const {access}=walkMap(cells)
assert(!issues.length&&!views.length&&access.length===summary.fixtures&&access.every(b=>b.reachable))
const rows=cells.map(({x,y,z,id,state,natural})=>[id,state,!!natural,[x,y,z]])
const review={meta,rows,count:cells.filter(c=>!c.natural).length}
console.log('const artists='+JSON.stringify([{name:summary.agent,review,team:{room:null,decision:{approve:true,reason:'Passed window trial and fixture access review'}}}]))
