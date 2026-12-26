import test from 'node:test'
import assert from 'node:assert/strict'
import { size, stride, index, material } from '../dashboard/blocks.js'
import { buildVolume } from '../dashboard/mesh.js'
import { parts } from '../dashboard/models.js'

function volume() {
  const v = { left: -32, top: -32, bytes: new Uint8Array(size * size * stride) }
  for (let y = -10; y < 23; y++) v.bytes[index(32, y, 32)] = 1
  v.bytes[index(32, 23, 32)] = 7
  return v
}

test('3D floor selection separates stacked passages and handles negative Y', () => {
  const v = volume()
  for (const y of [-4, -3, 10, 11]) v.bytes[index(32, y, 32)] = 0
  const i = 32 * size + 32
  assert.equal(buildVolume(v, null).floors[i], 23)
  assert.equal(buildVolume(v, 13).floors[i], 9)
  assert.equal(buildVolume(v, -1).floors[i], -5)
  assert.equal(buildVolume(v, 13).surfaces[i], 23)
})

test('live digging and torch edits update the right column without changing saved chunks', () => {
  const v = volume()
  const edits = [
    [0, 10, 0, 'TORCH'],
    [0, 11, 0, 'AIR'],
    [0, 12, 0, 'AIR'],
    [-33, 12, 0, 'TORCH'],
  ]
  const result = buildVolume(v, 15, edits)
  assert.equal(result.floors[32 * size + 32], 9)
  assert.deepEqual(result.torches, [[32, 10, 32]])
  assert.equal(v.bytes[index(32, 10, 32)], 1)
  assert.equal(material('DIAMOND_ORE'), material('STONE'))
  assert.ok(result.indices.every((i) => i < result.pos.length / 3))
  assert.ok(result.pos.every(Number.isFinite))
})

test('companions, villagers and mobs have distinct animated geometry', () => {
  const alder = parts({ type: 'PLAYER', label: 'Alder', held: 'STONE_PICKAXE' })
  const willow = parts({
    type: 'PLAYER',
    label: 'Willow',
    held: 'STONE_PICKAXE',
  })
  assert.notDeepEqual(alder, willow)
  assert.ok(alder.some((b) => b.hinge === 2))
  for (const type of [
    'VILLAGER',
    'ZOMBIE',
    'SKELETON',
    'COW',
    'WOLF',
    'BAT',
    'CREEPER',
    'CHICKEN',
    'PIG',
    'SPIDER',
    'SQUID',
    'SHEEP',
    'UNKNOWN',
  ]) {
    const model = parts({
      type,
      kind: type === 'VILLAGER' ? 'villager' : 'wildlife',
    })
    assert.ok(model.length >= 3)
    assert.ok(model.every((b) => Object.values(b).every(Number.isFinite)))
  }
})

test('vertical sections preserve stacked openings, narrow shafts, and live edits on either axis', () => {
  const v = volume()
  for (const y of [-4, -3, 10, 11]) v.bytes[index(32, y, 32)] = 0
  v.bytes[index(32, 3, 31)] = 1
  v.bytes[index(33, 7, 32)] = 1
  const edits = [
    [0, -4, 0, 'TORCH'],
    [0, 12, 0, 'AIR'],
    [0, 13, 0, 'AIR'],
  ]
  for (const axis of ['x', 'z']) {
    const cut = buildVolume(v, 5, edits, false, { axis, at: 0 })
    assert.deepEqual(cut.torches, [[32, -4, 32]])
    const faces = []
    for (let i = 0; i < cut.pos.length; i += 12) {
      const [x, y, z] = cut.pos.slice(i, i + 3)
      assert.equal(axis === 'x' ? x : z, 33)
      if ((axis === 'x' ? z - 1 : x) === 32) faces.push(y)
    }
    assert.deepEqual(
      faces,
      Array.from({ length: 34 }, (_, i) => i - 10).filter(
        (y) => ![-4, -3, 10, 11, 12, 13].includes(y),
      ),
    )
    assert.equal(cut.count, 2)
  }
  const adjacent = buildVolume(v, 5, edits, false, { axis: 'z', at: -1 })
  assert.equal(adjacent.count, 1)
  assert.deepEqual(adjacent.torches, [])
  assert.equal(adjacent.pos[1], 3)
})
