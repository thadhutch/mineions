const $ = (id) => document.getElementById(id),
  names = ['Alder', 'Willow']
const cube =
  '<svg width="29" height="31" viewBox="0 0 30 32"><path fill="#8fc06a" d="M1 8 15 1 29 8 15 15Z"/><path fill="#428653" d="M1 8 15 15V31L1 24Z"/><path fill="#225b44" d="M29 8 15 15V31L29 24Z"/><path fill="#cee892" d="m9 8 6-3 6 3-6 3Z"/><path stroke="#fff" stroke-width="2" d="M5 15v4m5-1v4m10-4v4m5-7v4"/></svg>'
function face(i, mini = false) {
  let colors = i
    ? [
        '#533128',
        '#a24b2d',
        '#ce6b37',
        '#f4b780',
        '#fff7d8',
        '#316850',
        '#e38e67',
        '#ed9650',
      ]
    : [
        '#2d2528',
        '#57372c',
        '#82543b',
        '#e1a573',
        '#ffefd0',
        '#37516b',
        '#ab6849',
        '#b57e50',
      ]
  let pixels = i
    ? [
        '1112221111',
        '1227272221',
        '1222122211',
        '1223332210',
        '1133333211',
        '1435335341',
        '1233663321',
        '1233333321',
        '1123333211',
        '1205555021',
      ]
    : [
        '0111211110',
        '1222127211',
        '1122211221',
        '0123333210',
        '0133333310',
        '0454334540',
        '0333663330',
        '0133333310',
        '0011661100',
        '0001111000',
      ]
  return (
    '<svg class="face ' +
    (mini ? 'mini' : '') +
    '" viewBox="0 0 10 10" shape-rendering="crispEdges">' +
    pixels
      .map((r, y) =>
        [...r]
          .map(
            (a, x) =>
              '<rect x="' +
              x +
              '" y="' +
              y +
              '" width="1" height="1" fill="' +
              colors[a] +
              '"/>',
          )
          .join(''),
      )
      .join('') +
    '</svg>'
  )
}
function sprite(id, extra = '') {
  if (!/^[A-Z0-9_]{1,80}$/i.test(id)) return ''
  return (
    '<img class="sprite ' +
    extra +
    '" alt="" draggable="false" src="/icons/' +
    id.toLowerCase() +
    '.png">'
  )
}
function vitals(b) {
  return (
    '<div class="vitals"><span class="sr">Health </span>' +
    sprite('hud_heart') +
    (b.health == null ? '–' : Math.round(b.health * 10) / 10) +
    '/20 <span class="sr">Hunger </span>' +
    sprite('hud_food') +
    (b.food ?? '–') +
    '/20</div>'
  )
}

