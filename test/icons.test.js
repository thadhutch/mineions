import { test } from 'node:test'
import assert from 'node:assert/strict'
import fs from 'node:fs'
import os from 'node:os'
import path from 'node:path'
import { zipSync } from 'fflate'
import { PNG } from 'pngjs'
import { clientIcons } from '../dashboard/icons.js'

test('inventory icons use only local client textures and resolve inherited block faces', (t) => {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'mineions-icons-'))
  t.after(() => fs.rmSync(dir, { recursive: true, force: true }))
  const file = path.join(dir, 'client.jar')
  const image = new PNG({ width: 16, height: 16 })
  image.data.fill(255)
  const white = PNG.sync.write(image)
  const font = new PNG({ width: 128, height: 128 })
  font.data[4 * (24 * 128 + 6 * 8) + 3] = 255
  font.data[4 * (30 * 128 + 4 * 8 + 4) + 3] = 255
  const json = (o) => Buffer.from(JSON.stringify(o))
  fs.writeFileSync(
    file,
    zipSync({
      'assets/minecraft/items/tool.json': json({
        model: { model: 'minecraft:item/tool' },
      }),
      'assets/minecraft/models/item/tool.json': json({
        textures: { layer0: 'minecraft:item/sprite' },
      }),
      'assets/minecraft/textures/item/sprite.png': white,
      'assets/minecraft/items/rock.json': json({
        model: { model: 'minecraft:block/rock' },
      }),
      'assets/minecraft/models/block/rock.json': json({
        parent: 'block/cube',
        textures: { all: 'block/fill' },
      }),
      'assets/minecraft/models/block/cube.json': json({
        textures: { up: '#all', east: '#all', north: '#all' },
      }),
      'assets/minecraft/textures/block/fill.png': white,
      'assets/minecraft/textures/block/stone.png': white,
      'assets/minecraft/textures/gui/sprites/hud/heart/half.png': white,
      'assets/minecraft/textures/font/ascii.png': PNG.sync.write(font),
      'private.png': white,
    }),
  )
  const get = clientIcons(file)
  assert.deepEqual(Buffer.from(get('tool')), white)
  assert.deepEqual(Buffer.from(get('terrain_stone')), white)
  assert.deepEqual(Buffer.from(get('hud_heart_half')), white)
  assert.equal(get('terrain_fill'), null)
  const label = PNG.sync.read(get('hud_count_64'))
  assert.deepEqual([label.width, label.height], [12, 8])
  assert.deepEqual([...label.data.subarray(0, 4)], [255, 255, 255, 255])
  assert.deepEqual([...label.data.subarray(-4)], [63, 63, 63, 255])
  assert.equal(label.data[7], 0)
  assert.equal(get('hud_count_123456'), null)
  const cube = PNG.sync.read(get('rock'))
  assert.equal(cube.width, 64)
  assert.equal(cube.data[3], 0)
  assert.equal(cube.data[4 * (32 * 64 + 32) + 3], 255)
  assert.equal(get('rock'), get('rock'))
  for (const name of [
    'private',
    '../private',
    'no_such_item',
    'constructor',
    '../server.properties',
  ])
    assert.equal(get(name), null)
})
