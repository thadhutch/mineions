import {readFileSync} from 'node:fs'
import {headroom} from './headroom.js'
console.log(JSON.stringify(headroom(JSON.parse(readFileSync(process.argv[2],'utf8')).cells)))
