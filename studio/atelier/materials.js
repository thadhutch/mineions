// Offline adapter for team.py commissions and evaluate.js reports.
import {readFileSync} from 'node:fs'
import {palette,commission,checkItems} from './palette.js'

const [file,mode,report,...extra]=process.argv.slice(2)
if(!file||extra.length||!(mode===undefined&&!report||mode==='--brief'&&!report||mode==='--check'&&report))
  throw Error('Usage: node studio/atelier/materials.js survey.json [--brief | --check report.json]')
const read=path=>JSON.parse(readFileSync(path,'utf8'))
const p=palette(read(file))
console.log(mode==='--brief'?commission(p):JSON.stringify(mode==='--check'?checkItems(p,read(report).items):p,null,2))
