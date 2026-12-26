import test from 'node:test'
import assert from 'node:assert/strict'
import { approve, decide, emergency } from '../src/survival.js'
import { controller } from '../src/body.js'
import s from '../examples/morning.json' with { type: 'json' }
import orders from '../examples/plan.json' with { type: 'json' }
const plan = approve(s, orders)
test('reject unsafe shelter, late return, low supplies and veto', () => {
  for (const alder of [{camp:'ledge'}, {returnBy:11000}, {hold:true}])
    assert.throws(() => approve(s,{...orders,alder:{...orders.alder,...alder}}))
  assert.throws(() => approve({...s,inventory:{bread:1}},orders))
  assert.throws(() => approve(s,{...orders,willow:{hold:true}}))
})
test('night, hunger and danger override normal activity', () => {
  for (const [change, expected] of [
    [{},'follow'], [{tick:null},'stop'], [{health:0},'stop'],
    [{tick:9000},'return'], [{tick:17000,position:plan.home},'shelter'],
    [{health:10},'return'], [{food:16},'eat'], [{food:12,threat:true},'escape'],
    [{inventory:{rotten_flesh:5}},'return'], [{position:[30,65,0]},'return']
  ]) assert.equal(decide({...s,...change},plan),expected)
})
test('fake body changes real pathfinder goals and consumes safe food only', async () => {
  const position = {x:0,y:65,z:0}
  let enemy, equipped, eaten = 0
  const movements = {}
  const bot = {
    entity:{position}, game:{dimension:'overworld',gameMode:'survival'},
    time:{timeOfDay:1000}, food:20, health:20,
    players:{player:{entity:{position:{...position,x:6}}}},
    nearestEntity: f => enemy && f(enemy) ? enemy : null,
    inventory:{items:()=>[{name:'rotten_flesh',count:2},{name:'bread',count:1}]},
    equip: item => { equipped = item.name }, consume:()=>{ eaten++ },
    pathfinder:{setMovements(){},setGoal(g){ this.goal=g }}
  }
  const step = controller(bot,plan,'player',movements)
  assert.equal(movements.canDig,false)
  assert.deepEqual(movements.scafoldingBlocks,[])
  assert.equal(await step(),'follow')
  assert.equal(bot.pathfinder.goal.x,6)
  enemy = {name:'creeper',position}
  bot.food = 15
  assert.equal(await step(),'escape')
  assert.equal(bot.pathfinder.goal.isEnd(position),false)
  assert.equal(eaten,0)
  enemy = null
  assert.equal(await step(),'eat')
  assert.equal(equipped,'bread')
  assert.equal(eaten,1)
  bot.food = 20
  delete bot.players.player
  assert.equal(await step(),'return')
  assert.equal(bot.pathfinder.goal.x,4)
})

test('emergency plans require a verified site and carried blocks', () => {
  const refuge = {dry:true,stable:true,unclaimed:true,solidFloor:true,clearExit:true,
    hillside:true,scannedSteps:true}
  const low = {...s,health:6,inventory:{dirt:2},refuge}
  assert.match(emergency(low),/hillside/)
  assert.match(emergency({...low,inventory:{dirt:1}}),/offset steps/)
  for (const change of [{threat:true},{inventory:{}},{refuge:{...refuge,stable:false}},
    {refuge:{...refuge,dry:false}},{refuge:{}}])
    assert.equal(emergency({...low,...change}),'escape and signal')
  assert.equal(emergency({...low,health:0}),'none')
})
