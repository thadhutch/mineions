import * as T from './three.module.min.js'
import { parts } from './models.js'
import { buildVolume, caveRadius, blockAtlas, targetBlock } from './mesh.js'
import { size as N, stride, blockFaces, index, bottom } from './blocks.js'

const $ = (id) => document.getElementById(id)
const clamp = (x, a, b) => Math.max(a, Math.min(x, b))

const names = ['Alder', 'Willow']
const format = (a) => a.label || a.type.replaceAll('_', ' ').toLowerCase()
// The local dashboard reads only the allowed block faces from the installed
// client. Keep the generated atlas for machines without that installation.
async function loadClientFaces() {
  const image = document.createElement('canvas')
  image.width = image.height = 256
  const ctx = image.getContext('2d')
  ctx.imageSmoothingEnabled = false
  const faces = await Promise.all(
    blockFaces.map(async (name) => {
      if (!name) return null
      const img = new Image()
      img.src = '/icons/terrain_' + name + '.png'
      try {
        await img.decode()
        return img
      } catch {
        return null
      }
    }),
  )
  if (!faces[1]) return null
  for (let id = 1; id < faces.length; id++) {
    const src = faces[id] ?? faces[1],
      x = (id % 8) * 32 + 8,
      y = 232 - Math.floor(id / 8) * 32
    const name = blockFaces[id]
    ctx.drawImage(src, 0, 0, src.width, src.width, x, y, 16, 16)
    const tint =
      name === 'grass_block_top'
        ? '#8bcb59'
        : name === 'water_still'
          ? '#4484e0'
          : name.endsWith('_leaves') && name !== 'cherry_leaves'
            ? '#65aa49'
            : null
    if (tint) {
      ctx.globalCompositeOperation = 'multiply'
      ctx.fillStyle = tint
      ctx.fillRect(x, y, 16, 16)
      ctx.globalCompositeOperation = 'source-over'
    }
    // Extrude edge pixels across the empty border around this face.
    for (const i of [0, 15])
      ctx.drawImage(image, x + i, y, 1, 16, x + (i ? 16 : -8), y, 8, 16)
    for (const i of [0, 15]) {
      ctx.drawImage(image, x - 8, y + i, 32, 1, x - 8, y + (i ? 16 : -8), 32, 8)
    }
  }
  const map = new T.CanvasTexture(image)
  map.colorSpace = T.SRGBColorSpace
  map.magFilter = T.NearestFilter
  map.minFilter = T.NearestMipmapLinearFilter
  return map
}

