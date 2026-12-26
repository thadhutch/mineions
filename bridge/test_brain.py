import json
import os
import unittest
from unittest.mock import patch
from bridge import brain


class BrainTests(unittest.TestCase):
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

    @patch('pathlib.Path.open',unittest.mock.mock_open())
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

    @patch('pathlib.Path.open',unittest.mock.mock_open())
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
