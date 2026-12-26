import fs from 'node:fs'
import zlib from 'node:zlib'
import nbt from 'prismarine-nbt'
import { DatabaseSync } from 'node:sqlite'

export const names = ['Alder', 'Willow']
export function parseEvent(line, mtime) {
  const hit = line.match(
    /^\[(\d\d):(\d\d):(\d\d)\] \[Server thread\/INFO\]: \[Mineions\] (.+)$/,
  )
  if (!hit) return
  let at =
    Math.floor(mtime / 86400000) * 86400000 +
    (+hit[1] * 3600 + hit[2] * 60 + Number(hit[3])) * 1000
  if (at > mtime + 60000) at -= 86400000
  const chat = hit[4].match(/^\[(Alder|Willow)\] (.+)/)
  const work = hit[4].match(
    /^(Alder|Willow) (harvested |crafted |crafting: |blocked |planned |found |repaired |equipped )(.+)/,
  )
  const choice = hit[4].match(/^Opus (Alder|Willow) (chose |combat )(.+)/)
  if (chat) return { at, name: chat[1], kind: 'Chat', text: chat[2] }
  if (work)
    return {
      at,
      name: work[1],
      kind: 'Work',
      text: work[2] + work[3].split(' | [')[0].replaceAll('_', ' '),
    }
  if (choice && choice[3] !== 'report')
    return { at, name: choice[1], kind: 'Opus', text: choice[2] + choice[3] }
}
function savedPlayer(uuid) {
  if (!uuid) return {}
  try {
    const file = 'data/world/players/data/' + uuid + '.dat'
    const p = nbt.simplify(
      nbt.parseUncompressed(zlib.gunzipSync(fs.readFileSync(file))),
    )
    const inventory = {},
      equipment = {}
    for (const item of p.Inventory ?? []) {
      const key = item.id.replace('minecraft:', '').toUpperCase()
      inventory[key] = (inventory[key] || 0) + item.count
      if (item.Slot === p.SelectedItemSlot) equipment.HAND = key
    }
    for (const [key, item] of Object.entries(p.equipment ?? {}))
      if (item.id)
        equipment[key.toUpperCase()] = item.id
          .replace('minecraft:', '')
          .toUpperCase()
    return {
      health: p.Health,
      food: p.foodLevel,
      inventory,
      equipment,
      last: fs.statSync(file).mtimeMs,
    }
  } catch {
    return {}
  }
}
export class Journal {
  constructor(path) {
    this.db = new DatabaseSync(path)
    this.db
      .exec(`CREATE TABLE IF NOT EXISTS events(at INTEGER,name TEXT,kind TEXT,text TEXT,UNIQUE(at,name,kind,text));
      CREATE TABLE IF NOT EXISTS trail(at INTEGER,name TEXT,x INTEGER,y INTEGER,z INTEGER);
      CREATE INDEX IF NOT EXISTS trailTime ON trail(at);
      CREATE TABLE IF NOT EXISTS states(name TEXT PRIMARY KEY,body TEXT);`)
    this.cache = {}
    this.ids = {}
    this.trails = {}
    for (const name of names) {
      const s = this.db
        .prepare('SELECT body FROM states WHERE name=?')
        .get(name)
      if (s) this.cache[name] = JSON.parse(s.body)
      this.trails[name] = this.db
        .prepare('SELECT * FROM trail WHERE name=? ORDER BY at DESC LIMIT 120')
        .all(name)
        .reverse()
    }
  }
  ingest(text, mtime) {
    const add = this.db.prepare('INSERT OR IGNORE INTO events VALUES (?,?,?,?)')
    this.db.exec('BEGIN')
    try {
      for (const line of text.split('\n')) {
        const uid = line.match(
          /\[fakeplayer\] UUID of fake player NPC_(Alder|Willow) is ([\da-f-]{36})$/,
        )
        if (uid) this.ids[uid[1]] = uid[2]
        const e = parseEvent(line, mtime)
        if (e) add.run(e.at, e.name, e.kind, e.text)
      }
      this.db.exec('COMMIT')
    } catch (e) {
      this.db.exec('ROLLBACK')
      throw e
    }
  }
  loadLogs() {
    const files = fs
      .readdirSync('data/logs')
      .filter((n) => n.endsWith('.log.gz'))
      .map((n) => 'data/logs/' + n)
      .sort((a, b) => fs.statSync(a).mtimeMs - fs.statSync(b).mtimeMs)
    for (const file of files.slice(-8)) {
      try {
        this.ingest(
          zlib.gunzipSync(fs.readFileSync(file)).toString(),
          fs.statSync(file).mtimeMs,
        )
      } catch {}
    }
    this.refresh()
    for (const n of names) {
      const saved = savedPlayer(this.ids[n])
      if (saved.last > (this.cache[n]?.last ?? 0)) {
        this.cache[n] = saved
        this.db
          .prepare('INSERT OR REPLACE INTO states VALUES (?,?)')
          .run(n, JSON.stringify(saved))
      }
    }
  }
  refresh() {
    const file = 'data/logs/latest.log'
    if (!fs.existsSync(file)) return
    const { size, ino, mtimeMs } = fs.statSync(file)
    let start = this.ino === ino && this.offset <= size ? this.offset : 0
    if (size === start) return
    const fd = fs.openSync(file, 'r'),
      buf = Buffer.alloc(size - start)
    try {
      fs.readSync(fd, buf, 0, buf.length, start)
    } finally {
      fs.closeSync(fd)
    }
    const end = buf.lastIndexOf(10) + 1
    this.ingest(buf.subarray(0, end).toString(), mtimeMs)
    this.offset = start + end
    this.ino = ino
    this.events = this.db
      .prepare('SELECT * FROM events ORDER BY at DESC,rowid DESC LIMIT 180')
      .all()
  }
  snapshot(s, now = Date.now()) {
    s.connected = Math.abs(now - s.at) < 6000
    for (const n of names) {
      const b = s.bots[n],
        t = this.trails[n]
      if (!s.connected) b.online = false
      if (b.online) {
        const body = {
          health: b.health,
          food: b.food,
          inventory: b.inventory,
          equipment: b.equipment,
          pos: b.pos,
        }
        const old = this.cache[n]
        if (!old || JSON.stringify(body) !== old.fingerprint) {
          this.cache[n] = {
            ...body,
            last: s.at,
            fingerprint: JSON.stringify(body),
          }
          this.db
            .prepare('INSERT OR REPLACE INTO states VALUES (?,?)')
            .run(n, JSON.stringify(this.cache[n]))
        }
        const last = t.at(-1),
          p = b.pos
        if (
          p.world === s.world &&
          (!last ||
            last.x !== p.x ||
            last.y !== p.y ||
            last.z !== p.z ||
            s.at - last.at > 30000)
        ) {
          t.push({ ...p, at: s.at })
          if (t.length > 120) t.shift()
          this.db
            .prepare('INSERT INTO trail VALUES (?,?,?,?,?)')
            .run(s.at, n, p.x, p.y, p.z)
        }
      } else {
        const { fingerprint, ...saved } = this.cache[n] ?? {}
        s.bots[n] = { ...saved, ...b, thinking: false }
      }
    }
    if (!s.connected) delete s.player
    return { ...s, trails: this.trails, events: this.events ?? [] }
  }
}
