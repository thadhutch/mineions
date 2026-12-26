import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

from bridge import brain


class SurvivalTests(unittest.TestCase):
    @patch('bridge.brain.subprocess.run')
    def test_context_and_night_restrictions(self,run):
        run.return_value.returncode=0
        def respond(action,**obs):
            run.return_value.stdout=json.dumps(dict(modelUsage={'claude-opus':{}},result=json.dumps(action)))
            return brain.decide(dict(name='Willow',job='mine',autonomous=True,**obs),live=False)
        with tempfile.TemporaryDirectory() as root,patch.object(brain,'ROOT',Path(root)):
            (Path(root)/'runtime').mkdir()
            night=dict(planner=dict(canPlan=True,nightShift=dict(allowed=['smelt'])))
            plan=dict(action='plan',goal='Make iron',mode='insert',
                      steps=[dict(action='smelt',item='RAW_IRON',count=1)])
            self.assertEqual(respond(plan,**night)['steps'],plan['steps'])
            self.assertIn('Night watch:',run.call_args.args[0][-1])
            for invalid in [dict(plan,mode='replace'),dict(plan,steps=[dict(action='walk_to',position=[8,64,2])])]:
                with self.assertRaises(ValueError):respond(invalid,**night)
            self.assertEqual(respond(dict(action='cover'),enemy='SKELETON',**night)['action'],'cover')
            self.assertNotIn('Night watch:',run.call_args.args[0][-1])
            with self.assertRaises(ValueError):respond(dict(action='cover'))
