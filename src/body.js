import pathfinder from 'mineflayer-pathfinder'
import { decide, distance, meal } from './survival.js'
const { GoalNear, GoalInvert } = pathfinder.goals
const xyz = p => [p.x, p.y, p.z]
const dangers = new Set(['creeper','zombie','husk','drowned','spider','skeleton','stray','witch','phantom','pillager','bogged','cave_spider','slime'])

// Attach only after spawn, in the overworld, with a human-verified plan.
// The caller owns connection, authentication and scheduling.
export function controller(bot, plan, leader, movements = new pathfinder.Movements(bot)) {
  Object.assign(movements, { canDig:false, allowParkour:false, allow1by1towers:false,
    scafoldingBlocks:[], maxDropDown:2, infiniteLiquidDropdownDistance:false })
  bot.pathfinder.setMovements(movements)
  let last, eating = false
  function move(key, goal) {
    if (key !== last || (goal && !bot.pathfinder.goal)) {
      bot.pathfinder.setGoal(goal)
      last = key
    }
  }
  return async function step() {
    if (!bot.entity || bot.game.dimension !== 'overworld' || bot.game.gameMode !== 'survival') {
      move('stop', null)
      return 'stop'
    }
    const position = xyz(bot.entity.position)
    const threat = bot.nearestEntity(e => dangers.has(e.name) &&
      distance(position, xyz(e.position)) <= 14)
    const inventory = Object.fromEntries(bot.inventory.items().map(i => [i.name, i.count]))
    let action = decide({ position, inventory, health:bot.health, food:bot.food,
      tick:bot.time.timeOfDay, threat:!!threat }, plan)
    const target = bot.players[leader]?.entity
    if (action === 'follow' && (!target || distance(xyz(target.position), plan.home) > plan.radius))
      action = distance(position, plan.home) > 1 ? 'return' : 'shelter'

    if (action === 'escape') {
      const danger = xyz(threat.position).map(Math.floor)
      if (eating) bot.deactivateItem()
      move('escape'+danger, new GoalInvert(new GoalNear(...danger, 15)))
    } else if (action === 'return') {
      move('home', new GoalNear(...plan.home, 1))
    } else if (action === 'follow') {
      const destination = xyz(target.position).map(Math.floor)
      move('follow'+destination, new GoalNear(...destination, 2))
    } else {
      move(action, null)
      if (action === 'eat' && !eating) {
        eating = true
        try {
          await bot.equip(bot.inventory.items().find(i => i.name === meal(inventory)), 'hand')
          if (last === 'eat') await bot.consume()
        } finally { eating = false }
      }
    }
    return action
  }
}
