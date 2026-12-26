import { test } from 'node:test'
import assert from 'node:assert/strict'
import { Journal, parseEvent } from '../dashboard/history.js'
import { section } from '../dashboard/terrain.js'

test('terrain handles packed, padded block indices and uniform sections', () => {
  assert.equal(section({ palette: ['minecraft:air'] })(4000), 'air')
  const palette = Array.from({ length: 17 }, () => ({
    '': 'minecraft:grass_block',
  }))
  palette[16] = { id: 'minecraft:spruce_leaves' }
  const read = section({ palette, data: [16n << 55n, 16n] })
  assert.equal(read(10), 'grass_block')
  assert.equal(read(11), 'spruce_leaves')
  assert.equal(read(12), 'spruce_leaves')
})

test('only companion activity enters journal, including UTC midnight rollover', () => {
  const prefix = '[23:59:45] [Server thread/INFO]: [Mineions] '
  const at = Date.UTC(2026, 11, 25, 23, 59, 45)
  assert.deepEqual(parseEvent(prefix + '[Willow] Where are you?', at + 20000), {
    name: 'Willow',
    text: 'Where are you?',
    kind: 'Chat',
    at,
  })
  assert.equal(parseEvent(prefix + 'Loading config file', at), undefined)
  assert.equal(parseEvent(prefix + 'Opus Alder chose report', at), undefined)
  assert.equal(parseEvent(prefix + 'Alder harvested IRON_ORE', at).kind, 'Work')
  const j = new Journal(':memory:')
  j.ingest(prefix + '[Willow] Good morning', at)
  j.ingest(prefix + '[Willow] Good morning', at)
  assert.equal(j.db.prepare('SELECT COUNT(*) n FROM events').get().n, 1)
  j.db.close()
})

test('last known inventory and trail survive logout and stale snapshots go offline', () => {
  const j = new Journal(':memory:')
  const online = (at) => ({
    at,
    world: 'world',
    player: { x: 0 },
    bots: {
      Alder: {
        online: true,
        health: 13,
        food: 17,
        inventory: { COAL: 3 },
        equipment: {},
        pos: { world: 'world', x: 1, y: 76, z: -12 },
      },
      Willow: { online: false },
    },
  })
  assert.ok(j.snapshot(online(1000), 1000).connected)
  const second = j.snapshot(online(2000), 2000)
  assert.equal(second.trails.Alder.length, 1)
  const off = online(2500)
  off.bots.Alder = { online: false }
  assert.equal(j.snapshot(off, 2500).bots.Alder.inventory.COAL, 3)
  const stale = j.snapshot(online(1000), 8000)
  assert.equal(stale.connected, false)
  assert.equal(stale.player, undefined)
  assert.equal(stale.bots.Alder.online, false)
  j.db.close()
})