const equipmentSlots = [
  ['HAND', 'Main hand', 'sword'],
  ['OFF_HAND', 'Off hand', 'shield'],
  ['HEAD', 'Head', 'helmet'],
  ['CHEST', 'Chest', 'chestplate'],
  ['LEGS', 'Legs', 'leggings'],
  ['FEET', 'Feet', 'boots'],
]
function slot(id, count, place = '', placeholder = '', active = false) {
  const name = id ? human(id).replace(/\b\w/g, (c) => c.toUpperCase()) : 'Empty'
  const title =
    (place ? place + ' · ' : active ? 'Held · ' : '') +
    name +
    (count > 1 ? ' × ' + count : '')
  return (
    '<button class="slot' +
    (active ? ' held' : '') +
    (!id ? ' vacant' : '') +
    '" type="button" aria-label="' +
    esc(title) +
    '" title="' +
    esc(title) +
    '">' +
    sprite(id || 'empty_' + placeholder) +
    '<span class="fallback">' +
    esc(id ? name : place) +
    '</span>' +
    (count > 1
      ? '<strong><img class="stackCount" src="/icons/hud_count_' +
        Number(count) +
        '.png" alt="' +
        Number(count) +
        '"></strong>'
      : '') +
    '</button>'
  )
}
function pack(b, i) {
  const gear = b.equipment ?? {}
  const inv = Object.entries(b.inventory ?? {}).filter(
    ([, v]) => Number.isInteger(v) && v > 0,
  )
  const priority = (id) =>
    id === gear.HAND ? 0 : /_(SWORD|AXE|PICKAXE|SHOVEL|HOE)$/.test(id) ? 1 : 2
  inv.sort(([a], [b]) => priority(a) - priority(b) || a.localeCompare(b))
  const total = inv.reduce((sum, [, n]) => sum + n, 0)
  const bag = inv
    .map(([id, n]) => slot(id, n, '', '', id === gear.HAND))
    .join('')
  const equipment = equipmentSlots
    .map(([key, label, empty]) =>
      slot(gear[key] ?? gear[key.replace('_', '')], 1, label, empty),
    )
    .join('')
  return (
    '<div class="bagHead"><b>Inventory</b><small>' +
    total +
    ' item' +
    (total === 1 ? '' : 's') +
    '</small></div>' +
    (bag
      ? '<div class="slots bag">' +
        bag +
        (inv.length > 6
          ? '<button type="button" class="more" data-show="' +
            i +
            '" aria-label="Show all items">+' +
            (inv.length - 5) +
            '</button>'
          : '') +
        '</div>'
      : '<div class="emptyBag">' +
        (b.inventory ? 'Empty pack' : 'Waiting for inventory') +
        '</div>') +
    '<div class="loadout"><div class="bagHead"><b>Equipped</b><small>Hands & armor</small></div>' +
    '<div class="slots">' +
    equipment +
    '</div></div><div class="itemHint" aria-live="polite"></div>'
  )
}
const updateHTML = (node, html) => {
  if (node._markup === html) return
  node.innerHTML = html
  node._markup = html
}
// Retain text on machines without a client installation or a matching model.
document.addEventListener(
  'error',
  (e) => {
    if (e.target.classList?.contains('stackCount')) {
      e.target.replaceWith(e.target.alt)
      return
    }
    if (!e.target.classList?.contains('sprite')) return
    e.target.hidden = true
    e.target.closest('.slot')?.classList.add('missing')
  },
  true,
)
function scene(i) {
  let ctx = $('scene' + i).getContext('2d'),
    seed = 92,
    random = () => (seed = (seed * 16807) % 2147483647) / 2147483647,
    r = (x, y, w, h, c) => {
      ctx.fillStyle = c
      ctx.fillRect(Math.floor(x), Math.floor(y), w, h)
    }
  let pal = i
    ? [
        '#f1a46e',
        '#ffc47c',
        '#ffda91',
        '#ca8154',
        '#97604a',
        '#535338',
        '#303e30',
      ]
    : [
        '#293755',
        '#425679',
        '#8090a1',
        '#546582',
        '#3e5064',
        '#263b4d',
        '#172935',
      ]
  for (let k = 0; k < 3; k++) r(0, k * 14, 180, 18, pal[k])
  if (!i)
    for (let k = 0; k < 38; k++)
      r(random() * 180, random() * 25, 1, 1, '#fffde4')
  r(116, 13, 15, 15, i ? '#fff0ac' : '#ebf3db')
  if (!i) r(121, 10, 13, 14, pal[0])
  for (let k = 0; k < 12; k++)
    r(
      random() * 180,
      random() * 23 + 10,
      random() * 23 + 4,
      2,
      i ? '#ffe8ac85' : '#b8ced841',
    )
  for (let layer = 0; layer < 4; layer++) {
    for (let x = 0; x < 180; x += 2) {
      let y =
        Math.floor(
          (32 +
            layer * 10 +
            Math.sin(x * 0.051 + layer * 4) * 7 +
            Math.cos(x * 0.144 + layer) * 3 +
            random() * 2) /
            2,
        ) * 2
      r(x, y, 2, 80, pal[layer + 3])
      if (layer > 0 && random() < 0.17) {
        let a = 4 + random() * 9
        r(x, y - a, 2, a + 1, pal[layer + 3])
        for (let k = 0; k < 4; k++)
          r(x - k, y - a + 2 * k - 4, 2 * k + 2, 3, pal[layer + 3])
      }
    }
  }
  if (!i) {
    for (let j = 0; j < 2; j++) {
      let x = 83 + j * 47
      r(x, 39, 5, 34, '#483937')
      r(x, 39, 2, 34, '#806250')
    }
    r(80, 38, 59, 6, '#674c3a')
    r(80, 38, 59, 2, '#997751')
    r(104, 44, 1, 6, '#191920')
    r(101, 49, 7, 8, '#bc6a30')
    r(102, 50, 5, 5, '#ffdd71')
    for (let j = 0; j < 15; j++) {
      let x = 145 + random() * 33,
        y = 44 + random() * 25
      r(x, y, 5, 4, '#56606a')
      r(x, y, 2, 2, '#dc996a')
    }
  } else {
    for (let x of [72, 153, 166]) {
      r(x, 6, 5, 68, '#eee3b9')
      for (let j = 0; j < 10; j++) r(x + random() * 3, j * 7, 3, 2, '#493e35')
      for (let j = 0; j < 23; j++)
        r(
          x - 15 + random() * 24,
          random() * 18,
          9,
          8,
          ['#813d2d', '#ac4a2c', '#d76632', '#ed8938'][j % 4],
        )
    }
    for (let j = 0; j < 25; j++)
      r(random() * 180, 61 + random() * 10, 2, 2, j % 2 ? '#e5ae56' : '#7a983d')
  }
}

