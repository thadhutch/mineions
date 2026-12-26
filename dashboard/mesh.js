import {
  size as N,
  stride,
  bottom,
  index,
  voxel,
  families,
  faceIndex,
} from './blocks.js'

const colors = [
  0, 0x8796a2, 0xffba45, 0x39a1bc, 0xfb722d, 0x488967, 0x805130, 0x92b963,
  0x956345, 0xc0e3ed, 0xe2c583, 0xc2884b, 0x828078, 0xada799,
]
const linear = colors.map((c) =>
  [16, 8, 0].map((i) => (((c >> i) & 255) / 255) ** 2.2),
)
const directions = [
  [1, 0],
  [-1, 0],
  [0, 1],
  [0, -1],
]
const top = bottom + stride - 1
// Rebuild only when zoom crosses a band boundary.
export function caveRadius(distance) {
  return distance <= 30 ? 16 : distance <= 60 ? 32 : distance <= 96 ? 48 : 72
}
export function buildVolume(
  tile,
  centerY,
  edits = [],
  cutTrees = false,
  radius = 16,
  interior = false,
  daylight = 1,
) {
  const data = tile.bytes.slice(),
    surface = centerY === null,
    cave = !surface && !interior,
    minY = !surface ? Math.max(bottom, centerY - radius) : bottom,
    maxY = !surface ? Math.min(top, centerY + radius - 1) : top,
    levels = cave ? Array.from({ length: N * N }, () => []) : null
  for (const [x, y, z, name] of edits) {
    const a = x - tile.left,
      b = z - tile.top
    if (a >= 0 && b >= 0 && a < N && b < N && y >= bottom && y <= top)
      data[index(a, y, b)] = voxel(name)
  }
  // Preserve the detailed ID only for the local resource view.
  const ids = interior ? data.slice() : null
  for (let i = 0; i < data.length; i++)
    if (data[i] >= 16) data[i] = families[data[i]] ?? 1
  const floors = new Int16Array(N * N).fill(-1000),
    tops = floors.slice(),
    surfaces = floors.slice()
  const walls = [],
    ceilings = []
  function quad(vertices, a, b, c, d) {
    vertices.push(...a, ...b, ...c, ...a, ...c, ...d)
  }
  // Merge contiguous wall blocks into a single quad. Never close a passage
  // at a tile edge or add a ceiling where the viewing band cuts through air.
  function enclose(x, y, z, air) {
    const start = y + 1,
      roof = start + air,
      end = Math.min(roof, maxY + 1)
    if (roof <= maxY)
      quad(
        ceilings,
        [x, roof, z],
        [x, roof, z + 1],
        [x + 1, roof, z + 1],
        [x + 1, roof, z],
      )
    for (const [dx, dz] of directions) {
      const a = x + dx,
        b = z + dz
      if (a < 0 || b < 0 || a >= N || b >= N) continue
      const X = x + Number(dx > 0),
        Z = z + Number(dz > 0),
        U = X + Math.abs(dz),
        V = Z + Math.abs(dx)
      let first = start
      for (let h = start; h <= end; h++) {
        if (h < end && solid(data[index(a, h, b)])) continue
        if (first < h)
          quad(walls, [X, first, Z], [U, first, V], [U, h, V], [X, h, Z])
        first = h + 1
      }
    }
  }
  const torches = [],
    heights = []
  const solid = (m) => m && m !== 2
  for (let z = 0; z < N; z++)
    for (let x = 0; x < N; x++) {
      const i = z * N + x,
        base = index(x, bottom, z)
      let air = 0
      for (let y = top; y >= bottom; y--) {
        const m = data[base + y - bottom]
        if (m === 2 && (surface || (y <= maxY + 1 && y >= minY)))
          torches.push([x, y, z])
        if (!solid(m)) {
          air++
          continue
        }
        if (tops[i] === -1000) tops[i] = y
        if (m !== 5 && m !== 6 && surfaces[i] === -1000) surfaces[i] = y
        if (interior) {
          if (y <= minY) break
          continue
        }
        // Keep each walkable deck, excluding the outdoor surface above the cave.
        if (
          m !== 5 &&
          m !== 6 &&
          (surface || (y < surfaces[i] && y <= maxY && y >= minY && air >= 2))
        ) {
          if (floors[i] === -1000) floors[i] = y
          heights.push(y)
          if (surface) break
          levels[i].push(y)
          enclose(x, y, z, air)
        }
        if (cave && y <= minY) break
        air = 0
      }
    }
  if (surface) heights.sort((a, b) => a - b)
  const mid = surface
    ? (heights[Math.floor(heights.length / 2)] ?? 80)
    : centerY
  const low = surface
    ? Math.max(bottom, Math.min(mid - 9, (heights[0] ?? mid) - 1))
    : minY
  const visible = (x, y, z) => {
    if (
      x < 0 ||
      z < 0 ||
      x >= N ||
      z >= N ||
      (!interior && y < low) ||
      y < bottom ||
      y > top
    )
      return 0
    if (interior) {
      const m = data[index(x, y, z)]
      return solid(m) ? m : 0
    }
    const j = z * N + x,
      h = floors[j]
    if (h === -1000) return 0
    if (cave) return levels[j].includes(y) ? data[index(x, y, z)] : 0
    if (y <= h) {
      const m = data[index(x, y, z)]
      if (y < h && (!solid(m) || m === 3 || m === 4)) return 1
      return m
    }
    if (!surface || cutTrees) return 0
    const m = data[index(x, y, z)]
    return m === 5 || m === 6 ? m : 0
  }
  const clientUV = [],
    illumination = [],
    uv = [],
    pos = [],
    rgb = [],
    indices = []
  // Share a light sample across adjoining faces to soften torch falloff.
  const samples = new Map()
  function lighting(x, y, z) {
    const key = (z * (N + 1) + x) * (stride + 1) + y - bottom
    if (samples.has(key)) return samples.get(key)
    let occlusion = 0,
      glow = 0
    for (let i = x - 1; i <= x; i++)
      for (let j = y - 1; j <= y; j++)
        for (let k = z - 1; k <= z; k++) if (visible(i, j, k)) occlusion++
    for (const [a, b, c] of torches) {
      const d = (x - a - 0.5) ** 2 + (y - b - 0.65) ** 2 + (z - c - 0.5) ** 2
      if (d < 49) glow = Math.max(glow, (1 - Math.sqrt(d) / 7) ** 3)
    }
    const result = { glow, ao: 1 - 0.14 * Math.max(0, occlusion - 4) }
    samples.set(key, result)
    return result
  }
  let voxelID
  const face = (a, b, c, d, tint, shade, heat) => {
    const first = pos.length / 3
    pos.push(...a, ...b, ...c, ...d)
    // Grass sides have a thin, irregular turf edge.
    const tileID = tint === 7 && a[1] !== c[1] ? 14 : tint
    const u = (tileID % 4) / 4,
      v = Math.floor(tileID / 4) / 4
    uv.push(u, v, u + 0.25, v, u + 0.25, v + 0.25, u, v + 0.25)
    indices.push(first, first + 1, first + 2, first, first + 2, first + 3)
    const col = linear[tint]
    if (interior) {
      const id = faceIndex(
        voxelID,
        a[1] !== c[1],
        a[0] !== b[0] && a[1] === c[1],
      )
      // Each 16px face has an 8px gutter to keep adjacent tiles out of mipmaps.
      const left = (id % 8) / 8 + 8 / 256,
        base = Math.floor(id / 8) / 8 + 8 / 256
      clientUV.push(
        left,
        base,
        left + 16 / 256,
        base,
        left + 16 / 256,
        base + 16 / 256,
        left,
        base + 16 / 256,
      )
      for (const point of [a, b, c, d]) {
        const { glow, ao } = lighting(...point)
        const light = tint === 4 ? 1 : glow
        const ambient = shade * ao
        illumination.push(
          ambient + light * 1.9 * ao,
          ambient + light * 1.15 * ao,
          ambient + light * 0.45 * ao,
        )
        rgb.push(
          ambient * col[0] + light * 0.98 * ao,
          ambient * col[1] + light * 0.46 * ao,
          ambient * col[2] + light * 0.135 * ao,
        )
      }
      return
    }
    const factor = shade * (1 - heat * 0.68)
    let r = col[0] * factor + heat * 1.35,
      g = col[1] * factor + heat * 0.51,
      blue = col[2] * factor + heat * 0.08
    if (cave) {
      const warmth = Math.max(0, r - blue)
      r = r * 0.6 + warmth * 0.68
      g = g * 0.68 + warmth * 0.13
      blue *= 0.78
    }
    for (let k = 0; k < 4; k++) rgb.push(r, g, blue)
  }
  // Emit only exposed faces into one indexed mesh. Cave floors are separated from solid strata.
  for (let z = 0; z < N; z++)
    for (let x = 0; x < N; x++) {
      const j = z * N + x,
        h = floors[j]
      if (!interior && h === -1000) continue
      const first = interior
        ? minY
        : surface
          ? Math.max(
              low,
              Math.min(
                h,
                ...[
                  floors[j - 1],
                  floors[j + 1],
                  floors[j - N],
                  floors[j + N],
                ].map((v) => v ?? low),
              ),
            )
          : levels[j].at(-1)
      const last = interior ? maxY : surface && !cutTrees ? tops[j] : h
      let heat = 0
      for (let y = first; y <= last; y++) {
        const m = visible(x, y, z)
        if (!m) continue
        if (
          interior &&
          visible(x + 1, y, z) &&
          visible(x - 1, y, z) &&
          visible(x, y + 1, z) &&
          visible(x, y - 1, z) &&
          visible(x, y, z - 1) &&
          visible(x, y, z + 1)
        )
          continue
        if (cave || (surface && y === first)) {
          heat = 0
          for (const [a, lightY, b] of torches) {
            const d =
              (x - a) ** 2 +
              (z - b) ** 2 +
              (lightY - (surface ? h : y) - 1) ** 2 * 0.4
            if (d < 49) heat = Math.max(heat, (1 - Math.sqrt(d) / 7) ** 2)
          }
        }
        let s =
          (1 + Math.sin(x * 337 + z * 241 + y * 7) * 0.074) *
          (surface ? 1 : 0.85 + (0.36 * (y - centerY)) / radius)
        if (interior) {
          voxelID = ids[index(x, y, z)]
          s = y >= surfaces[j] ? 0.13 + daylight * 1.07 : 0.38
        }
        const t = m === 4 ? 1 : heat,
          X = x + 1,
          Y = y + 1,
          Z = z + 1
        if (interior && !visible(x, y - 1, z))
          face([x, y, z], [X, y, z], [X, y, Z], [x, y, Z], m, s * 0.57, t)
        if (!visible(x, Y, z)) {
          let ambient =
            (visible(x - 1, Y, z) ? 0.78 : 1) *
            (visible(x, Y, z - 1) ? 0.86 : 1)
          face([x, Y, z], [x, Y, Z], [X, Y, Z], [X, Y, z], m, s * ambient, t)
        }
        if (!visible(x - 1, y, z))
          face([x, y, z], [x, y, Z], [x, Y, Z], [x, Y, z], m, s * 0.42, t)
        if (!visible(X, y, z))
          face([X, y, Z], [X, y, z], [X, Y, z], [X, Y, Z], m, s * 0.64, t)
        if (!visible(x, y, z - 1))
          face([X, y, z], [x, y, z], [x, Y, z], [X, Y, z], m, s * 0.56, t)
        if (!visible(x, y, Z))
          face([x, y, Z], [X, y, Z], [X, Y, Z], [x, Y, Z], m, s * 0.78, t)
      }
    }
  return {
    pos,
    blocks: interior ? data : null,
    uv,
    clientUV,
    illumination,
    rgb,
    indices,
    walls,
    ceilings,
    mid,
    low,
    floors,
    levels,
    minY,
    maxY,
    radius,
    tops,
    surfaces,
    torches: interior
      ? torches
      : cave
        ? torches.filter(([x, y, z]) =>
            levels[z * N + x].some((h) => Math.abs(h - y) < 6),
          )
        : torches.filter(([x, y, z]) => Math.abs(floors[z * N + x] - y) < 6),
    count: interior ? indices.length / 6 : heights.length,
  }
}

