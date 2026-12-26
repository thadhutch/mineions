import * as T from './three.module.min.js'
import { parts } from './models.js'
import { buildVolume, caveRadius } from './mesh.js'
import { size as N, stride } from './blocks.js'

const $ = (id) => document.getElementById(id)
const clamp = (x, a, b) => Math.max(a, Math.min(x, b))

const names = ['Alder', 'Willow']
const format = (a) => a.label || a.type.replaceAll('_', ' ').toLowerCase()
export function createViewer() {
  const canvas = $('world3d'),
    renderer = new T.WebGLRenderer({ canvas, antialias: true, alpha: true })
  renderer.setPixelRatio(Math.min(2, devicePixelRatio))
  const scene = new T.Scene(),
    camera = new T.OrthographicCamera(-50, 50, 50, -50, 0.1, 700)
  // Project actors in a separate pass so trees and foreground walls don't obscure them.
  const figures = new T.Scene()
  renderer.autoClear = false
  const world = new T.Group()
  scene.add(world)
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
  const lineMat = new T.LineBasicMaterial({ color: 0xffd780 })
  const trails = new T.LineSegments(new T.BufferGeometry(), lineMat)
  scene.add(trails)
  let tile,
    mesh,
    frame,
    seq = 0,
    enabled = false,
    centerY = null,
    section = null,
    side = false,
    savedDistance,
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
    mesh = buildVolume(
      tile,
      centerY,
      frame.edits,
      $('canopy').checked === false,
      section,
      caveRadius(distance),
    )
    world.position.set(tile.left, 0, tile.top)
    const geometry = new T.BufferGeometry()
    geometry.setAttribute('position', new T.Float32BufferAttribute(mesh.pos, 3))
    geometry.setAttribute('color', new T.Float32BufferAttribute(mesh.rgb, 3))
    geometry.setIndex(mesh.indices)
    world.add(new T.Mesh(geometry, material))
    for (const [x, y, z] of mesh.torches) {
      const light = new T.Sprite(halo)
      light.position.set(x + 0.5, y + 1, z + 0.5)
      light.scale.set(8, 8, 1)
      world.add(light)
      const head = new T.Mesh(box, torch)
      head.position.set(x + 0.5, y + 0.65, z + 0.5)
      head.scale.set(0.24, 1, 0.24)
      world.add(head)
    }
    const grid = new T.GridHelper(N, 20, 0xb1dacf, 0x8aabb3)
    grid.material.transparent = true
    grid.material.opacity = 0.15
    grid.position.set(N / 2, mesh.low - 0.5, N / 2)
    grid.visible = !section
    world.add(grid)
    if (!follow && !section && !(side && drag?.pan))
      ty = centerY === null ? mesh.mid - 3 : centerY
    if (pendingFocus) {
      pendingFocus = false
      aim()
    }
    notify(
      !mesh.count
        ? centerY === null
          ? 'No saved terrain here'
          : section
            ? 'Empty section · try a nearby coordinate'
            : 'No open floors here · try another Y level'
        : '',
    )
    decorate()
    dirty = true
  }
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
  function level() {
    return section ? clamp(Math.floor(ty), -64, 319) : centerY
  }
  function inPlane(p) {
    return Math.floor(p[section.axis]) === section.at
  }
  function controls() {
    const input = $('depth')
    const axis = section?.axis.toUpperCase() ?? 'Y'
    $('axisName').textContent = axis
    $('axis').hidden = !section
    $('side').hidden = !!section
    $('side').setAttribute('aria-pressed', side)
    $('ruler').hidden = !section && !side
    $('section').title = section
      ? 'Return to the cave floor at this height'
      : 'See a vertical cross-section. Drag to pan up and down.'
    $('axis').textContent = '↻ ' + (axis === 'X' ? 'Z' : 'X')
    $('section').setAttribute('aria-pressed', !!section)
    $('orbit').hidden = !!section
    input.min = section ? -29999984 : -64
    input.max = section ? 29999984 : 319
    input.setAttribute(
      'aria-label',
      section ? axis + ' coordinate' : 'Center Y level',
    )
    if (centerY !== null) input.value = section?.at ?? centerY
  }
  function turn(axis) {
    orbit = false
    syncButtons()
    if (!section) {
      savedDistance = distance
      distance = follow ? 30 : Math.min(distance, 64)
    }
    section = { axis, at: Math.floor(axis === 'x' ? tx : tz) }
    controls()
    rebuild()
  }
  function leaveSection() {
    if (!section) return
    section = null
    distance = savedDistance
    controls()
  }
  function layer(y) {
    leaveSection()
    if (y === null && (side || pitch < 0.24)) {
      side = false
      pitch = 0.56
    }
    centerY = y === null ? null : clamp(y, -64, 319)
    $('surface').setAttribute('aria-pressed', centerY === null)
    $('caves').setAttribute('aria-pressed', centerY !== null)
    $('slice').hidden = centerY === null
    controls()
    canvas.classList.toggle('underground', centerY !== null)
    rebuild()
  }
  function aim() {
    if (!tile || !mesh) return
    const p = posAt(follow)
    if (!p) return
    ty = p.y + 1
    if (section) {
      if (!inPlane(p)) {
        section.at = Math.floor(p[section.axis])
        controls()
        rebuild()
      }
      return
    }
    const i = (Math.floor(p.z) - tile.top) * N + Math.floor(p.x) - tile.left
    const under = mesh.surfaces[i] > p.y + 1.5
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
  function focus(n) {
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
      if (!side || section) distance = 23
      pendingFocus = true
      load()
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
      if (p) {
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
          if (
            section
              ? !inPlane(p)
              : Math.abs(p.y - ground(p.x, p.z, p.y) - 1) > 3
          ) {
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
    trails.visible = points.length > 0
    const tags = []
    function add(p, text, cls, n) {
      if (
        !p ||
        (p.world && p.world !== frame.world) ||
        (section ? !inPlane(p) : ground(p.x, p.z, p.y) === -1000)
      )
        return
      const y = section ? p.y : ground(p.x, p.z, p.y) + 1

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
            (!section && p.y < ground(p.x, p.z, p.y) - 2 ? ' ↓' : ''),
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
      const floor = ground(p.x, p.z, p.y)
      if (
        keyFor(q) !== follow &&
        (section ? !inPlane(p) : floor === -1000 || p.y < floor - 1.4)
      )
        continue
      const size = section
        ? q.small
          ? 0.58
          : 1
        : (q.small ? 0.58 : 1) * clamp(distance / 29, 1, 2.25)
      const [x, y] = screen(p, size)
      if (x < -30 || x > w + 30 || y < -30 || y > h + 30) continue
      if (q.kind !== 'player') num++
      if (hover) {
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
      (section
        ? 'Y ' + Math.floor(ty) + ' · Drag to pan'
        : centerY === null
          ? 'Surface'
          : 'Y ' + mesh.minY + '…' + mesh.maxY) +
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
      }
    }
    const width =
      distance *
      (1 + Math.max(0, (w / h) * 0.71 - 1) * clamp((distance - 25) / 55, 0, 1))
    camera.left = -width / 2
    camera.right = width / 2
    camera.top = (width * h) / w / 2
    camera.bottom = -camera.top
    if (side && !section) drawRuler(width / w / Math.cos(pitch))
    if (section) {
      camera.position.set(
        tx + (section.axis === 'x' ? 190 : 0),
        ty,
        tz + (section.axis === 'z' ? 190 : 0),
      )
      drawRuler(width / w)
    } else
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
        section ? p : { ...p, y: Math.max(p.y, ground(p.x, p.z, p.y) + 1) },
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
    distance = clamp(distance * f, 9, 205)
    if (mesh?.levels && mesh.radius !== caveRadius(distance)) rebuild()
    dirty = true
  }
  canvas.onwheel = (e) => {
    e.preventDefault()
    zoom(Math.exp(clamp(e.deltaY * 0.001, -0.3, 0.3)))
  }
  canvas.oncontextmenu = (e) => e.preventDefault()
  canvas.onpointerdown = (e) => {
    canvas.setPointerCapture(e.pointerId)
    drag = {
      x: e.clientX,
      y: e.clientY,
      pan: !!section || e.shiftKey || e.button === 2 || $('pan').checked,
    }
    orbit = false
    syncButtons()
    if (drag.pan && !section) focus('')
  }
  canvas.onpointermove = (e) => {
    hover = { x: e.offsetX, y: e.offsetY }
    dirty = true
    if (!drag) return
    const dx = e.clientX - drag.x,
      dy = e.clientY - drag.y
    drag.x = e.clientX
    drag.y = e.clientY
    if (drag.pan) {
      const u = (camera.right - camera.left) / w
      if (section) {
        if (follow) focus('')
        ty = clamp(ty + dy * u, -64, 319)
        if (section.axis === 'z') tx -= dx * u
        else tz += dx * u
        return
      }
      if (side) {
        tx -= dx * u * Math.cos(angle)
        tz += dx * u * Math.sin(angle)
        ty = clamp(ty + (dy * u) / Math.cos(pitch), -64, 319)
        $('depth').value = Math.round(ty)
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
    if (drag?.pan && side && !section && Math.round(ty) !== centerY)
      layer(Math.round(ty))
    if (drag?.pan) load()
    drag = null
  }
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
  $('section').onclick = () => (section ? layer(level()) : turn('z'))
  $('axis').onclick = () => turn(section.axis === 'x' ? 'z' : 'x')
  for (const id of ['enemies', 'wild']) $(id).onchange = () => (dirty = true)
  return {
    update,
    layer,
    level,
    caves() {
      if (centerY !== null) return
      const p = posAt(follow)
      layer(p ? clamp(Math.floor(p.y), -64, 319) : Number($('depth').value))
    },
    sectionAt(value) {
      if (!section) return false
      focus('')
      section.at = clamp(value, -29999984, 29999984)
      if (section.axis === 'x') tx = section.at + 0.5
      else tz = section.at + 0.5
      controls()
      rebuild()
      load()
      return true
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
        leaveSection()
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
