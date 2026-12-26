import json
import os
import unittest
from unittest.mock import patch
from bridge import brain


class BrainTests(unittest.TestCase):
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

    @patch.dict(os.environ, {'ANTHROPIC_API_KEY':'unwanted'})
    def test_no_api_fallback(self):
        with self.assertRaises(RuntimeError):
            brain.decide(dict(name='Willow'))
