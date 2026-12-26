import { material, index, size as side, stride, bottom } from './blocks.js'
import fs from 'node:fs'
import zlib from 'node:zlib'
import nbt from 'prismarine-nbt'
import { parentPort } from 'node:worker_threads'

// Decode saved Overworld chunks off the HTTP and Minecraft threads.
// Missing or partially written chunks stay blank and are retried next refresh.
export function section(states) {
  const palette = states.palette.map((p) =>
    String(
      typeof p === 'string' ? p : (p.id ?? p.Name ?? p.name ?? p[''] ?? 'air'),
    ).replace(/^minecraft:/, ''),
  )
  if (!states.data) return Object.assign(() => palette[0], { uniform: true })
  const bits = Math.max(4, Math.ceil(Math.log2(palette.length)))
  const width = Math.floor(64 / bits),
    mask = (1n << BigInt(bits)) - 1n
  return (i) =>
    palette[
      Number(
        (states.data[Math.floor(i / width)] >> BigInt((i % width) * bits)) &
          mask,
      )
    ]
}

const colors = [
  '#253936',
  '#91b265',
  '#52834a',
  '#376945',
  '#528faa',
  '#e6ce91',
  '#948c7b',
  '#c2b79c',
  '#875939',
  '#e7eaeb',
  '#b0804e',
  '#f1af43',
  '#4b4b51',
  '#263238',
  '#cb6344',
  '#545c60',
  '#6c9b54',
]
function color(block) {
  if (/leaves/.test(block)) return /spruce|dark/.test(block) ? 3 : 2
  if (/grass|moss|fern|flower/.test(block)) return 1
  if (/water|kelp/.test(block)) return 4
  if (/sand/.test(block)) return 5
  if (/snow|ice/.test(block)) return 9
  if (/torch|lantern|fire/.test(block)) return 11
  if (/lava/.test(block)) return 14
  if (/log|wood|podzol|dirt/.test(block)) return 8
  if (/planks|chest|table|fence|stairs|slab/.test(block)) return 10
  if (/gravel|clay/.test(block)) return 7
  if (/crop|wheat/.test(block)) return 16
  return 6
}
function chunk(region, cx, cz) {
  const at = region.readUIntBE(((cx & 31) + (cz & 31) * 32) * 4, 3) * 4096
  if (!at || region[at + 4] !== 2) return []
  const compressed = region.subarray(at + 5, at + 4 + region.readUInt32BE(at))
  const data = nbt.simplify(
    nbt.parseUncompressed(
      zlib.inflateSync(compressed, { maxOutputLength: 16777216 }),
    ),
  )
  return data.sections
    .filter((s) => s.block_states)
    .sort((a, b) => b.Y - a.Y)
    .map((s) => ({ base: s.Y * 16, get: section(s.block_states) }))
}

export function terrain({ x, z, y, volume = false }) {
  const size = volume ? side : 192,
    left = (x >> 4) * 16 - (volume ? 32 : 96),
    top = (z >> 4) * 16 - (volume ? 32 : 96)
  const pixels = Buffer.alloc(size * size * (volume ? stride : 2)),
    regions = new Map()
  let loaded = 0
  for (let row = 0; row < size; row += 16)
    for (let col = 0; col < size; col += 16) {
      const cx = (left + col) >> 4,
        cz = (top + row) >> 4
      const file =
        'data/world/dimensions/minecraft/overworld/region/r.' +
        (cx >> 5) +
        '.' +
        (cz >> 5) +
        '.mca'
      try {
        if (!regions.has(file))
          regions.set(file, fs.existsSync(file) ? fs.readFileSync(file) : null)
        const region = regions.get(file)
        if (!region) continue
        const sections = chunk(region, cx, cz)
        if (!sections.length) continue
        loaded++
        if (volume) {
          const palette = new Map()
          for (const { base, get } of sections) {
            if (base < bottom || base >= bottom + stride) continue
            const uniform = get.uniform ? material(get(0)) : null
            if (uniform === 0) continue
            for (let j = 0; j < 256; j++) {
              const start = index(col + (j & 15), base, row + (j >> 4))
              if (uniform !== null) {
                pixels.fill(uniform, start, start + 16)
                continue
              }
              for (let k = 0; k < 16; k++) {
                const b = get(j + k * 256)
                if (!palette.has(b)) palette.set(b, material(b))
                pixels[start + k] = palette.get(b)
              }
            }
          }
          continue
        }
        for (let j = 0; j < 256; j++) {
          const index = 2 * ((row + (j >> 4)) * size + col + (j & 15))
          for (const { base, get } of sections) {
            if (y !== null && (y < base || y > base + 15)) continue
            if (y === null && get.uniform && get(0).endsWith('air')) continue
            for (let k = y === null ? 15 : y - base; k >= 0; k--) {
              const b = get(j + k * 256)
              const empty = !b || b.endsWith('air')
              if (y === null && (empty || b === 'snow')) continue
              pixels[index] =
                y === null
                  ? color(b)
                  : empty
                    ? 13
                    : /lava|water|torch/.test(b)
                      ? color(b)
                      : 12
              pixels[index + 1] = Math.min(255, base + k + 64)
              break
            }
            if (pixels[index]) break
          }
        }
      } catch {
        /* A region can change while Paper is saving it. */
      }
    }
  return {
    left,
    top,
    y,
    size,
    colors,
    loaded,
    volume,
    pixels: volume ? pixels : pixels.toString('base64'),
    at: Date.now(),
  }
}
if (parentPort)
  parentPort.on('message', (q) => parentPort.postMessage(terrain(q)))
