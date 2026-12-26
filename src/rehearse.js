import { readFileSync } from 'node:fs'
import { approve, decide, emergency } from './survival.js'
const read = path => JSON.parse(readFileSync(path, 'utf8'))
const morning = read('examples/morning.json')
const plan = approve(morning, read(process.argv[2] ?? 'examples/plan.json'))
for (const [scene, changes] of Object.entries({
  morning: {}, hungry: {food: 15}, creeper: {threat: true},
  injured: {health: 8}, dusk: {tick: 11000}, night: {tick: 16000, position: plan.home}
})) console.log(scene, decide({...morning, ...changes}, plan))
const safe = {dry:true,stable:true,unclaimed:true,solidFloor:true,clearExit:true}
for (const site of [{hillside:true}, {scannedSteps:true}, {dry:false}]) {
  console.log('emergency', emergency({...morning, health:6, inventory:{dirt:2},
    refuge:{...safe,...site}}))
}
