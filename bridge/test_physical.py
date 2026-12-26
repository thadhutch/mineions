import json
import os
from pathlib import Path
import re
import tempfile
import unittest
from unittest.mock import patch

from bridge import brain, experience, physical

UUID='2881533c-0430-4b72-9ec4-b6742b27ada3'


def plan(step):
    return brain.executable_plan(dict(steps=[step],mode='insert',goal='Check the route'))


class PhysicalTests(unittest.TestCase):
    def test_java_and_worker_agree_on_every_action(self):
        java=Path(__file__).with_name('PhysicalActions.java').read_text()
        entries=dict(re.findall(r'Map.entry\("([a-z_]+)","([a-z ]*)"\)',java))
        self.assertEqual(entries,physical.FIELDS)
        sample=dict(position=[-1,-52,21],material='DIRT',direction='north',height=3,vertical='up',
                    item='BEEF',count=2,radius=5,enabled=False,length=4,type='ALL',entity=UUID)
        for action,keys in entries.items():
            step=dict(action=action,**{k:sample[k] for k in keys.split()})
            self.assertEqual(plan(step)['steps'],[step])
            self.assertIn(action+'(',physical.PROMPT)
            with self.assertRaises(ValueError):
                plan(dict(step,command='anything'))
            for field in keys.split():
                with self.assertRaises(ValueError):
                    plan({k:v for k,v in step.items() if k!=field})

    def test_bounds_and_types(self):
        for p in ([1.5,2,3], [True,3,4], '12 13 14', [2,3], [1,2,3,4], [1,2048,3], [30000001,0,0]):
            with self.assertRaises(ValueError):
                plan(dict(action='walk_to',position=p))
        for step in [dict(action='scan_area',radius=9),dict(action='climb',height=0,vertical='down'),
                     dict(action='scaffold_up',height=7),dict(action='attack',entity='@a'),
                     dict(action='dig_tunnel',direction='down',length=2),dict(action='sneak',enabled=1),
                     dict(action='smelt',item='RAW_IRON',count=True),dict(action='equip',item='minecraft:stick'),
                     dict(action='drop_item',item='TORCH',count=17)]:
            with self.assertRaises(ValueError):
                plan(step)

    def test_different_targets_are_distinct_experiences(self):
        key=experience._step
        self.assertNotEqual(key(dict(action='mine_block',position=[1,2,3])),key(dict(action='mine_block',position=[1,3,3])))
        self.assertNotEqual(key(dict(action='dig_staircase',vertical='up')),key(dict(action='dig_staircase',vertical='down')))

    @patch.dict(os.environ,{},clear=True)
    @patch('bridge.brain.subprocess.run')
    def test_combat_target_binding_and_noncombat_prompt(self,run):
        run.return_value.returncode=0
        def respond(decision,**obs):
            run.return_value.stdout=json.dumps(dict(modelUsage={'claude-opus':{}},result=json.dumps(decision)))
            return brain.decide(dict(name='Alder',**obs),live=False)
        with tempfile.TemporaryDirectory() as root,patch.object(brain,'ROOT',Path(root)):
            (Path(root)/'runtime').mkdir()
            hit=dict(action='attack',entity=UUID)
            self.assertEqual(respond(hit,enemy='ZOMBIE',enemyId=UUID)['entity'],UUID)
            self.assertNotIn('bridge_to(',run.call_args.args[0][-1])
            for obs in [{},dict(enemy='ZOMBIE',enemyId='other')]:
                with self.assertRaises(ValueError):respond(hit,**obs)
            respond(dict(action='plan',mode='insert',goal='Check landing',steps=[dict(action='scan_area',radius=4)]))
            self.assertIn('bridge_to(',run.call_args.args[0][-1])
