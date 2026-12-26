// Usage: node studio/propose.js survey.json > proposals.json
import {readFileSync} from 'node:fs'
import {propose} from './survey.js'
if(!process.argv[2])throw Error('Supply a local survey JSON file')
const input=JSON.parse(readFileSync(process.argv[2],'utf8'))
process.stdout.write(JSON.stringify(propose(input),null,2)+'\n')
