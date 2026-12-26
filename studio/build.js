import {readFileSync,writeFileSync} from 'node:fs'
const read=name=>readFileSync(new URL(name,import.meta.url),'utf8')
const engine=['architect.js','review.js','render.js'].map(name=>read(name).replace(/^export /gm,'')).join('\n')
writeFileSync(new URL('../examples/cottages.html',import.meta.url),read('studio.html').replace('/* ENGINE */',()=>engine))
