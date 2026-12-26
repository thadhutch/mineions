import { blockFaces } from './blocks.js'
import fs from 'node:fs'
import os from 'node:os'
import path from 'node:path'
import { unzipSync } from 'fflate'
import { PNG } from 'pngjs'

const version = '26.4.1'
const gameDir =
  process.platform === 'darwin'
    ? 'Library/Application Support/minecraft'
    : '.minecraft'
const jar =
  process.env.MINEIONS_CLIENT_JAR ||
  path.join(os.homedir(), gameDir, 'versions', version, version + '.jar')
const prefix = 'assets/minecraft/'
const local = (id) => id?.replace(/^minecraft:/, '')
const slots = ['helmet', 'chestplate', 'leggings', 'boots', 'shield', 'sword']
const hud = {
  hud_hotbar: 'hotbar',
  hud_selected: 'hotbar_selection',
  hud_crosshair: 'crosshair',
  hud_xp: 'experience_bar_background',
  hud_xp_fill: 'experience_bar_progress',
  hud_armor: 'armor_full',
  hud_armor_half: 'armor_half',
  hud_armor_empty: 'armor_empty',
  hud_air: 'air',
  hud_air_half: 'air_bursting',
  hud_air_empty: 'air_empty',
  hud_heart: 'heart/full',
  hud_heart_half: 'heart/half',
  hud_heart_empty: 'heart/container',
  hud_food: 'food_full',
  hud_food_half: 'food_half',
  hud_food_empty: 'food_empty',
}

// Project the top, front and side using the vanilla cube GUI angles.
// Pixel sampling preserves sharp edges even on a high-DPI display.
export function cube(top, front, side) {
  const faces = [top, front, side].map((bytes) =>
    PNG.sync.read(Buffer.from(bytes)),
  )
  const out = new PNG({ width: 64, height: 64 })
  const half = 16 * Math.SQRT2 * 0.625 * 2
  const height = 40 * Math.cos(Math.PI / 6)
  const start = (64 - half - height) / 2
  for (let y = 0; y < 64; y++)
    for (let x = 0; x < 64; x++) {
      const dx = (x + 0.5 - 32) / half,
        dy = y + 0.5 - start
      if (Math.abs(dx) >= 1) continue
      const edge = half * (1 - Math.abs(dx) * 0.5)
      let u, v, face
      if (dy < edge) {
        face = 0
        u = dy / half + dx * 0.5
        v = dy / half - dx * 0.5
      } else {
        face = dx < 0 ? 1 : 2
        u = dx < 0 ? 1 + dx : dx
        v = (dy - edge) / height
      }
      if (u < 0 || u >= 1 || v < 0 || v >= 1) continue
      const src = faces[face],
        w = src.width
      const a =
        4 * (Math.floor(u * w) + Math.floor(v * Math.min(w, src.height)) * w)
      const b = 4 * (x + y * 64)
      for (let c = 0; c < 3; c++)
        out.data[b + c] = Math.round(src.data[a + c] * [1, 0.81, 0.62][face])
      out.data[b + 3] = src.data[a + 3]
    }
  return PNG.sync.write(out)
}