let viewer,
  three = false,
  starting = false
let state,
  tile,
  slice = null,
  selected = '',
  mode = 'All',
  paused = false,
  previous = '',
  drag = null,
  zoom = 1
let center,
  requestId = 0,
  loadedFor = '',
  timer
const esc = (s) =>
  String(s ?? '').replace(
    /[&<>"']/g,
    (c) =>
      ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[
        c
      ],
  )
const human = (s) =>
  String(s ?? '')
    .toLowerCase()
    .replaceAll('_', ' ')
const xyz = (p) => (p ? [p.x, p.y, p.z].join(', ') : 'Unknown')
const time = (t) =>
  new Date(t).toLocaleTimeString([], {
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  })
const death = (b) => {
  if (!b.death) return null
  const [world, x, y, z] = b.death.split(' ')
  return { world, x: +x, y: +y, z: +z }
}
const clock = (t) =>
  [Math.floor((t / 1000 + 6) % 24), Math.floor((t % 1000) * 0.06)]
    .map((n) => String(n).padStart(2, '0'))
    .join(':')
function task(s) {
  const verb = {
    mine: 'Upgrade survival gear',
    diamond: 'Gather diamonds',
    bench: 'Find a workbench',
    surface: 'Reach the surface',
    food: 'Get a meal',
    visit: 'Visit a landmark',
    share: 'Share',
    drop_item: 'Drop',
    wood: 'Gather wood',
    iron: 'Gather raw iron',
    stone: 'Gather cobblestone',
    coal: 'Gather coal',
  }[s.action] || human(s.action).replace(/^./, (c) => c.toUpperCase())
  if (s.recipe) return 'Craft ' + human(s.recipe)
  if (s.item) return [verb, s.count, human(s.item)].filter(Boolean).join(' ')
  if (s.count) return verb + ' × ' + s.count
  return [verb, human(s.material), s.direction, s.vertical, s.position?.join(', ')]
    .filter(Boolean).join(' ')
}
function stationDetails(b) {
  return Object.entries(b.stations || {}).map(([kind, f]) => {
    const item = (slot) => slot ? slot.count + ' ' + human(slot.item) : ''
    const label = kind === 'kitchen' ? 'Kitchen' : 'Furnace'
    const parts = [label, f.position?.join(', '), human(f.state)]
    if (f.input) parts.push('In: ' + item(f.input))
    if (f.output) parts.push('Ready: ' + item(f.output))
    if (f.fuel) parts.push('Fuel: ' + item(f.fuel))
    if (f.burnTicks > 0) parts.push(Math.ceil(f.burnTicks / 20) + 's of heat')
    return '<p>' + esc(parts.filter(Boolean).join(' · ')) + '</p>'
  }).join('')
}
function goal(b, online = b.online) {
  const step = (online && b.nightShift?.steps?.[0]) || b.steps[0],
    inv = b.inventory || {}
  let amount, target, label
  if (step?.action === 'smelt' || step?.action === 'cook') {
    const station = b.stations?.[step.action === 'cook' ? 'kitchen' : 'smith']
    const matching = station?.input?.item === step.item
    if (online && station?.output && !station.input) {
      const { item, count } = station.output
      return '<div class="goal"><b>' + sprite(item) + esc(human(item)) +
        '</b><small>' + count + ' ready to collect</small></div>'
    }
    if (online && matching && station?.input && step.count > 0) {
      const ready = Math.min(step.count, station.output?.count || 0)
      const percent = Math.max(0, Math.min(100, station.progressPercent || 0))
      const completed = Math.min(100, Math.floor((100 * ready + percent) / step.count))
      return '<div class="goal"><b>' + sprite(step.item.toLowerCase()) + esc(human(step.item)) +
        '</b><small>' + ready + ' / ' + step.count + ' ready</small></div>' +
        '<progress class="batch" max="100" value="' + completed + '">' + completed + '%</progress>'
    }
    return '<div class="goal"><b>' + esc(task(step)) + '</b><small>Queued</small></div>'
  }
  if (['iron', 'wood', 'stone', 'coal', 'diamond'].includes(step?.action)) {
    label =
      step.action === 'diamond' ? 'Diamonds'
      : step.action === 'iron'
        ? 'Raw iron'
        : step.action === 'wood'
          ? 'Logs'
          : step.action === 'stone'
            ? 'Cobblestone'
            : 'Coal'
    target = step.count
    const re = {
      diamond: /^DIAMOND$/,
      iron: /^RAW_IRON$/,
      wood: /_LOG$/,
      stone: /^COBBLE(STONE|D_DEEPSLATE)$/,
      coal: /^COAL$/,
    }[step.action]
    amount = Object.entries(inv).reduce(
      (sum, [k, v]) => sum + (re.test(k) ? v : 0),
      0,
    )
  } else if (!step || step.action === 'mine') {
    if (online && b.progression?.next) {
      const next = b.progression.next
      const title = next === 'ENCHANT_OR_SMITH' ? 'Enchant or smith' : human(next)
      const icon = next === 'ENCHANT_OR_SMITH' ? 'enchanting_table' : next
      return '<div class="goal"><b>' + sprite(icon) + esc(title) +
        '</b><small>Next upgrade</small></div>'
    }
    label = 'Iron armor'
    target = 4
    amount = Object.values(b.equipment ?? {}).filter((x) =>
      /^(IRON|DIAMOND|NETHERITE)_(HELMET|LEGGINGS|BOOTS|CHESTPLATE)$/.test(x),
    ).length
  } else
    return (
      '<div class="goal"><b>' +
      esc(task(step)) +
      '</b><small>Next step</small></div>'
    )
  if (b.inventory == null)
    return '<div class="goal">No inventory snapshot yet</div>'
  return (
    '<div class="goal"><b>' +
    sprite(
      {
        Diamonds: 'diamond',
        'Raw iron': 'raw_iron',
        Logs: 'spruce_log',
        Cobblestone: 'cobblestone',
        Coal: 'coal',
        'Iron armor': 'iron_chestplate',
      }[label],
    ) +
    label +
    '</b><small>' +
    amount +
    ' / ' +
    target +
    '</small></div><div class="track">' +
    Array.from(
      { length: target },
      (_, j) => '<i class="' + (j < amount ? 'full' : '') + '"></i>',
    ).join('') +
    '</div>'
  )
}
function cards() {
  for (const [i, n] of names.entries()) {
    const b = state.bots[n],
      online = state.connected && b.online
    const summary = online
      ? b.progress.split(' logs=')[0]
      : b.steps.length
        ? 'Queued · ' + task(b.steps[0])
        : 'Last saved · ' + b.job
    const details =
      '<p><b>' +
      esc(b.goal) +
      '</b></p>' +
      (online && b.nightShift
        ? '<p>Night shift · ' + esc(b.nightShift.steps.map(task).join(' → ') || b.nightShift.lastResult || 'On watch') +
          '</p><b>After sunrise</b>'
        : '') +
      '<ol>' +
      b.steps.map((s) => '<li>' + esc(task(s)) + '</li>').join('') +
      '</ol>' +
      (b.blocked ? '<p class="blocked">' + esc(b.blocked) + '</p>' : '') +
      (b.lastResult ? '<p>' + esc(b.lastResult) + '</p>' : '') +
      (online && b.pack ? '<p>Pack · ' + esc(b.pack.freeSlots) + ' free slots' +
        (b.pack.lastCleanup ? ' · Last cleanup · ' + esc(b.pack.lastCleanup) : '') + '</p>' : '') +
      (online ? '<p>' + esc(b.progress) + '</p>' + stationDetails(b) : '') +
      (b.death ? '<p>Last death · ' + esc(b.death) + '</p>' : '')
    const watch = $('watch' + i)
    watch.disabled = !online || !state.actors?.some((a) => a.label === n)
    watch.title = watch.disabled
      ? n + ' is offline'
      : 'Watch ' + n + ' in first person'
    $('loc' + i).textContent = xyz(b.pos)
    $('status' + i).innerHTML =
      '<i class="dot ' +
      (online ? 'on' : '') +
      '"></i>' +
      (online
        ? b.activity === 'defense' ? 'Defending'
          : b.thinking ? 'Thinking'
          : b.nightShift ? 'Night shift'
          : b.activity === 'blocked' || (!b.activity && b.blocked)
            ? 'Blocked'
            : 'Online'
        : 'Offline')
    updateHTML(
      $('info' + i),
      '<div class="row"><h2>' +
        n +
        '</h2>' +
        vitals(b) +
        '</div><p class="summary" title="' +
        esc(summary) +
        '">' +
        esc(summary) +
        '</p>' +
        goal(b, online),
    )
    updateHTML($('pack' + i), pack(b, i))
    updateHTML($('d' + i), details)
    $('sheet' + i).classList.toggle('selected', selected === n)
  }
}
function journal() {
  if (!state) return
  const list = (paused || state.events).filter(
    (e) =>
      (mode === 'All' || e.kind === mode) && (!selected || selected === e.name),
  )
  const key = JSON.stringify(list)
  if (previous === key) return
  previous = key
  const el = $('feed'),
    before = el.scrollHeight,
    scroll = el.scrollTop
  el.innerHTML =
    list
      .map((e) => {
        const chat = e.kind === 'Chat',
          i = +(e.name === 'Willow')
        const item =
          !chat &&
          e.text.match(
            /^(?:harvested |crafted |crafting: Crafted [0-9]+ )([A-Z_ ]+)$/,
          )?.[1]
        return (
          '<div class="entry ' +
          (chat ? '' : item ? 'log itemEvent ' : 'log ') +
          (i ? 'w ' : '') +
          (e.kind === 'Opus' ? 'opus' : '') +
          '">' +
          (chat
            ? face(i, true)
            : item
              ? sprite(item.replaceAll(' ', '_'))
              : '') +
          '<div><b>' +
          esc(e.name) +
          '</b>' +
          (chat ? '<br>' : e.kind === 'Opus' ? ' · Opus ' : ' · ') +
          esc(e.text) +
          '</div>' +
          '<time title="' +
          esc(new Date(e.at).toLocaleString()) +
          '">' +
          time(e.at) +
          '</time></div>'
        )
      })
      .join('') ||
    '<div class="empty">No matching events in recent history.</div>'
  el.scrollTop = scroll > 5 ? Math.max(0, scroll + el.scrollHeight - before) : 0
}
function select(name, focus = true) {
  selected = name
  $('who').value = name
  $('feed').scrollTop = 0
  cards()
  journal()
  if (three) {
    viewer.focus(name)
    return
  }
  const p = state.bots[name]?.pos
  if (focus && p?.world === state.world) {
    center = { x: p.x, z: p.z }
    if (slice !== null) {
      slice = p.y
      syncDepth(slice)
    }
    loadMap()
  }
  paint()
}
function home() {
  const p = state.home || state.camp || { x: 0, z: 0 }
  const group = [
    p,
    ...names
      .map((n) => state.bots[n].pos)
      .filter(
        (q) =>
          q?.world === state.world && Math.hypot(q.x - p.x, q.z - p.z) < 55,
      ),
  ]
  const mid = (key) =>
    Math.round(group.reduce((a, b) => a + b[key], 0) / group.length)
  center = { x: mid('x'), z: mid('z') }
  zoom = 1
  if (three) {
    viewer.home(center)
    return
  }
  loadMap()
  paint()
}
function setLayer(y) {
  if (three) {
    viewer.focus('')
    viewer.layer(y)
    return
  }
  slice = y
  $('surface').setAttribute('aria-pressed', y === null)
  $('caves').setAttribute('aria-pressed', y !== null)
  $('caveControls').hidden = y === null
  if (y !== null) syncDepth(y)
  loadMap()
}
async function loadMap(force = false) {
  if (three) return
  const key = [Math.round(center.x), Math.round(center.z), slice].join('/')
  if (!force && loadedFor === key) return
  const id = ++requestId
  try {
    const q = new URLSearchParams({
      x: Math.round(center.x),
      z: Math.round(center.z),
    })
    if (slice !== null) q.set('y', slice)
    const response = await fetch('/terrain?' + q)
    if (!response.ok) throw Error()
    const data = await response.json()
    if (id !== requestId) return
    loadedFor = key
    tile = data
    const bytes = atob(tile.pixels),
      img = document.createElement('canvas')
    img.width = img.height = tile.size
    const ctx = img.getContext('2d'),
      s = tile.size
    for (let j = 0; j < s * s; j++) {
      const x = j % s,
        z = Math.floor(j / s),
        kind = bytes.charCodeAt(j * 2),
        h = bytes.charCodeAt(j * 2 + 1)
      const slope =
        z && x
          ? (h - bytes.charCodeAt(2 * (j - s) + 1)) * 0.6 +
            (h - bytes.charCodeAt(2 * (j - 1) + 1)) * 0.4
          : 0
      const noise =
        ((x + tile.left) * 919 + (z + tile.top) * 541 + x * z * 97) % 17
      const light =
        kind === 0
          ? 0
          : Math.min(33, Math.max(-37, slope * 10)) + (noise - 8) * 0.85
      const hex = tile.colors[kind]
      const channels = [1, 3, 5].map((k) =>
        Math.round(parseInt(hex.slice(k, k + 2), 16) + light),
      )
      ctx.fillStyle = 'rgb(' + channels.join(',') + ')'
      ctx.fillRect(x, z, 1, 1)
    }
    tile.img = img
    $('warning').hidden = tile.loaded > 0
    $('warning').textContent = 'No saved terrain here'
    $('mapTime').textContent = 'Read at ' + time(tile.at)
    paint()
  } catch {
    if (id !== requestId) return
    $('warning').hidden = false
    $('warning').textContent = 'Terrain unavailable'
  }
}
function scale() {
  return ($('map').clientWidth * zoom) / 128
}
function paint() {
  if (three) {
    viewer.decorate()
    return
  }
  if (!tile || !state) return
  const c = $('map'),
    w = (c.width = c.clientWidth),
    h = (c.height = c.clientHeight),
    ctx = c.getContext('2d'),
    k = scale()
  const px = (p) => Math.round(w / 2 + (p.x - center.x) * k),
    pz = (p) => Math.round(h / 2 + (p.z - center.z) * k)
  ctx.imageSmoothingEnabled = false
  ctx.drawImage(
    tile.img,
    px({ x: tile.left }),
    pz({ z: tile.top }),
    Math.ceil(tile.size * k),
    Math.ceil(tile.size * k),
  )
  if ($('trails').checked)
    for (const [i, n] of names.entries()) {
      const list = state.trails[n]
      ctx.strokeStyle = i ? '#ffc174' : '#fcf7d6'
      ctx.lineWidth = 2.5
      ctx.setLineDash([4, 4])
      ctx.beginPath()
      let last
      for (const p of list) {
        if (slice !== null && Math.abs(slice - p.y) > 3) {
          last = null
          continue
        }
        if (
          !last ||
          p.at - last.at > 60000 ||
          Math.hypot(p.x - last.x, p.z - last.z) > 12
        )
          ctx.moveTo(px(p), pz(p))
        else ctx.lineTo(px(p), pz(p))
        last = p
      }
      ctx.stroke()
    }
  const markers = []
  function pin(p, text, cls = '', name = '') {
    if (!p || p.world !== state.world) return
    const x = px(p),
      y = pz(p)
    if (x < 0 || y < 0 || x > w || y > h) return
    const elem = name ? 'button' : 'span'
    markers.push(
      '<' +
        elem +
        ' class="pin ' +
        cls +
        '" data-name="' +
        name +
        '" title="' +
        esc((name || 'Marker') + ' · ' + xyz(p)) +
        '" aria-pressed="' +
        (name !== '' && selected === name) +
        '" style="left:' +
        x +
        'px;top:' +
        y +
        'px">' +
        text +
        '</' +
        elem +
        '>',
    )
  }
  if ($('bases').checked) {
    pin(state.camp, '⚑ Camp', 'place')
    pin(state.home, '⌂ Home', 'place')
  }
  if ($('deaths').checked)
    for (const n of names) pin(death(state.bots[n]), '✝ ' + n, 'place lost')
  pin(state.player, 'You', 'place')
  for (const [i, n] of names.entries()) {
    const b = state.bots[n],
      p = b.pos
    if (!p) continue
    const other = state.bots[names[1 - i]].pos
    const near =
      other &&
      Math.abs(px(p) - px(other)) < 103 &&
      Math.abs(pz(p) - pz(other)) < 48
    const below =
      pz(p) < 55 || (near && (pz(p) > pz(other) || (pz(p) === pz(other) && i)))
    pin(
      p,
      face(i, true) + n + (slice === null ? '' : ' · ' + p.y),
      below ? 'below' : '',
      n,
    )
  }
  const html = markers.join('')
  if ($('markers').dataset.render !== html) {
    $('markers').innerHTML = html
    $('markers').dataset.render = html
  }
  $('coords').textContent =
    'X ' +
    Math.round(center.x) +
    '  Z ' +
    Math.round(center.z) +
    '   ·   ' +
    (slice === null ? 'Surface' : 'Y ' + slice) +
    '   ·   ' +
    zoom +
    '×'
}

$('brand').innerHTML = cube + 'Mineions'
$('pair').innerHTML = names
  .map(
    (n, i) =>
      '<section id="sheet' +
      i +
      '" class="sheet ' +
      (i ? 'two' : '') +
      '">' +
      '<button class="portrait" id="p' +
      i +
      '" aria-label="Locate ' +
      n +
      ' and filter journal"><canvas width="180" height="72" id="scene' +
      i +
      '"></canvas>' +
      '<span class="body"></span>' +
      face(i) +
      '<small class="loc" id="loc' +
      i +
      '"></small><span class="status" id="status' +
      i +
      '"></span></button>' +
      '<button class="watch" id="watch' +
      i +
      '" aria-label="Watch ' +
      n +
      ' in first person" disabled><svg aria-hidden="true" width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M2 12Q12 -3 22 12Q12 27 2 12Z"/><circle cx="12" cy="12" r="3"/></svg>Watch ' +
      n +
      '</button>' +
      '<div class="info"><div id="info' +
      i +
      '"></div><div class="pack" id="pack' +
      i +
      '"></div><button class="expander" id="expand' +
      i +
      '" aria-expanded="false">Plan & inventory <b>+</b></button>' +
      '<div class="details" id="d' +
      i +
      '" hidden></div></div></section>',
  )
  .join('')
for (const [i, n] of names.entries()) {
  scene(i)
  const packNode = $('pack' + i)
  const tip = (e) => {
    const slot = e.target.closest('.slot')
    if (slot)
      packNode.querySelector('.itemHint').textContent =
        slot.getAttribute('aria-label')
  }
  packNode.onpointerover = tip
  packNode.addEventListener('focusin', tip)
  packNode.onclick = (e) => {
    if (e.target.closest('.more')) $('expand' + i).click()
    else tip(e)
  }
  const clear = () => {
    if (packNode.querySelector('.itemHint'))
      packNode.querySelector('.itemHint').textContent = ''
  }
  packNode.onpointerleave = clear
  packNode.addEventListener('focusout', clear)
  $('watch' + i).onclick = async () => {
    if (!three) await switchMode(true)
    if (!three) return
    viewer.watch(n)
    $('pov').focus({ preventScroll: true })
    $('world3d').scrollIntoView({ block: 'nearest' })
  }
  $('p' + i).onclick = () => select(n === selected ? '' : n)
  $('expand' + i).onclick = (e) => {
    const d = $('d' + i)
    d.hidden = !d.hidden
    $('pack' + i).classList.toggle('open', !d.hidden)
    e.currentTarget.setAttribute('aria-expanded', !d.hidden)
    e.currentTarget.lastChild.textContent = d.hidden ? '+' : '−'
  }
}
$('markers').onclick = (e) => {
  const n = e.target.closest('button')?.dataset.name
  if (n) select(n === selected ? '' : n)
}
$('options').onclick = () => {
  $('choices').hidden = !$('choices').hidden
  $('options').setAttribute('aria-expanded', !$('choices').hidden)
}
for (const key of ['trails', 'bases', 'deaths']) $(key).onchange = paint
let depthFrame
function syncDepth(y) {
  $('depth').value = $('ySlider').value = y
}
// Coalesce mesh builds while dragging. The 2D map requires a server read,
// so only request it once the user commits the new level.
$('ySlider').oninput = (event) => {
  $('depth').value = event.target.value
  if (!three || depthFrame) return
  depthFrame = requestAnimationFrame(() => {
    depthFrame = null
    if (three && viewer.level() !== null) changeDepth(0)
  })
}
$('ySlider').onchange = () => {
  cancelAnimationFrame(depthFrame)
  depthFrame = null
  if (!three || viewer.level() !== $('ySlider').valueAsNumber) changeDepth(0)
}
function changeDepth(delta) {
  const input = $('depth')
  const v = Math.round(Number(input.value)) + delta
  setLayer(Math.min(319, Math.max(-64, v)))
}
$('depth').onchange = () => changeDepth(0)
$('lower').onclick = () => changeDepth(-1)
$('higher').onclick = () => changeDepth(1)
$('surface').onclick = () => setLayer(null)
$('caves').onclick = () => {
  if (three) viewer.caves()
  else setLayer(state.bots[selected]?.pos?.y ?? Number($('depth').value))
}
$('plus').onclick = () => {
  if (three) return viewer.zoom(0.8)
  zoom = Math.min(6, zoom + 0.5)
  paint()
}
$('minus').onclick = () => {
  if (three) return viewer.zoom(1.25)
  zoom = Math.max(1, zoom - 0.5)
  paint()
}
$('center').onclick = home
$('map').onpointerdown = (e) => {
  $('map').setPointerCapture(e.pointerId)
  drag = { x: e.clientX, z: e.clientY, center }
}
$('map').onpointermove = (e) => {
  if (!drag) return
  center = {
    x: drag.center.x + (drag.x - e.clientX) / scale(),
    z: drag.center.z + (drag.z - e.clientY) / scale(),
  }
  paint()
}
$('map').onlostpointercapture = () => {
  drag = null
  loadMap()
}
window.addEventListener('resize', paint)
$('tabs').onclick = (e) => {
  if (e.target.tagName !== 'BUTTON') return
  mode = e.target.textContent
  for (const child of $('tabs').children)
    child.setAttribute('aria-pressed', child === e.target)
  $('feed').scrollTop = 0
  journal()
}
$('who').onchange = () => select($('who').value)
$('pause').onclick = () => {
  paused = paused ? false : state.events
  $('pause').textContent = paused ? '▶ Resume' : 'Ⅱ Pause'
  $('pause').setAttribute('aria-pressed', Boolean(paused))
  if (!paused) {
    $('feed').scrollTop = 0
    journal()
  }
}
function connection(ok) {
  $('connection').textContent = ok ? 'Server online' : 'Disconnected'
  $('connection').classList.toggle('on', ok)
}
function render(s) {
  state = s
  $('layout').hidden = false
  $('notice').hidden = true
  connection(s.connected)
  $('clock').innerHTML =
    '<i>' +
    (s.ticks < 12000 ? '☀' : '☾') +
    '</i> Day ' +
    s.day +
    ' · ' +
    clock(s.ticks) +
    ' · ' +
    esc(s.weather)
  $('stamp').textContent =
    (names.some((n) => s.bots[n].online) && s.connected
      ? 'Live positions'
      : 'Last known positions') +
    ' · ' +
    time(s.at)
  $('usage').innerHTML =
    '<span>Opus · past hour</span><span>' +
    s.usage.calls +
    ' calls · ' +
    s.usage.errors +
    ' errors</span>'
  cards()
  journal()
  if (three) viewer.update(s, center)
  else if (!center) {
    home()
    if (localStorage.getItem('dimension') !== '2') switchMode(true)
  } else paint()
}
const stream = new EventSource('/events')
stream.onmessage = (e) => render(JSON.parse(e.data))
stream.onerror = () => {
  connection(false)
  if (state) render({ ...state, connected: false, player: null })
  else
    $('notice').textContent = 'Waiting for the dashboard service to reconnect…'
}
setInterval(() => {
  if (center && !drag && !document.hidden) loadMap(true)
}, 30000)

async function switchMode(value) {
  if (starting || !state) return
  starting = true
  try {
    if (value && !viewer) {
      const module = await import('/viewer.js')
      viewer = module.createViewer(syncDepth)
    }
    if (three && !value) slice = viewer.level()
    three = value
    requestId++
    $('map').hidden = value
    $('world3d').hidden = !value
    $('world3d').parentElement.classList.toggle('three', value)
    $('dimension').setAttribute('aria-pressed', value)
    $('dimension').textContent = value ? '2D' : '3D'
    $('warning').hidden = true
    viewer?.enable(value, state, center, slice)
    if (!three) {
      loadedFor = ''
      setLayer(slice)
      paint()
    }
    localStorage.setItem('dimension', value ? '3' : '2')
  } catch (error) {
    console.warn('3D viewer unavailable', error)
    $('warning').hidden = false
    $('warning').textContent = '3D requires WebGL 2 · Using 2D'
    setTimeout(() => ($('warning').hidden = true), 3500)
  } finally {
    starting = false
  }
}
$('dimension').onclick = () => switchMode(!three)
$('full').onclick = async () => {
  const area = $('map').parentElement
  if (document.fullscreenElement) await document.exitFullscreen()
  else if (area.requestFullscreen) await area.requestFullscreen()
  else area.classList.toggle('expanded')
}
document.addEventListener('fullscreenchange', () => {
  if (!three) paint()
})
