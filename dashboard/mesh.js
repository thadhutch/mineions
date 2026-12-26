import { size as N, stride, bottom, index, material } from './blocks.js'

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
) {
  const data = tile.bytes.slice(),
    surface = centerY === null,
    cave = !surface,
    minY = cave ? Math.max(bottom, centerY - radius) : bottom,
    maxY = cave ? Math.min(top, centerY + radius - 1) : top,
    levels = cave ? Array.from({ length: N * N }, () => []) : null
  for (const [x, y, z, name] of edits) {
    const a = x - tile.left,
      b = z - tile.top
    if (a >= 0 && b >= 0 && a < N && b < N && y >= bottom && y <= top)
      data[index(a, y, b)] = material(name)
  }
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
    if (x < 0 || z < 0 || x >= N || z >= N || y < low || y < bottom || y > top)
      return 0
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
  const pos = [],
    rgb = [],
    indices = []
  const face = (a, b, c, d, tint, shade, heat) => {
    const first = pos.length / 3
    pos.push(...a, ...b, ...c, ...d)
    indices.push(first, first + 1, first + 2, first, first + 2, first + 3)
    const col = linear[tint]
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
      if (h === -1000) continue
      const first = surface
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
      const last = surface && !cutTrees ? tops[j] : h
      let heat = 0
      for (let y = first; y <= last; y++) {
        const m = visible(x, y, z)
        if (!m) continue
        if (cave || (surface && y === first)) {
          heat = 0
          for (const [a, lightY, b] of torches) {
            const d =
              (x - a) ** 2 +
              (z - b) ** 2 +
              (lightY - (cave ? y : h) - 1) ** 2 * 0.4
            if (d < 49) heat = Math.max(heat, (1 - Math.sqrt(d) / 7) ** 2)
          }
        }
        let s =
          (1 + Math.sin(x * 337 + z * 241 + y * 7) * 0.074) *
          (surface ? 1 : 0.85 + (0.36 * (y - centerY)) / radius)
        const t = m === 4 ? 1 : heat,
          X = x + 1,
          Y = y + 1,
          Z = z + 1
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
    torches: cave
      ? torches.filter(([x, y, z]) =>
          levels[z * N + x].some((h) => Math.abs(h - y) < 6),
        )
      : torches.filter(([x, y, z]) => Math.abs(floors[z * N + x] - y) < 6),
    count: heights.length,
  }
}
