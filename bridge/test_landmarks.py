"""Contract between the server's observation and the Opus worker."""
import json
import os
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

from bridge import brain


class LandmarkTests(unittest.TestCase):
    def test_visit_only_takes_an_opaque_id(self):
        for bad in [{'site': 123}, {'site':'0 12 0'}, {'site':'a','x':0}, {'site':'a'*33}, {}]:
            with self.subTest(bad=bad), self.assertRaises(ValueError):
                brain.executable_plan(dict(mode='insert',goal='Find bench',
                                           steps=[dict(action='visit',**bad)]))

    @patch('bridge.brain.subprocess.run')
    def test_an_insert_and_partner_recall_from_actual_events_only(self, run):
        torch=dict(action='craft',recipe='torch')
        stick=dict(action='craft',recipe='stick')
        events=[dict(id=i,step=step,world='world-id',position='world 1 12 2',success=i>1,
                     reason='missing STICK' if i==1 else 'Crafted')
                for i,step in enumerate([torch,stick,torch],1)]
        place=dict(kind='bench',id='b123')
        obs=dict(name='Alder',position='world 1 12 2',world='world-id',landmarks=[place],
                 planner=dict(steps=[torch],outcomes=events,blocked='missing STICK'))
        visit=dict(action='visit',site='b123')
        decision=dict(action='plan',goal='Try the bench',mode='insert',steps=[visit,stick],say='')
        run.return_value.returncode=0
        run.return_value.stdout=json.dumps(dict(modelUsage={'claude-opus-5-5':{}},result=json.dumps(decision)))
        with tempfile.TemporaryDirectory() as folder, patch.object(brain,'ROOT',Path(folder)), patch.dict(os.environ,{},clear=True):
            (Path(folder)/'runtime').mkdir()
            self.assertEqual(brain.decide(obs)['steps'],[visit,stick])
            brain.decide(dict(obs,name='Willow',planner=dict(steps=[torch],outcomes=[])))
            prompt=json.loads(run.call_args.kwargs['input'])
            self.assertNotIn('outcomes',prompt['planner'])
            self.assertEqual(prompt['experience'][0]['between'],['craft stick'])
            self.assertEqual(prompt['experience'][0]['bot'],'Alder')
            self.assertEqual(prompt['landmarks'],[place])
