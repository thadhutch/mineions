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

    def test_receipts_and_gear_goals(self):
        claim='Torches up and sword out.'
        self.assertFalse(brain.supported_report(claim,dict(planner=dict(
            lastResult='Placed TORCH',nightShift=dict(lastResult='place_torch blocked — occupied')))))
        self.assertTrue(brain.supported_report(claim,dict(planner=dict(
            nightShift=dict(lastResult='place_torch completed — placed TORCH')))))
        self.assertFalse(brain.supported_report('Shelter is ready.',{}))
        self.assertTrue(brain.supported_report('Shelter is ready.',dict(placementOptions=dict(enclosed=True))))
        self.assertTrue(brain.supported_report("I'll look for shelter.",{}))
        for action in ['diamond','smith','enchant']:
            step=dict(action=action,count=3) if action=='diamond' else dict(action=action,item='DIAMOND_SWORD',position=[1,2,3])
            self.assertEqual(brain.executable_plan(dict(mode='insert',goal='Upgrade',steps=[step]))['steps'],[step])