export function createViewer(syncDepth) {
  const canvas = $('world3d'),
    renderer = new T.WebGLRenderer({ canvas, antialias: true, alpha: true })
  renderer.setPixelRatio(Math.min(2, devicePixelRatio))
  const scene = new T.Scene(),
    lens = new T.PerspectiveCamera(70, 1, 0.035, 90),
    overview = new T.OrthographicCamera(-50, 50, 50, -50, 0.1, 700)
  let camera = overview,
    eye = false,
    lookX = 0,
    lookY = 0
  const reduced = matchMedia('(prefers-reduced-motion: reduce)')
  const textureSettings = [false, true]
  const atlas = new T.DataTexture(blockAtlas(), 64, 64)
  atlas.magFilter = T.NearestFilter
  atlas.minFilter = T.LinearMipmapLinearFilter
  atlas.generateMipmaps = true
  atlas.needsUpdate = true
  // Project actors in a separate pass so trees and foreground walls don't obscure them.
  const figures = new T.Scene()
  renderer.autoClear = false
  const world = new T.Group()
  scene.add(world)
  const outline = new T.LineSegments(
    new T.EdgesGeometry(new T.BoxGeometry(1.004, 1.004, 1.004)),
    new T.LineBasicMaterial({
      color: 0x0d1012,
      transparent: true,
      opacity: 0.75,
    }),
  )
  outline.visible = false
  scene.add(outline)
  const sight = new T.Vector3()
  function highlight() {
    const cell = targetBlock(
      lens.position.toArray(),
      lens.getWorldDirection(sight).toArray(),
      (x, y, z) => {
        x -= tile.left
        z -= tile.top
        if (
          x >= 0 &&
          x < N &&
          z >= 0 &&
          z < N &&
          y >= bottom &&
          y < bottom + stride
        )
          return mesh.blocks[index(x, y, z)]
      },
    )
    outline.visible = !!cell
    if (cell) outline.position.set(cell[0] + 0.5, cell[1] + 0.5, cell[2] + 0.5)
  }
  const sun = new T.DirectionalLight(0xfff0cd, 2.1)
  sun.position.set(18, 32, 10)
  figures.add(sun, new T.HemisphereLight(0xfffcee, 0xc6cfdf, 1.8))
  const box = new T.BoxGeometry(),
    mat = new T.MeshLambertMaterial()
  const crowd = new T.InstancedMesh(box, mat, 5000)
  crowd.frustumCulled = false
  crowd.count = 0
  figures.add(crowd)
  const dummy = new T.Object3D(),
    color = new T.Color(),
    projected = new T.Vector3()
  const tex = document.createElement('canvas')
  tex.width = tex.height = 96
  const ctx = tex.getContext('2d'),
    gradient = ctx.createRadialGradient(48, 48, 0, 48, 48, 48)
  gradient.addColorStop(0, '#fffbd7')
  gradient.addColorStop(0.11, '#ffcb6cbb')
  gradient.addColorStop(0.4, '#ff8e2540')
  gradient.addColorStop(1, '#ff962100')
  ctx.fillStyle = gradient
  ctx.fillRect(0, 0, 96, 96)
  const halo = new T.SpriteMaterial({
    map: new T.CanvasTexture(tex),
    transparent: true,
    depthWrite: false,
    blending: T.AdditiveBlending,
  })
  const material = new T.MeshBasicMaterial({ vertexColors: true })
  const haze = new T.Fog(0x101d2a, 180, 251)
  function glass(color, opacity) {
    return new T.MeshBasicMaterial({
      color,
      opacity,
      transparent: true,
      depthWrite: false,
      side: T.DoubleSide,
      forceSinglePass: true,
    })
  }
  const wallMaterial = glass(0x5595bb, 0.24),
    ceilingMaterial = glass(0x89cdef, 0.18)
  let clientMap, loadingFaces, terrain
  function texture() {
    const on = $('textures').checked
    textureSettings[Number(eye)] = on
    const useClient = eye && on && clientMap
    if (eye && on && !loadingFaces) {
      loadingFaces = loadClientFaces()
        .then((map) => {
          clientMap = map
          if (eye && map) texture()
        })
        .catch((error) => console.warn('Local block faces unavailable', error))
    }
    const map = on ? useClient || atlas : null
    if (material.map !== map) {
      material.map = map
      material.needsUpdate = true
    }
    material.color.setScalar(on && !useClient ? 1.19 : 1)
    if (terrain && mesh) {
      terrain.setAttribute(
        'color',
        new T.Float32BufferAttribute(
          useClient ? mesh.illumination : mesh.rgb,
          3,
        ),
      )
      terrain.setAttribute(
        'uv',
        new T.Float32BufferAttribute(useClient ? mesh.clientUV : mesh.uv, 2),
      )
    }
    dirty = true
  }
  $('textures').onchange = texture
  const lineMat = new T.LineBasicMaterial({ color: 0xffd780 })
  const trails = new T.LineSegments(new T.BufferGeometry(), lineMat)
  scene.add(trails)
  let tile,
    mesh,
    frame,
    seq = 0,
    enabled = false,
    centerY = null,
    side = false,
    follow = '',
    orbit = false,
    drag,
    dirty = true
  let tx = 0,
    tz = 0,
    ty = 80,
    distance = 121,
    angle = 0.68,
    pitch = 0.56,
    sceneKey = '',
    editKey = '',
    pendingFocus = false
  let actors = new Map(),
    markers = [],
    last = 0,
    hover,
    loadedAt = 0,
    stamp = '',
    w = 0,
    h = 0
  function notify(s) {
    $('warning').hidden = !s
    $('warning').textContent = s
  }
  const keyFor = (a) => (a.label && a.label !== 'Player' ? a.label : '#' + a.id)
  let listKey = ''
  function menu() {
    const list = Array.from(actors.values(), (a) => a.to)
      .filter((a) => !names.includes(a.label))
      .sort(
        (a, b) =>
          a.kind.localeCompare(b.kind) ||
          a.type.localeCompare(b.type) ||
          a.id - b.id,
      )
    const key = list.map((a) => a.id + a.type).join('/')
    if (key === listKey || document.activeElement === $('follow')) return
    listKey = key
    const menu = $('follow')
    for (const old of menu.querySelectorAll('optgroup')) old.remove()
    let current
    for (const a of list) {
      if (!current || current.label !== a.kind) {
        current = document.createElement('optgroup')
        current.label = a.kind
        menu.append(current)
      }
      current.append(
        new Option(
          format(a) + (a.label === 'You' ? '' : ' · ' + a.id),
          keyFor(a),
        ),
      )
    }
    menu.value = follow
  }
  function posAt(n) {
    const a = frame.actors?.find((a) => keyFor(a) === n)
    if (a && frame.connected) return a
    const b = frame.bots[n]
    return b && !b.online && b.pos?.world === frame.world ? b.pos : null
  }
  function ground(x, z, y) {
    const a = Math.floor(x) - tile.left,
      b = Math.floor(z) - tile.top
    if (a < 0 || a >= N || b < 0 || b >= N) return -1000
    const i = b * N + a
    if (!mesh.levels) return mesh.floors[i]
    if (y < mesh.minY || y > mesh.maxY + 2 || y > mesh.surfaces[i]) return -1000
    return mesh.levels[i].find((floor) => floor < y + 0.5) ?? -1000
  }
  function rebuild() {
    if (!tile) return
    for (const child of world.children) {
      if (!child.isSprite && child.geometry !== box) child.geometry.dispose()
      if (child.isGridHelper) child.material.dispose()
    }
    world.clear()
    const daylight =
      clamp(
        0.5 + 2 * Math.cos(((frame.ticks - 6000) * Math.PI) / 12000),
        0,
        1,
      ) * (frame.weather === 'Clear' ? 1 : 0.68)
    const horizon = new T.Color(0x11192e).lerp(new T.Color(0xb4cbdd), daylight)
    canvas.style.setProperty(
      '--sky',
      '#' +
        new T.Color(0x080f25)
          .lerp(new T.Color(0x81acf0), daylight)
          .getHexString(),
    )
    canvas.style.setProperty('--horizon', '#' + horizon.getHexString())
    const eyeY = eye ? Math.floor(posAt(follow)?.y ?? ty) : null
    mesh = buildVolume(
      tile,
      eyeY ?? centerY,
      frame.edits,
      $('canopy').checked === false,
      eye ? 24 : caveRadius(distance),
      eye,
      daylight,
    )
    world.position.set(tile.left, 0, tile.top)
    const geometry = new T.BufferGeometry()
    geometry.setAttribute('position', new T.Float32BufferAttribute(mesh.pos, 3))
    terrain = geometry
    texture()
    geometry.setIndex(mesh.indices)
    world.add(new T.Mesh(geometry, material))
    scene.fog = eye
      ? new T.Fog(centerY === null ? horizon : 0x151c27, 9, 26)
      : centerY === null
        ? null
        : haze
    for (const [vertices, mat] of [
      [mesh.walls, wallMaterial],
      [mesh.ceilings, ceilingMaterial],
    ]) {
      if (!vertices.length) continue
      const shell = new T.BufferGeometry()
      shell.setAttribute('position', new T.Float32BufferAttribute(vertices, 3))
      world.add(new T.Mesh(shell, mat))
    }
    for (const [x, y, z] of mesh.torches) {
      const light = new T.Sprite(halo)
      light.position.set(x + 0.5, y + (eye ? 0.65 : 1), z + 0.5)
      const glow = eye ? 1.1 : centerY === null ? 8 : 10
      light.scale.set(glow, glow, 1)
      light.renderOrder = 1
      world.add(light)
      const head = new T.Mesh(box, torch)
      head.position.set(x + 0.5, y + 0.65, z + 0.5)
      if (eye) {
        const handle = new T.Mesh(box, wood)
        handle.scale.set(0.12, 0.54, 0.12)
        handle.position.set(x + 0.5, y + 0.27, z + 0.5)
        world.add(handle)
        head.scale.set(0.15, 0.22, 0.15)
      } else head.scale.set(0.24, 1, 0.24)
      world.add(head)
    }
    const grid = new T.GridHelper(N, 20, 0xb1dacf, 0x8aabb3)
    grid.material.transparent = true
    grid.material.opacity = 0.15
    grid.position.set(N / 2, mesh.low - 0.5, N / 2)
    grid.visible = !eye
    world.add(grid)
    if (!follow && !(side && drag?.pan))
      ty = centerY === null ? mesh.mid - 3 : centerY
    if (pendingFocus) {
      pendingFocus = false
      aim()
    }
    notify(
      !mesh.count
        ? centerY === null
          ? 'No saved terrain here'
          : 'No open floors here · try another Y level'
        : '',
    )
    decorate()
    dirty = true
  }
  const wood = new T.MeshBasicMaterial({ color: 0x985635 })
  const torch = new T.MeshBasicMaterial({ color: 0xffe298 })
  async function load(force = false) {
    const x = Math.floor(tx),
      z = Math.floor(tz)
    const left = (x >> 4) * 16 - 32,
      top = (z >> 4) * 16 - 32,
      key = left + ',' + top
    if (
      !force &&
      tile &&
      Math.abs(tx - tile.left - N / 2) < 16 &&
      Math.abs(tz - tile.top - N / 2) < 16
    ) {
      if (sceneKey) {
        seq++
        sceneKey = ''
      }
      if (pendingFocus) {
        pendingFocus = false
        aim()
      }
      return
    }
    if (sceneKey === key) return
    sceneKey = key
    const id = ++seq
    try {
      const r = await fetch('/volume?x=' + x + '&z=' + z)
      if (!r.ok) throw Error('Map unavailable')
      const bytes = new Uint8Array(await r.arrayBuffer())
      if (bytes.length !== N * N * stride) throw Error('Incomplete terrain')
      if (id !== seq || !enabled) return
      tile = { left, top, bytes }
      loadedAt = Date.now()
      $('mapTime').textContent = 'Read at ' + new Date().toLocaleTimeString()
      rebuild()
    } catch (e) {
      if (id === seq) notify('3D terrain unavailable · try 2D')
    } finally {
      if (id === seq) sceneKey = ''
    }
  }
  function controls() {
    $('side').setAttribute('aria-pressed', side)
    $('ruler').hidden = !side
    if (centerY !== null) syncDepth(centerY)
  }
  function layer(y) {
    if (!eye && y === null && (side || pitch < 0.24)) {
      side = false
      pitch = 0.56
    }
    centerY = y === null ? null : clamp(y, -64, 319)
    $('surface').setAttribute('aria-pressed', centerY === null)
    $('caves').setAttribute('aria-pressed', centerY !== null)
    $('caveControls').hidden = centerY === null
    controls()
    canvas.classList.toggle('underground', centerY !== null)
    rebuild()
  }
  function aim() {
    if (!tile || !mesh) return
    const p = posAt(follow)
    if (!p) return
    ty = p.y + 1
    const i = (Math.floor(p.z) - tile.top) * N + Math.floor(p.x) - tile.left
    const under = mesh.surfaces[i] > p.y + 1.5
    if (eye) {
      if (under !== (centerY !== null)) layer(under ? Math.floor(p.y) : null)
      else if (Math.abs(p.y - mesh.mid) > 6) rebuild()
      return
    }
    if (
      (under || side) &&
      (centerY === null ||
        Math.abs(p.y - centerY) >= 8 ||
        mesh.radius !== caveRadius(distance))
    ) {
      layer(Math.floor(p.y))
    }
    if (!under && centerY !== null && !side) layer(null)
  }
  function meter(id, icon, value, label) {
    const el = $(id)
    el.hidden = value == null
    if (value == null || el.dataset.value === String(value)) return
    el.dataset.value = String(value)
    el.setAttribute('role', 'img')
    el.setAttribute('aria-label', label + ' ' + value + ' of 20')
    el.replaceChildren()
    for (let i = 0; i < 10; i++) {
      const unit = document.createElement('span')
      const amount = Math.ceil(value) - 2 * i
      const img = new Image()
      img.alt = ''
      if (amount > 0 && icon !== 'air') {
        const bg = new Image()
        bg.alt = ''
        bg.src = '/icons/hud_' + icon + '_empty.png'
        bg.onerror = () => bg.remove()
        unit.append(bg)
      }
      img.src =
        '/icons/hud_' +
        icon +
        (amount < 1 ? '_empty' : amount === 1 ? '_half' : '') +
        '.png'
      img.onerror = () => (unit.textContent = amount > 0 ? '◆' : '◇')
      unit.append(img)
      el.append(unit)
    }
  }
  let beltKey = ''
  function belt(a) {
    const bar = $('hotbar'),
      xp = $('xp')
    const available = a.hotbar?.length === 9
    bar.hidden = xp.hidden = !available
    if (!available) return false
    const key = JSON.stringify([
      a.hotbar,
      a.selectedSlot,
      a.offhand,
      a.level,
      a.xp,
    ])
    if (key === beltKey) return true
    beltKey = key
    bar.replaceChildren()
    const add = (stack, index) => {
      const node = document.createElement('div')
      node.className = index === -1 ? 'offhand' : 'beltSlot'
      if (index === a.selectedSlot) node.classList.add('equipped')
      bar.append(node)
      if (!stack || !/^[A-Z0-9_]{1,80}$/.test(stack.id)) return
      const icon = new Image()
      icon.className = 'sprite'
      icon.alt = stack.id.toLowerCase().replaceAll('_', ' ')
      icon.src = '/icons/' + stack.id.toLowerCase() + '.png'
      icon.onerror = () => node.prepend(icon.alt.slice(0, 2))
      node.append(icon)
      if (stack.count > 1) {
        const amount = document.createElement('b')
        const count = new Image()
        count.className = 'stackCount'
        count.alt = String(stack.count)
        count.src = '/icons/hud_count_' + Number(stack.count) + '.png'
        amount.append(count)
        node.append(amount)
      }
      if (stack.remaining != null) {
        const wear = document.createElement('i')
        const f = clamp(stack.remaining, 0, 1)
        wear.style.setProperty('--left', (Math.round(f * 13) / 13) * 100 + '%')
        wear.style.setProperty(
          '--color',
          'hsl(' + Math.round(f * 120) + ' 100% 48%)',
        )
        node.append(wear)
      }
    }
    a.hotbar.forEach(add)
    if (a.offhand) add(a.offhand, -1)
    xp.firstElementChild.style.clipPath =
      'inset(0 ' + (100 - clamp(a.xp, 0, 1) * 100) + '% 0 0)'
    xp.lastElementChild.textContent = a.level || ''
    xp.setAttribute(
      'aria-label',
      'Level ' + a.level + ' · ' + Math.round(a.xp * 100) + '%',
    )
    return true
  }
  function survival(a, moving) {
    const bot = frame.bots[a.label]
    meter('healthBar', 'heart', a.health, 'Health')
    meter('foodBar', 'food', a.food ?? bot?.food, 'Hunger')
    meter('armorBar', 'armor', a.armor || null, 'Armor')
    meter('airBar', 'air', a.air == null ? null : Math.ceil(a.air * 20), 'Air')
    const hasBelt = belt(a)
    $('grip').style.setProperty(
      '--brightness',
      String(0.54 + (0.46 * (a.light ?? 12)) / 15),
    )
    $('grip').classList.toggle(
      'empty',
      a.kind === 'player' && (!a.held || a.held === 'AIR'),
    )
    const item = $('handItem'),
      slot = $('handSlot')
    const id =
      /^[A-Z0-9_]{1,80}$/.test(a.held) && a.held !== 'AIR' ? a.held : ''
    slot.hidden = hasBelt || !id
    if (item.dataset.id !== id) {
      item.dataset.id = id
      item.hidden = !id
      slot.replaceChildren()
      slot.classList.remove('missing')
      if (id) {
        const name = id.toLowerCase().replaceAll('_', ' ')
        item.alt = name
        item.classList.toggle(
          'tool',
          /_(SWORD|AXE|PICKAXE|SHOVEL|HOE|SPEAR)$/.test(id),
        )
        item.src = '/icons/' + id.toLowerCase() + '.png'
        const icon = item.cloneNode()
        icon.removeAttribute('id')
        icon.alt = ''
        slot.title = name
        icon.onerror = () => {
          if (!slot.contains(icon)) return
          slot.classList.add('missing')
          slot.textContent = name
        }
        slot.append(icon)
      }
    }
    const grip = $('grip')
    grip.classList.toggle('walking', moving)
    if (
      a.swing &&
      !reduced.matches &&
      grip.dataset.swing !== String(frame.at)
    ) {
      grip.dataset.swing = frame.at
      grip.animate(
        [
          { translate: '0 0', rotate: '0deg' },
          { translate: '-48% -9%', rotate: '-47deg', offset: 0.39 },
          { translate: '0 0', rotate: '0deg' },
        ],
        { duration: 340, easing: 'ease-out' },
      )
    }
  }
  let hideTimer
  function showTools() {
    const map = canvas.parentElement
    map.classList.remove('immersive')
    clearTimeout(hideTimer)
    if (eye) hideTimer = setTimeout(() => map.classList.add('immersive'), 2100)
  }
  for (const event of ['pointermove', 'pointerdown', 'focusin', 'keydown'])
    canvas.parentElement.addEventListener(event, showTools)
  function switchEye(value) {
    eye = value
    outline.visible = false
    showTools()
    camera = eye ? lens : overview
    lookX = lookY = 0
    lens.fov = 70
    orbit = false
    canvas.parentElement.classList.toggle('eyes', eye)
    $('pov').setAttribute('aria-pressed', eye)
    $('pov').textContent = eye ? 'Exit view' : 'First person'
    $('pov').title = eye ? 'Return to 3D overview' : 'Follow at eye level'
    canvas.title = eye ? 'Drag to look around · Double-click to reset' : ''
    canvas.setAttribute(
      'aria-label',
      eye
        ? 'First person. Drag to look around, double-click to reset, scroll to zoom.'
        : '3D world. Drag to rotate, shift-drag to pan, scroll to zoom.',
    )
    $('crosshair').hidden = !eye
    $('eyeHud').hidden = !eye
    $('textures').checked = textureSettings[Number(eye)]
    syncButtons()
  }
  $('pov').onclick = () => {
    if (eye) {
      switchEye(false)
      if (centerY === null && side) {
        side = false
        pitch = 0.56
        controls()
      }
      rebuild()
      aim()
      return
    }
    watch([follow, ...names, 'You'].find((n) => n && posAt(n)?.type))
  }
  function watch(target) {
    if (!target || !posAt(target)?.type) {
      notify('First person needs a live companion or player')
      return
    }
    if (target !== follow) focus(target)
    if (eye) return
    switchEye(true)
    rebuild()
    aim()
  }
  function focus(n) {
    if (eye && !posAt(n)?.type) {
      switchEye(false)
      layer(centerY)
    }
    lookX = lookY = 0
    follow = n
    orbit = false
    syncButtons()
    const p = posAt(n)
    if (p) {
      if (p.kind && p.kind !== 'player')
        $(p.kind === 'hostile' ? 'enemies' : 'wild').checked = true
      tx = p.x
      tz = p.z
      ty = p.y + 1
      if (!side && !eye) distance = 23
      pendingFocus = true
      load()
      if (eye) decorate()
    }
    dirty = true
  }
  function syncButtons() {
    $('orbit').setAttribute('aria-pressed', orbit)
    $('follow').value = follow
  }
  function home(center) {
    focus('')
    if (centerY !== null) layer(null)
    tx = center.x
    tz = center.z
    angle = 0.68
    pitch = 0.56
    distance = 121
    ty = mesh ? mesh.mid - 3 : 80
    load()
    dirty = true
  }
  function sample(a, t) {
    const f = clamp((t - a.start) / 950, 0, 1)
    const p = a.from,
      q = a.to
    return {
      x: p.x + (q.x - p.x) * f,
      y: p.y + (q.y - p.y) * f,
      z: p.z + (q.z - p.z) * f,
      yaw:
        p.yaw +
        ((Math.atan2(
          Math.sin(((q.yaw - p.yaw) * Math.PI) / 180),
          Math.cos(((q.yaw - p.yaw) * Math.PI) / 180),
        ) *
          180) /
          Math.PI) *
          f,
      pitch: (p.pitch ?? 0) + ((q.pitch ?? 0) - (p.pitch ?? 0)) * f,
    }
  }
  function update(s, center) {
    frame = s
    if (!enabled) return
    const now = performance.now(),
      next = new Map()
    for (const a of (s.connected ? s.actors : []) || []) {
      const old = actors.get(a.id)
      let from = old ? sample(old, now) : a
      const delta = Math.hypot(from.x - a.x, from.y - a.y, from.z - a.z)
      if (delta > 12) from = a
      next.set(a.id, {
        from,
        to: a,
        start: now,
        moving: delta > 0.08 && delta < 12,
        boxes: parts(a),
      })
    }
    actors = next
    menu()
    if (!tile) {
      if (!sceneKey) home(center)
      return
    }
    const edits = JSON.stringify(s.edits)
    if (editKey !== edits) {
      editKey = edits
      rebuild()
    }
    if (follow) {
      const p = posAt(follow)
      if (eye && !p?.type) focus('')
      else if (p) {
        if (
          Math.abs(p.x - tile.left - N / 2) > 16 ||
          Math.abs(p.z - tile.top - N / 2) > 16
        ) {
          tx = p.x
          tz = p.z
          pendingFocus = true
          load()
        } else aim()
      } else focus('')
    }
    if (!document.hidden && now - last > 0 && Date.now() - loadedAt >= 30000)
      load(true)
    decorate()
    dirty = true
  }
  function decorate() {
    if (!mesh || !frame) return
    const points = []
    if ($('trails').checked)
      for (const n of names) {
        let prev
        for (const p of frame.trails[n]) {
          if (Math.abs(p.y - ground(p.x, p.z, p.y) - 1) > 3) {
            prev = null
            continue
          }
          if (
            prev &&
            p.at - prev.at < 60000 &&
            Math.hypot(prev.x - p.x, prev.z - p.z) < 10
          )
            points.push(
              prev.x + 0.5,
              prev.y + 0.25,
              prev.z + 0.5,
              p.x + 0.5,
              p.y + 0.25,
              p.z + 0.5,
            )
          prev = p
        }
      }
    trails.geometry.dispose()
    trails.geometry = new T.BufferGeometry()
    trails.geometry.setAttribute(
      'position',
      new T.Float32BufferAttribute(points, 3),
    )
    trails.visible = !eye && points.length > 0
    if (eye) {
      const target = [...actors.values()].find((a) => keyFor(a.to) === follow)
      if (target) survival(target.to, target.moving)
      dirty = true
      return
    }
    const tags = []
    function add(p, text, cls, n) {
      if (
        !p ||
        (p.world && p.world !== frame.world) ||
        ground(p.x, p.z, p.y) === -1000
      )
        return
      const y = ground(p.x, p.z, p.y) + 1

      tags.push({ p: { ...p, y: Math.max(p.y, y) }, text, cls, n })
    }
    if ($('bases').checked && centerY === null) {
      add(frame.camp, '⚑ Camp', 'place')
      add(frame.home, '⌂ Home', 'place')
    }
    for (const n of names) {
      if ($('deaths').checked && frame.bots[n].death) {
        const [world, x, y, z] = frame.bots[n].death.split(' ')
        add({ world, x: +x, y: +y, z: +z }, '✝ ' + n + ' · ' + y, 'lost place')
      }
      const p = posAt(n)
      if (p)
        add(
          p,
          n +
            (frame.bots[n].online && frame.connected ? '' : ' · last seen') +
            (p.y < ground(p.x, p.z, p.y) - 2 ? ' ↓' : ''),
          'companion ' + n,
          n,
        )
    }
    if (frame.connected) add(frame.player, 'You', 'player')
    const key = JSON.stringify(tags.map((t) => [t.text, t.cls]))
    if (key !== stamp) {
      stamp = key
      $('markers').replaceChildren()
      for (const tag of tags) {
        const el = document.createElement(tag.n ? 'button' : 'span')
        el.className = 'pin ' + tag.cls
        el.textContent = tag.text
        if (tag.n) el.dataset.name = tag.n
        $('markers').append(el)
      }
    }
    markers = tags.map((t, i) => ({ ...t, el: $('markers').children[i] }))
    dirty = true
  }
  function screen(p, dy = 0) {
    projected.set(p.x, p.y + dy, p.z).project(camera)
    return [((projected.x + 1) * w) / 2, ((1 - projected.y) * h) / 2]
  }
  function screenPointBehind(p) {
    const z = projected.set(p.x, p.y + 1, p.z).project(camera).z
    return z < -1 || z > 1
  }
  function people(t) {
    let count = 0,
      num = 0,
      near = 22,
      tip = ''
    for (const a of actors.values()) {
      const p = sample(a, t),
        q = a.to
      if (
        q.kind !== 'player' &&
        !$(q.kind === 'hostile' ? 'enemies' : 'wild').checked
      )
        continue
      if (eye && (keyFor(q) === follow || screenPointBehind(p))) continue
      const floor = eye ? null : ground(p.x, p.z, p.y)
      if (
        !eye &&
        keyFor(q) !== follow &&
        (floor === -1000 || p.y < floor - 1.4)
      )
        continue
      const size =
        (q.small ? 0.58 : 1) * (eye ? 1 : clamp(distance / 29, 1, 2.25))
      const [x, y] = screen(p, size)
      if (x < -30 || x > w + 30 || y < -30 || y > h + 30) continue
      if (q.kind !== 'player') num++
      if (hover && !eye) {
        const d = Math.hypot(x - hover.x, y - hover.y)
        if (d < near) {
          near = d
          tip = format(q) + ' · ' + q.health + ' HP · Y ' + Math.floor(p.y)
        }
      }
      const yaw = (-q.yaw * Math.PI) / 180,
        co = Math.cos(yaw),
        si = Math.sin(yaw)
      const gait = a.moving ? Math.sin(t * 0.012) * 0.44 : 0
      for (const b of a.boxes) {
        let by = b.y,
          bz = b.z,
          rx = 0,
          rz = 0
        if (b.hinge === 3) rz = Math.sin(t * 0.016) * 0.7 * Math.sign(b.x)
        else if (b.hinge) {
          const arm = Math.abs(b.hinge) === 2
          const pivot = arm ? 1.36 : b.y * 2
          rx = gait * Math.sign(b.hinge)
          if (b.hinge === 2 && q.swing)
            rx -= 1.35 * Math.sin(Math.PI * clamp((t - a.start) / 620, 0, 1))
          by = pivot + (b.y - pivot) * Math.cos(rx) - b.z * Math.sin(rx)
          bz = (b.y - pivot) * Math.sin(rx) + b.z * Math.cos(rx)
        }
        dummy.position.set(
          p.x + size * (b.x * co + bz * si),
          p.y + by * size,
          p.z + size * (bz * co - b.x * si),
        )
        dummy.rotation.set(rx, yaw, rz, 'YXZ')
        dummy.scale.set(size * b.w, size * b.h, size * b.d)
        dummy.updateMatrix()
        crowd.setMatrixAt(count, dummy.matrix)
        crowd.setColorAt(count++, color.set(b.color))
      }
    }
    crowd.count = count
    crowd.instanceMatrix.needsUpdate = true
    if (crowd.instanceColor) crowd.instanceColor.needsUpdate = true
    const tracking = follow && posAt(follow)
    if (tracking?.type && !tip)
      tip =
        format(tracking) +
        ' · ' +
        tracking.health +
        ' HP · Y ' +
        Math.floor(tracking.y)
    $('coords').textContent =
      tip ||
      (centerY === null ? 'Surface' : 'Y ' + mesh.minY + '…' + mesh.maxY) +
        ' · ' +
        num +
        ' mob' +
        (num === 1 ? '' : 's') +
        ' in view'
  }
  function loop(t) {
    requestAnimationFrame(loop)
    if (
      !enabled ||
      !mesh ||
      document.hidden ||
      !w ||
      t - last < 30 ||
      (!dirty && !orbit && actors.size === 0)
    )
      return
    const dt = Math.min(60, t - last)
    last = t
    dirty = false
    if (orbit) angle += dt * 0.00014
    if (follow) {
      const actor = [...actors.values()].find((a) => keyFor(a.to) === follow)
      const p = actor ? sample(actor, t) : posAt(follow)
      if (p) {
        tx = p.x
        tz = p.z
        ty = p.y + 1
        if (eye && actor) {
          const a = actor.to
          lens.aspect = w / h
          lens.position.set(
            tx,
            p.y +
              (a.eyeHeight ??
                (a.kind === 'player' ? 1.62 : a.small ? 0.55 : 1.25)),
            tz,
          )
          lens.rotation.set(
            clamp(lookY - (p.pitch * Math.PI) / 180, -1.55, 1.55),
            Math.PI - (p.yaw * Math.PI) / 180 + lookX,
            0,
            'YXZ',
          )
          if (actor.moving && !reduced.matches) {
            const stride = t * 0.011
            lens.position.y -= Math.abs(Math.sin(stride)) * 0.035
            lens.rotateZ(Math.sin(stride) * 0.009)
          }
          lens.updateProjectionMatrix()
          lens.updateMatrixWorld()
          highlight()
          people(t)
          renderer.clear()
          renderer.render(scene, lens)
          renderer.render(figures, lens)
          return
        }
      }
    }
    if (eye) return
    const width =
      distance *
      (1 + Math.max(0, (w / h) * 0.71 - 1) * clamp((distance - 25) / 55, 0, 1))
    camera.left = -width / 2
    camera.right = width / 2
    camera.top = (width * h) / w / 2
    camera.bottom = -camera.top
    if (side) drawRuler(width / w / Math.cos(pitch))
    camera.position.set(
      tx + 190 * Math.sin(angle) * Math.cos(pitch),
      ty + 190 * Math.sin(pitch),
      tz + 190 * Math.cos(angle) * Math.cos(pitch),
    )
    camera.lookAt(tx, ty, tz)
    camera.updateProjectionMatrix()
    camera.updateMatrixWorld()
    people(t)
    const used = []
    for (const m of markers) {
      const a = m.n && [...actors.values()].find((a) => a.to.label === m.n)
      const p = a ? sample(a, t) : m.p
      let [x, y] = screen(
        { ...p, y: Math.max(p.y, ground(p.x, p.z, p.y) + 1) },
        m.n ? Math.min(5, Math.max(2.25, distance * 0.06)) : 1,
      )
      m.el.hidden = x < 0 || x > w || y < 0 || y > h
      if (m.el.hidden) continue
      if (
        m.n &&
        used.some(([a, b]) => Math.abs(x - a) < 100 && Math.abs(y - b) < 32)
      )
        y -= 33
      if (m.n) used.push([x, y])
      m.el.style.left = x + 'px'
      m.el.style.top = y + 'px'
    }
    renderer.clear()
    renderer.render(scene, camera)
    renderer.clearDepth()
    renderer.render(figures, camera)
  }
  function drawRuler(units) {
    const ruler = $('ruler')
    const step = [1, 2, 5, 10, 20, 50, 100].find((n) => n / units >= 36) ?? 200
    const ticks = []
    const offset = ruler.offsetTop,
      height = ruler.clientHeight
    for (
      let y = Math.ceil(Math.max(-64, ty - camera.top) / step) * step;
      y <= Math.min(319, ty + camera.top);
      y += step
    ) {
      const top = Math.round(h / 2 + (ty - y) / units) - offset
      if (top < 12 || top > height - 12) continue
      ticks.push(`<span style="top:${top}px"><b>Y ${y}</b></span>`)
    }
    const key = ticks.join('')
    if (ruler.dataset.key !== key) {
      ruler.dataset.key = key
      ruler.innerHTML = key
    }
  }
  function resize() {
    w = canvas.clientWidth
    h = canvas.clientHeight
    if (w && h) renderer.setSize(w, h, false)
    dirty = true
  }
  new ResizeObserver(resize).observe(canvas)
  requestAnimationFrame(loop)
  function zoom(f) {
    if (eye) {
      lens.fov = clamp(lens.fov * f, 35, 100)
      dirty = true
      return
    }
    distance = clamp(distance * f, 9, 205)
    if (mesh?.levels && mesh.radius !== caveRadius(distance)) rebuild()
    dirty = true
  }
  canvas.onwheel = (e) => {
    e.preventDefault()
    zoom(Math.exp(clamp(e.deltaY * 0.001, -0.3, 0.3)))
  }
  canvas.ondblclick = () => {
    if (eye) {
      lookX = lookY = 0
      dirty = true
    }
  }
  canvas.oncontextmenu = (e) => e.preventDefault()
  canvas.onpointerdown = (e) => {
    canvas.setPointerCapture(e.pointerId)
    drag = {
      x: e.clientX,
      y: e.clientY,
      pan: !eye && (e.shiftKey || e.button === 2 || $('pan').checked),
    }
    orbit = false
    syncButtons()
    if (drag.pan) focus('')
  }
  canvas.onpointermove = (e) => {
    hover = { x: e.offsetX, y: e.offsetY }
    dirty = true
    if (!drag) return
    const dx = e.clientX - drag.x,
      dy = e.clientY - drag.y
    drag.x = e.clientX
    drag.y = e.clientY
    if (eye) {
      lookX -= dx * 0.006
      lookY = clamp(lookY - dy * 0.006, -1.55, 1.55)
      return
    }
    if (drag.pan) {
      const u = (camera.right - camera.left) / w
      if (side) {
        tx -= dx * u * Math.cos(angle)
        tz += dx * u * Math.sin(angle)
        ty = clamp(ty + (dy * u) / Math.cos(pitch), -64, 319)
        syncDepth(Math.round(ty))
        return
      }
      tx -=
        u * (dx * Math.cos(angle) + (dy * Math.sin(angle)) / Math.sin(pitch))
      tz -=
        u * (-dx * Math.sin(angle) + (dy * Math.cos(angle)) / Math.sin(pitch))
    } else {
      angle -= dx * 0.009
      pitch = clamp(
        pitch + dy * 0.007,
        centerY === null ? 0.24 : 0.08,
        side ? 1.15 : 1.48,
      )
    }
  }
  canvas.onpointerleave = () => {
    hover = null
    dirty = true
  }
  canvas.onlostpointercapture = () => {
    if (drag?.pan && side && Math.round(ty) !== centerY) layer(Math.round(ty))
    if (drag?.pan) load()
    drag = null
  }
  canvas.parentElement.addEventListener('keydown', (e) => {
    if (e.key === 'Escape' && eye && !document.fullscreenElement) {
      $('pov').click()
      $('pov').focus()
    }
  })
  $('orbit').onclick = () => {
    orbit = !orbit
    syncButtons()
  }
  $('follow').onchange = () => {
    focus($('follow').value)
    $('follow').blur()
  }
  $('canopy').onchange = rebuild
  $('side').onclick = () => {
    side = !side
    pitch = side ? 0.2 : 0.56
    if (side) distance = Math.max(96, distance)
    controls()
    if (mesh?.radius !== caveRadius(distance)) rebuild()
    dirty = true
  }
  for (const id of ['enemies', 'wild']) $(id).onchange = () => (dirty = true)
  return {
    update,
    layer,
    watch,
    level: () => centerY,
    caves() {
      if (centerY !== null) return
      const p = posAt(follow)
      layer(p ? clamp(Math.floor(p.y), -64, 319) : Number($('depth').value))
    },
    focus,
    zoom,
    home,
    decorate,
    enable(value, s, center, y) {
      enabled = value
      seq++
      sceneKey = ''
      stamp = ''
      delete $('markers').dataset.render
      $('markers').replaceChildren()
      if (!enabled) {
        if (eye) switchEye(false)
        if (side) {
          side = false
          pitch = 0.56
        }
        controls()
        return
      }
      tile = mesh = null
      centerY = y
      layer(y)
      resize()
      update(s, center)
    },
  }
}
