import test from 'node:test'
import assert from 'node:assert/strict'
import {
  size,
  stride,
  index,
  material,
  voxel,
  blockFaces,
  faceIndex,
} from '../dashboard/blocks.js'
import {
  buildVolume,
  caveRadius,
  blockAtlas,
  targetBlock,
} from '../dashboard/mesh.js'
import { parts } from '../dashboard/models.js'

function volume() {
  const v = { left: -32, top: -32, bytes: new Uint8Array(size * size * stride) }
  for (let y = -10; y < 23; y++) v.bytes[index(32, y, 32)] = 1
  v.bytes[index(32, 23, 32)] = 7
  return v
}

test('3D caves show stacked passages above and below the center Y', () => {
  const v = volume()
  for (const y of [-4, -3, 10, 11]) v.bytes[index(32, y, 32)] = 0
  const i = 32 * size + 32
  assert.equal(buildVolume(v, null).floors[i], 23)
  assert.equal(buildVolume(v, 13).floors[i], 9)
  const stacked = buildVolume(v, -1)
  assert.deepEqual(stacked.levels[i], [9, -5])
  assert.equal(stacked.count, 2)
  assert.ok(stacked.pos.some((y, k) => k % 3 === 1 && y === -4))
  assert.ok(stacked.pos.some((y, k) => k % 3 === 1 && y === 10))
  assert.equal(buildVolume(v, -10).floors[i], -5)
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

test('zoom expands the cave band without rendering an outdoor roof or losing lower torches', () => {
  const v = volume()
  const i = 32 * size + 32
  for (let y = -64; y < -10; y++) v.bytes[index(32, y, 32)] = 1
  const edits = [-60, -24, 10].flatMap((y) => [
    [0, y, 0, 'TORCH'],
    [0, y + 1, 0, 'AIR'],
  ])
  const zoom = (d) => buildVolume(v, 0, edits, false, caveRadius(d))
  assert.deepEqual(zoom(23).levels[i], [9])
  assert.deepEqual(zoom(42).levels[i], [9, -25])
  assert.equal(zoom(96).minY, -48)
  const wide = zoom(121)
  assert.equal(wide.minY, -64)
  assert.equal(wide.maxY, 71)
  assert.deepEqual(wide.levels[i], [9, -25, -61])
  assert.deepEqual(
    wide.torches.map((t) => t[1]),
    [10, -24, -60],
  )
  assert.equal(wide.surfaces[i], 23)
  assert.equal(buildVolume(v, 319, [], false, 72).maxY, 319)
})

test('cave glass follows solid boundaries, torch openings and live excavation', () => {
  const v = volume()
  for (const [x, z] of [
    [31, 32],
    [33, 32],
    [32, 31],
    [32, 33],
  ])
    for (let y = 10; y <= 12; y++) v.bytes[index(x, y, z)] = 1
  const edits = [
    [0, 10, 0, 'TORCH'],
    [0, 11, 0, 'AIR'],
    [0, 12, 0, 'AIR'],
  ]
  const cave = buildVolume(v, 10, edits)
  assert.equal(cave.walls.length, 4 * 18)
  assert.equal(cave.ceilings.length, 18)
  assert.ok(cave.ceilings.every((n, i) => i % 3 !== 1 || n === 13))
  const open = buildVolume(v, 10, [...edits, [1, 11, 0, 'AIR']])
  assert.equal(open.walls.length, 5 * 18)
  assert.equal(buildVolume(v, 10, edits, false, 2).ceilings.length, 0)
  const surface = buildVolume(v, null, edits)
  assert.equal(surface.walls.length + surface.ceilings.length, 0)
  assert.equal(v.bytes[index(32, 10, 32)], 1)
})

test('open tile edges stay clear and stacked tunnels have separate roofs', () => {
  const v = volume()
  for (const y of [-5, -2, 9, 12]) v.bytes[index(0, y, 0)] = 1
  const cave = buildVolume(v, 0)
  assert.equal(cave.walls.length, 0)
  assert.deepEqual(
    cave.ceilings.filter((_, i) => i % 18 === 1),
    [12, 9, -2],
  )
})

test('first person keeps the inside surfaces and respects torch and digging edits', () => {
  const v = volume()
  const view = buildVolume(
    v,
    10,
    [
      [0, 10, 0, 'TORCH'],
      [0, 11, 0, 'AIR'],
    ],
    false,
    8,
    true,
  )
  assert.deepEqual(view.torches, [[32, 10, 32]])
  assert.equal(view.walls.length + view.ceilings.length, 0)
  // Horizontal quads at the bottom and top of this opening face inward.
  const normals = []
  for (let i = 0; i < view.pos.length; i += 12) {
    const [x, y, z, a, b, c, d, e, f] = view.pos.slice(i, i + 9)
    if (y === b && y === e)
      normals.push([y, (c - z) * (d - x) - (a - x) * (f - z)])
  }
  assert.deepEqual(normals, [
    [10, 1],
    [12, -1],
  ])
  assert.equal(view.rgb.length, view.pos.length)
  assert.ok(view.rgb.every(Number.isFinite))
  assert.equal(view.uv.length * 3, view.pos.length * 2)
  assert.ok(view.uv.every((n) => n >= 0 && n <= 1))
})
test('block textures are deterministic and toggle without changing terrain', () => {
  const atlas = blockAtlas()
  assert.deepEqual(atlas, blockAtlas())
  assert.equal(atlas.length, 64 * 64 * 4)
  assert.ok(new Set(atlas).size > 32)
  assert.ok(atlas.every((n, i) => i % 4 !== 3 || n === 255))
  for (const y of [null, 10]) {
    const mesh = buildVolume(volume(), y, [
      [0, 10, 0, 'AIR'],
      [0, 11, 0, 'AIR'],
    ])
    assert.ok(mesh.uv.length > 0)
    assert.equal(mesh.uv.length * 3, mesh.pos.length * 2)
  }
})

test('first person uses distinct local faces for common blocks and preserves ore masking', () => {
  assert.ok(blockFaces.length <= 64)
  for (const name of [
    'granite',
    'diorite',
    'andesite',
    'deepslate',
    'spruce_log',
    'birch_leaves',
  ]) {
    assert.equal(blockFaces[voxel(name)], name)
  }
  assert.equal(voxel('DIAMOND_ORE'), voxel('STONE'))
  assert.equal(
    blockFaces[faceIndex(voxel('GRASS_BLOCK'), true, false)],
    'grass_block_side',
  )
  assert.equal(blockFaces[faceIndex(voxel('GRASS_BLOCK'), false, true)], 'dirt')
  assert.equal(
    blockFaces[faceIndex(voxel('SPRUCE_LOG'), false, false)],
    'spruce_log_top',
  )
  const v = volume()
  const view = buildVolume(v, 10, [[0, 10, 0, 'GRANITE']], false, 8, true)
  assert.equal(view.clientUV.length, view.uv.length)
  assert.equal(view.illumination.length, view.rgb.length)
  assert.ok(view.illumination.every(Number.isFinite))
  assert.ok(view.clientUV.every((n) => n >= 0 && n <= 1))
  assert.ok(
    view.clientUV.some(
      (u, i) =>
        i % 8 === 0 &&
        Math.floor(u * 8) + Math.floor(view.clientUV[i + 1] * 8) * 8 ===
          voxel('GRANITE'),
    ),
  )
})

test('crosshair finds the nearest reachable solid face in negative and positive coordinates', () => {
  const read = (x, y, z) =>
    y === 10 && z === 0 ? { 1: 2, 2: 3, 3: 1, 4: 1, '-2': 1 }[x] : 0
  assert.deepEqual(targetBlock([0.5, 10.5, 0.5], [1, 0, 0], read), [3, 10, 0])
  assert.deepEqual(targetBlock([0, 10.5, 0.5], [-1, 0, 0], read), [-2, 10, 0])
  assert.equal(targetBlock([0.5, 10.5, 0.5], [1, 0, 0], read, 2), null)
  assert.equal(targetBlock([0.5, 10.5, 0.5], [0, 1, 0], read), null)
})