// These items use entity atlases rather than item sprites.
function special(name, texture) {
  if (name === 'shield') {
    const src = PNG.sync.read(
      Buffer.from(texture('entity/shield/shield_base_nopattern')),
    )
    const out = new PNG({ width: 24, height: 24 })
    PNG.bitblt(src, out, 1, 1, 12, 22, 6, 1)
    return PNG.sync.write(out)
  }
  if (['chest', 'ender_chest', 'trapped_chest'].includes(name)) {
    const kind = {
      chest: 'normal',
      ender_chest: 'ender',
      trapped_chest: 'trapped',
    }[name]
    const src = PNG.sync.read(Buffer.from(texture('entity/chest/' + kind)))
    const top = new PNG({ width: 14, height: 14 })
    PNG.bitblt(src, top, 14, 0, 14, 14, 0, 0)
    function wall(x) {
      const face = new PNG({ width: 14, height: 14 })
      PNG.bitblt(src, face, x, 14, 14, 5, 0, 0)
      PNG.bitblt(src, face, x, 33, 14, 9, 0, 5)
      if (x === 14) PNG.bitblt(src, face, 1, 1, 2, 4, 6, 3)
      return PNG.sync.write(face)
    }
    return cube(PNG.sync.write(top), wall(14), wall(28))
  }
}
export function clientIcons(file = jar) {
  let assets
  try {
    assets = unzipSync(fs.readFileSync(file), {
      filter: ({ name }) =>
        name === prefix + 'textures/font/ascii.png' ||
        /^assets\/minecraft\/(?:(?:items|models\/(?:block|item))\/.+\.json|textures\/(?:item|block|entity\/(?:shield|chest)|gui\/sprites\/(?:container\/slot|hud))\/.+\.png)$/.test(
          name,
        ),
    })
  } catch {
    console.warn(
      'Minecraft client unavailable. Using text labels for inventory.',
    )
    return () => null
  }
  const cache = new Map()
  const texture = (key) => assets[prefix + 'textures/' + local(key) + '.png']
  const read = (key) => {
    const bytes = assets[prefix + key + '.json']
    return bytes ? JSON.parse(Buffer.from(bytes).toString()) : null
  }
  let font
  // In the 26.4.1 default bitmap font, digits occupy 5×7 pixels of each
  // 8×8 cell in row 3. Draw the shadow first so adjoining glyphs stay crisp.
  function countLabel(digits) {
    const source = texture('font/ascii')
    if (!source) return null
    font ??= PNG.sync.read(Buffer.from(source))
    if (font.width !== 128 || font.height !== 128) return null
    const out = new PNG({ width: digits.length * 6, height: 8 })
    for (const offset of [1, 0]) {
      for (let i = 0; i < digits.length; i++) {
        for (let y = 0; y < 7; y++)
          for (let x = 0; x < 5; x++) {
            const alpha =
              font.data[4 * ((24 + y) * 128 + Number(digits[i]) * 8 + x) + 3]
            if (!alpha) continue
            const j = 4 * ((y + offset) * out.width + i * 6 + x + offset)
            out.data.fill(offset ? 63 : 255, j, j + 3)
            out.data[j + 3] = alpha
          }
      }
    }
    return PNG.sync.write(out)
  }
  function resolve(name) {
    const count = /^hud_count_([1-9]\d{0,4})$/.exec(name)
    if (count) return countLabel(count[1])
    // Only serve explicitly mapped faces from this player's installed client.
    if (name.startsWith('terrain_')) {
      const key = name.slice(8)
      return blockFaces.includes(key) ? texture('block/' + key) : null
    }
    if (Object.hasOwn(hud, name)) return texture('gui/sprites/hud/' + hud[name])
    if (name.startsWith('empty_') && slots.includes(name.slice(6)))
      return texture('gui/sprites/container/slot/' + name.slice(6))
    const entity = special(name, texture)
    if (entity) return entity
    let item = read('items/' + name)?.model
    for (let i = 0; i < 8 && item && typeof item.model !== 'string'; i++)
      item = item.fallback ?? item.on_false ?? item.models?.[0]
    let id = local(item?.model)
    let textures = {}
    for (let i = 0; i < 12 && id; i++) {
      const model = read('models/' + id)
      if (!model) break
      textures = { ...model.textures, ...textures }
      id = local(model.parent)
    }
    function face(key) {
      let ref = textures[key]
      for (let i = 0; i < 10 && ref?.startsWith('#'); i++)
        ref = textures[ref.slice(1)]
      return ref ? texture(ref) : null
    }
    const flat = face('layer0') ?? texture('item/' + name)
    if (flat) return flat
    const side =
      face('east') ?? face('side') ?? face('all') ?? texture('block/' + name)
    const top = face('up') ?? face('top') ?? side
    const front = face('north') ?? face('front') ?? side
    if (top && front && side) return cube(top, front, side)
    return face('particle') ?? front ?? top
  }
  return (name) => {
    if (!/^[a-z0-9_]{1,80}$/.test(name)) return null
    if (!cache.has(name)) {
      let result
      try {
        result = resolve(name)
      } catch {
        return null
      }
      if (!result) return null
      if (cache.size >= 512) cache.delete(cache.keys().next().value)
      cache.set(name, result)
    }
    return cache.get(name)
  }
}
