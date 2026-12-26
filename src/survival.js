const foods = ['bread', 'baked_potato', 'cooked_beef', 'cooked_porkchop', 'cooked_chicken', 'apple', 'carrot']
const within = (n, min, max) => Number.isInteger(n) && n >= min && n <= max
const point = p => Array.isArray(p) && p.length === 3 && p.every(Number.isFinite)
export const distance = (a, b) => Math.hypot(...a.map((v, i) => v - b[i]))
export const meal = inventory => foods.find(name => inventory?.[name] > 0)

export function approve(observation, { alder, willow }) {
  const hut = observation.shelters.find(s => s.id === alder?.camp)
  if (alder?.hold || willow?.hold || !hut || !point(hut.position) ||
      !point(observation.position) || distance(observation.position, hut.position) > 24 ||
      !['dry', 'lit', 'roof', 'walkable', 'clear'].every(k => hut[k] === true) ||
      !within(alder.returnBy, 7200, 9600) || !within(willow?.eatAt, 14, 18) ||
      !within(willow.radius, 3, 12)) throw Error('Hold: unsafe or incomplete plan')
  const count = foods.reduce((n, k) => n + (observation.inventory?.[k] ?? 0), 0)
  if (!Number.isSafeInteger(count) || count < 1 || (count === 1 && willow.radius > 4))
    throw Error('Hold: insufficient provisions')
  return { home: hut.position, returnBy: alder.returnBy, eatAt: willow.eatAt, radius: willow.radius }
}

// Immediate safety decisions take priority over either planner.
export function decide(s, plan) {
  if (!point(s.position) || !within(s.tick, 0, 23999) ||
      !Number.isFinite(s.health) || !within(s.food, 0, 20) ||
      typeof s.threat !== 'boolean') return 'stop'
  if (s.health <= 0) return 'stop'
  const range = distance(s.position, plan.home)
  if (s.threat) return 'escape'
  const item = meal(s.inventory)
  if (range > 1 && (s.health < 16 || s.tick >= plan.returnBy ||
      range > plan.radius || !item || s.food <= 10)) return 'return'
  if (item && s.food <= plan.eatAt) return 'eat'
  if (s.tick >= plan.returnBy || s.health < 16 || !item) return 'shelter'
  return 'follow'
}

// Planning only. A future executor must recheck every block before breaking it.
export function emergency(s) {
  if (!point(s.position) || !(s.health > 0 && s.health <= 8)) return 'none'
  const site = s.refuge
  if (s.threat !== false || !site || !['dry','stable','unclaimed','solidFloor','clearExit']
    .every(k => site[k] === true)) return 'escape and signal'
  const blocks = ['dirt','cobblestone'].reduce((n,k) => n + (s.inventory?.[k] ?? 0),0)
  if (site.hillside === true && blocks >= 2) return 'dig hillside, enter, seal doorway'
  if (site.scannedSteps === true && blocks >= 1) return 'dig offset steps, enter, cap opening'
  return 'escape and signal'
}
