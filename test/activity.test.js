import test from 'node:test'
import assert from 'node:assert/strict'
import vm from 'node:vm'
import { readFileSync } from 'node:fs'

const src = readFileSync(new URL('../dashboard/app.js', import.meta.url), 'utf8')
const section = (a, b) => src.slice(src.indexOf(a), src.indexOf(b))
const { goal, stationDetails } = vm.runInNewContext([
  section('function sprite(', 'function vitals('),
  section('const esc =', 'const time ='),
  section('function task(', 'function cards('),
  '({ goal, stationDetails })',
].join('\n'))

test('night work shows actual furnace progress and separates uncollected output', () => {
  const smith = {
    input: { item: 'RAW_IRON', count: 14 }, output: { item: 'IRON_INGOT', count: 2 },
    progressPercent: 50, burnTicks: 61, fuel: { item: 'COAL', count: 1 },
  }
  const bot = { online: true, steps: [{ action: 'walk_to' }], stations: { smith },
    nightShift: { steps: [{ action: 'smelt', item: 'RAW_IRON', count: 16 }] } }
  assert.match(goal(bot), /2 \/ 16 ready.*value="15"/)
  assert.match(stationDetails(bot), /Ready: 2 iron ingot.*Fuel: 1 coal.*4s of heat/)
  assert.match(goal(bot, false), /Walk to/)
  delete smith.input
  smith.output = { item: 'GOLD_INGOT', count: 1 }
  assert.match(goal(bot), /gold ingot.*1 ready to collect/)
  assert.doesNotMatch(goal(bot), /16 ready/)
})

test('counted actions use the correct progress display', () => {
  const bot = { online: true, inventory: { COAL: 1 }, steps: [] }
  for (const action of ['withdraw', 'deposit', 'share', 'cook', 'smelt']) {
    bot.steps = [{ action, item: 'BEEF', count: 2 }]
    assert.match(goal(bot), /2 beef/)
  }
  bot.steps = [{ action: 'coal', count: 3 }]
  assert.match(goal(bot), /1 \/ 3/)
})

test('progression moves beyond iron and counts diamonds independently', () => {
  const b = { online: true, steps: [], progression: { next: 'DIAMOND_PICKAXE' } }
  assert.match(goal(b), /diamond pickaxe.*Next upgrade/)
  b.inventory = { DIAMOND: 2, DIAMOND_SWORD: 1 }
  b.steps = [{ action: 'diamond', count: 3 }]
  assert.match(goal(b), /Diamonds.*2 \/ 3/)
})
