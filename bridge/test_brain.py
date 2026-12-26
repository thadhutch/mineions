import json
import os
import unittest
from pathlib import Path
from tempfile import TemporaryDirectory
from unittest.mock import patch
from bridge import brain


class BrainTests(unittest.TestCase):
    def setUp(self):
        temp = TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root=Path(temp.name)
        (self.root/'runtime').mkdir()
        root=patch.object(brain,'ROOT',self.root)
        root.start()
        self.addCleanup(root.stop)

    @patch('bridge.brain.subprocess.run')
    def test_creeper_tactics(self,run):
        def turn(action,**state):
            return self.mock_turn(run,'Alder',dict(action=action,say='Taking the fight.'),
                live=False,autonomous=True,enemy='CREEPER',**state)
        self.assertEqual(turn('fight',safeCreeperDuel=True)['action'],'fight')
        for condition in ({},{'charged':True,'safeCreeperDuel':True},
                          {'ignited':True,'safeCreeperDuel':True},{'safeCreeperDuel':False}):
            response=turn('fight',**condition)
            self.assertEqual((response['action'],response['say']),('retreat',''))
        self.assertEqual(turn('attack',safeCreeperDuel=True)['action'],'retreat')
        self.assertEqual(turn('retreat',safeCreeperDuel=True)['action'],'retreat')

    def test_pavilion_contract(self):
        example = json.loads((Path(__file__).resolve().parents[1]/'examples/pavilion.json').read_text())
        step, = brain.executable_plan(example)['steps']
        for change in [dict(wood='lava'), dict(roof='P'*25), dict(roof=123),
                       dict(roof='SPPPS/PPSPP/PSSSP/PPSPP/SPPPX'), dict(x=0)]:
            with self.subTest(change=change), self.assertRaises(ValueError):
                brain.executable_plan(dict(example,steps=[dict(step,**change)]))

    def mock_turn(self, run, name, decision, live=True, **obs):
        run.return_value.returncode = 0
        run.return_value.stdout = json.dumps({
            'modelUsage':{'claude-opus-5-5':{}}, 'result':json.dumps(decision)
        })
        with patch.dict(os.environ, {}, clear=True):
            return brain.decide(dict(name=name, **obs), live=live)

    @patch('bridge.brain.subprocess.run')
    def test_conversation_and_memory(self, run):
        first=dict(action='farm', say='I can plant carrots. Can you bring bread?',
                   plan='Plant the field',memory='Alder likes to eat before a long dig.')
        self.mock_turn(run,'Willow',first,social=True,autonomous=True)
        history=['old']*15+['Willow: '+first['say']]
        reply=self.mock_turn(run,'Alder',dict(action='share',item='BREAD',count=2,
            say='Two loaves coming.',plan='Meet Willow at the field.'),
            social=True,autonomous=True,replyTo=first['say'],history=history,
            inventory={'BREAD':4},team={'partner':'Willow','food':12})
        obs=json.loads(run.call_args.kwargs['input'])
        self.assertEqual(obs['history'],history[-10:])
        self.assertEqual(obs['team']['partner'],'Willow')
        self.assertEqual(obs['recollection']['partnerPlan'],'Plant the field')
        self.assertEqual(obs['recollection']['memories'],[])
        self.assertEqual((reply['item'],reply['count']),('BREAD',2))
        self.assertEqual(brain.recall('Willow')['memories'],[first['memory']])
        self.assertNotIn(first['say'],(self.root/'runtime/companions.json').read_text())
        self.mock_turn(run,'Willow',{'action':'report','plan':''},autonomous=True)
        self.assertEqual(brain.recall('Willow')['plan'],'')

    @patch('bridge.brain.subprocess.run')
    def test_social_turn_does_not_repeat_or_silence_owner(self,run):
        reply=self.mock_turn(run,'Alder',dict(action='farm',say='Willow, need a hand?'),
                             autonomous=True,social=True,job='guard')
        self.assertEqual((reply['action'],reply['say']),('report','Willow, need a hand?'))
        fields=dict(name='Willow',decision={'action':'report','say':'Ready to go.'},
                    history=['Willow: Ready to go.'])
        self.assertEqual(self.mock_turn(run,**fields,autonomous=True,social=True)['say'],'')
        self.assertEqual(self.mock_turn(run,**fields,autonomous=False)['say'],'Ready to go.')

    @patch('bridge.brain.subprocess.run')
    def test_share_rejections(self, run):
        for name, count in [('bread',1), ('BREAD',0), ('BREAD',17), ('BREAD',True),
                            ('BREAD',1.5), ('/give',2), ('IRON_INGOT',2)]:
            with self.assertRaises(ValueError):
                self.mock_turn(run, 'Willow',dict(action='share',item=name,count=count,
                    memory='should not persist'),inventory={'BREAD':20,'IRON_INGOT':1})
        self.assertFalse((self.root/'runtime/companions.json').exists())

    @patch('bridge.brain.subprocess.run')
    def test_short_tasks_and_combat_priority(self, run):
        for action in ['farm','meet','home','store','explore','build']:
            result = self.mock_turn(run,'Willow',dict(action=action,plan='x'*500))
            self.assertEqual(len(result['plan']),140)
            self.assertEqual(result['action'],action)
            with self.assertRaises(ValueError):
                self.mock_turn(run,'Willow',dict(action=action),enemy='ZOMBIE')

    @patch('bridge.brain.subprocess.run')
    def test_lab_isolation(self, run):
        brain.remember('Alder',dict(memory='main world'),1)
        self.mock_turn(run,'Alder',dict(action='report',memory='test world'),live=False)
        self.assertEqual(json.loads(run.call_args.kwargs['input'])['recollection'],{})
        self.assertEqual(brain.recall('Alder')['memories'],['main world'])

    def test_memory_bounds_and_stale_turn(self):
        for i in range(11):
            brain.remember('Alder',dict(memory=f'fact {i}',plan=f'plan {i}'),i)
        brain.remember('Alder',dict(memory='old',plan='old'),1)
        brain.remember('Alder',dict(memory='FACT 9'),12)
        values=brain.recall('Alder')
        self.assertEqual(values['plan'],'plan 10')
        self.assertEqual(len(values['memories']),8)
        self.assertEqual(values['memories'][-1],'FACT 9')
        self.assertNotIn('fact 9',values['memories'])
        self.assertNotIn('old',values['memories'])

    def test_wrapped_decision(self):
        self.assertEqual(brain.parse_decision('{"action":"report"}')['say'], '')
        decision = '{"action":"fight","say":"Cover me."}'
        self.assertEqual(brain.parse_decision('My decision: '+decision+' Done.'), json.loads(decision))
        for invalid in ['', 'no decision', decision+decision, '{"action":"console","say":""}']:
            with self.assertRaises(ValueError):
                brain.parse_decision(invalid)

    def test_queue_priority(self):
        for raw, expected in [('{"enemy":"zombie","autonomous":true}',0),
                              ('{"autonomous":false}',1),('{"autonomous":true}',2),('bad',3)]:
            path=unittest.mock.Mock()
            path.read_text.return_value=raw
            self.assertEqual(brain.priority(path),expected)

    def test_monitor(self):
        rows=[{'at':900,'output_tokens':100,'auto':True}]*24+[{'at':0,'output_tokens':100}]
        self.assertIn('High activity',brain.summarize(rows,1000))
        self.assertIn('2,400 tokens',brain.summarize(rows,4200))
        self.assertIn('0 in 1h',brain.summarize(rows,5000))

    @patch.dict(os.environ, {}, clear=True)
    @patch('bridge.brain.subprocess.run')
    def test_live_observations_and_priorities(self, run):
        run.return_value.returncode = 0
        for choice in ['mine', 'stone', 'coal', 'reroute', 'rest', 'report', 'console']:
            run.return_value.stdout = json.dumps({
                'modelUsage': {'claude-opus-5-5': {}},
                'result': json.dumps({'action':choice,'say':''})
            })
            observation = dict(name='Alder', autonomous=True, health=20, inventory={'BREAD':2})
            if choice == 'console':
                with self.assertRaises(ValueError):
                    brain.decide(observation)
                continue
            self.assertEqual(brain.decide(observation)['action'], choice)
            request = json.loads(run.call_args.kwargs['input'])
            self.assertEqual(request['channel'], 'mineions')
            self.assertEqual(request['inventory'], {'BREAD':2})
            args = run.call_args.args[0]
            self.assertEqual(args[args.index('--tools')+1], '')

    @patch.dict(os.environ, {}, clear=True)
    @patch('bridge.brain.subprocess.run')
    def test_craft_protocol(self, run):
        run.return_value.returncode=0
        def decision(fields, **obs):
            run.return_value.stdout=json.dumps({
                'modelUsage':{'claude-opus-5-5':{}},
                'result':json.dumps(dict(action='craft',say='',**fields))
            })
            return brain.decide(dict(name='Willow',**obs))
        self.assertEqual(decision({'recipe':'minecraft:STONE_SWORD'})['recipe'],'stone_sword')
        grid=[0,-1,-1,1,-1,-1,-1,-1,-1]
        self.assertEqual(decision({'grid':grid})['grid'],grid)
        for fields in [{'grid':[1]}, {'grid':[True]*9}, {'grid':[36]*9},
                       {'recipe':'/give foo'}, {}]:
            with self.assertRaises(ValueError):
                decision(fields)
        with self.assertRaises(ValueError):
            decision({'recipe':'stick'},enemy='CREEPER')

    @patch.dict(os.environ, {'ANTHROPIC_API_KEY':'unwanted'})
    def test_no_api_fallback(self):
        with self.assertRaises(RuntimeError):
            brain.decide(dict(name='Willow'))

    @patch('bridge.brain.subprocess.run')
    def test_task_plan(self, run):
        steps=[dict(action='wood',count=3),dict(action='craft',recipe='minecraft:stick'),
               dict(action='share',item='STICK',count=2)]
        plan=dict(action='plan',goal='Resupply',steps=steps,mode='insert')
        result=self.mock_turn(run,'Alder',plan,autonomous=True)
        self.assertEqual(result['steps'][1]['recipe'],'stick')
        self.assertEqual(result['mode'],'insert')
        self.assertEqual(self.mock_turn(run,'Alder',plan,social=True)['action'],'report')
        with self.assertRaises(ValueError):
            self.mock_turn(run,'Alder',plan,enemy='ZOMBIE')

    def test_reject_invalid_sequences(self):
        for steps in ([],[dict(action='mine')]*9,[dict(action='stop')],
                      [dict(action='mine'),dict(action='home')],
                      [dict(action='share',item='COAL',count=17)],
                      [dict(action='stone',count=True)],[dict(action='wood',count=33)],
                      [dict(action='craft',recipe='/give')],[dict(action='craft',recipe='minecraft:')],
                      [dict(action='home',command='op')],[dict(action='plan')]):
            with self.subTest(steps=steps), self.assertRaises(ValueError):
                brain.executable_plan(dict(mode='replace',goal='Get gear',steps=steps))