// Original 16-pixel material patterns. Scalar values modulate the baked face lighting.
export function blockAtlas() {
  const pixels = new Uint8Array(64 * 64 * 4)
  let seed = 919
  const random = () =>
    (seed = (Math.imul(1664525, seed) + 1013904223) >>> 0) / 4294967296
  for (let tile = 0; tile < 16; tile++) {
    const cells = Array.from({ length: 256 }, () => random())
    const at = (x, y) => cells[(y & 15) * 16 + (x & 15)]
    for (let y = 0; y < 16; y++)
      for (let x = 0; x < 16; x++) {
        const fine = at(x, y),
          grain = at(x >> 1, y >> 1)
        const band = at((x + (y >> 2) * 3) >> 2, y >> 1)
        let value = 0.83 + 0.25 * (grain - 0.5) + 0.24 * (fine - 0.5)
        if (tile === 1 || tile === 12) {
          const row = (y + (x > 9 ? 1 : 0)) >> 2
          const chip = at((x + row * 3) >> 2, row)
          value = 0.65 + 0.3 * chip + 0.22 * (band - 0.5) + 0.13 * (fine - 0.5)
          if (tile === 12 && (y % 4 === 0 || (x + row * 3) % 7 === 0))
            value *= 0.55
          if (fine < 0.06) value *= 0.75
        } else if (tile === 6) value = 0.62 + 0.34 * at(x, y >> 3) + 0.08 * fine
        else if (tile === 11)
          value = y % 4 === 0 ? 0.42 : 0.7 + 0.25 * at(x >> 3, y)
        else if (tile === 3 || tile === 4)
          value = 0.6 + 0.44 * at(x >> 2, y) + 0.1 * fine
        else if (tile === 5 || tile === 7)
          value = 0.53 + 0.34 * grain + 0.25 * fine
        if (x === 0 || y === 0) value *= 0.84
        const i =
          4 * ((Math.floor(tile / 4) * 16 + y) * 64 + (tile % 4) * 16 + x)
        pixels.fill(Math.min(255, Math.round(value * 255)), i, i + 3)
        if (tile === 14 && y < 12 + Math.floor(at(x, 1) * 3)) {
          pixels[i + 1] *= 0.26
          pixels[i + 2] *= 0.36
        }
        pixels[i + 3] = 255
      }
  }
  return pixels
}

// Traverse only the voxels under the crosshair, in order of ray entry.
export function targetBlock(origin, direction, read, reach = 4.5) {
  if (
    !origin.every(Number.isFinite) ||
    !direction.every(Number.isFinite) ||
    !Number.isFinite(reach)
  )
    return null
  const cell = origin.map(Math.floor)
  const step = direction.map(Math.sign)
  const stride = direction.map((v) => (v ? Math.abs(1 / v) : Infinity))
  const next = direction.map((v, i) =>
    v ? (cell[i] + (v > 0 ? 1 : 0) - origin[i]) / v : Infinity,
  )
  while (true) {
    const axis = next.indexOf(Math.min(...next))
    if (next[axis] > reach) return null
    cell[axis] += step[axis]
    next[axis] += stride[axis]
    const m = read(...cell)
    if (m && m !== 2 && m !== 3 && m !== 4) return cell
  }
}
