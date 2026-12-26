import { gzipSync } from 'node:zlib'
import http from 'node:http'
import { clientIcons } from './icons.js'
import fs from 'node:fs'
import { Worker } from 'node:worker_threads'
import { Journal } from './history.js'
import { fileURLToPath } from 'node:url'

process.chdir(fileURLToPath(new URL('../', import.meta.url)))
fs.mkdirSync('runtime', { recursive: true })
const icon = clientIcons()
const journal = new Journal('runtime/dashboard.sqlite')
journal.loadLogs()
const clients = new Set(),
  cache = new Map(),
  waiting = new Map()
const worker = new Worker(new URL('./terrain.js', import.meta.url))
const port = Number(process.env.MINEIONS_PORT || 4317)
let state = '',
  usage = [],
  updated = 0
function refresh() {
  try {
    journal.refresh()
    if (Date.now() - updated > 30000) {
      const file = 'runtime/usage.jsonl'
      if (fs.existsSync(file))
        usage = fs
          .readFileSync(file, 'utf8')
          .trim()
          .split('\n')
          .slice(-1500)
          .flatMap((line) => {
            try {
              return [JSON.parse(line)]
            } catch {
              return []
            }
          })
      updated = Date.now()
    }
    const s = journal.snapshot(
      JSON.parse(
        fs.readFileSync('data/plugins/Mineions/dashboard.json', 'utf8'),
      ),
    )
    const hour = usage.filter((e) => e.at > Date.now() / 1000 - 3600)
    s.usage = { calls: hour.length, errors: hour.filter((e) => e.error).length }
    if (!s.connected) s.actors = []
    state = JSON.stringify(s)
  } catch {
    if (!state) return
    const stale = JSON.parse(state)
    stale.connected = false
    stale.actors = []
    delete stale.player
    for (const bot of Object.values(stale.bots)) bot.online = false
    state = JSON.stringify(stale)
  }
  for (const c of clients)
    if (!c.writableNeedDrain) c.write('data: ' + state + '\n\n')
}
refresh()
setInterval(refresh, 1000)
setInterval(() => {
  journal.db.prepare('DELETE FROM trail WHERE at<?').run(Date.now() - 86400000)
  journal.db
    .prepare('DELETE FROM events WHERE at<?')
    .run(Date.now() - 30 * 86400000)
}, 3600000)
worker.on('message', (tile) => {
  const key = [tile.left, tile.top, tile.volume ? 'volume' : tile.y].join('/')
  const data = tile.volume
    ? gzipSync(tile.pixels, { level: 2 })
    : JSON.stringify(tile)
  cache.set(key, { at: Date.now(), data })
  if (cache.size > 12) cache.delete(cache.keys().next().value)
  for (const r of waiting.get(key) ?? []) r.end(data)
  waiting.delete(key)
})
const pages = new Map([
  ['/', 'index.html'],
  ...['blocks', 'viewer', 'models', 'mesh'].map((n) => [
    '/' + n + '.js',
    n + '.js',
  ]),
  ...['three.module.min.js', 'three.core.min.js'].map((n) => [
    '/' + n,
    '../node_modules/three/build/' + n,
  ]),
  ['/app.js', 'app.js'],
  ['/style.css', 'style.css'],
])
http
  .createServer((req, res) => {
    function reject(code) {
      res.writeHead(code)
      res.end()
    }
    if (
      !['127.0.0.1:' + port, 'localhost:' + port].includes(req.headers.host) ||
      req.method !== 'GET'
    )
      return reject(403)
    if (req.headers['sec-fetch-site'] === 'cross-site') return reject(403)
    const url = new URL(req.url, 'http://localhost')
    res.setHeader('Cache-Control', 'no-store')
    res.setHeader(
      'Content-Security-Policy',
      "default-src 'self'; style-src 'self' 'unsafe-inline'; frame-ancestors 'none'; base-uri 'none'",
    )
    const match = url.pathname.match(/^\/icons\/([a-z0-9_]{1,80})\.png$/)
    if (match) {
      const bytes = icon(match[1])
      if (!bytes) return reject(404)
      res.setHeader('Content-Type', 'image/png')
      res.setHeader('Cache-Control', 'private, max-age=3600')
      return res.end(bytes)
    }
    if (pages.has(url.pathname)) {
      const file = pages.get(url.pathname)
      res.setHeader(
        'Content-Type',
        { html: 'text/html', css: 'text/css', js: 'text/javascript' }[
          file.split('.').at(-1)
        ] + '; charset=utf-8',
      )
      return res.end(fs.readFileSync('dashboard/' + file))
    }
    if (url.pathname === '/events') {
      res.writeHead(200, {
        'Content-Type': 'text/event-stream',
        Connection: 'keep-alive',
      })
      res.write('retry: 2000\n\n')
      if (state) res.write('data: ' + state + '\n\n')
      clients.add(res)
      res.on('close', () => clients.delete(res))
      return
    }
    res.setHeader('Content-Type', 'application/json')
    if (url.pathname === '/state') return state ? res.end(state) : reject(503)
    const volume = url.pathname === '/volume'
    if (volume) {
      res.setHeader('Content-Type', 'application/octet-stream')
      res.setHeader('Content-Encoding', 'gzip')
    }
    if (!volume && url.pathname !== '/terrain') return reject(404)
    const q = url.searchParams,
      x = Number(q.get('x')),
      z = Number(q.get('z')),
      y = q.has('y') ? Number(q.get('y')) : null
    if (
      ![x, z, y ?? 0].every(Number.isSafeInteger) ||
      Math.max(Math.abs(x), Math.abs(z)) > 30000000 ||
      y > 319 ||
      y < -64
    )
      return reject(400)
    const half = volume ? 32 : 96
    const key = [
      (x >> 4) * 16 - half,
      (z >> 4) * 16 - half,
      volume ? 'volume' : y,
    ].join('/')
    const hit = cache.get(key)
    if (hit && Date.now() - hit.at < 30000) return res.end(hit.data)
    if (!waiting.has(key)) {
      if (waiting.size >= 8) return reject(429)
      waiting.set(key, [])
      worker.postMessage({ x, z, y, volume })
    }
    waiting.get(key).push(res)
  })
  .listen(port, '127.0.0.1', () =>
    console.log('Mineions at http://127.0.0.1:' + port),
  )
