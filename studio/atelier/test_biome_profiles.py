"""Check the exact offline profile and survey context without using a model."""
import json
import os
from pathlib import Path
import subprocess
import tempfile
import unittest
from unittest.mock import patch

import agents
import team


class BiomeProfiles(unittest.TestCase):
    def test_both_profiles_and_survey_are_delivered(self):
        looks = json.loads((agents.HERE/'biome-looks.json').read_text())
        self.assertEqual(len(looks), 6)
        prompt = team.surveyed_brief('Starter house', agents.ROOT/'examples/palettes/desert.json')
        self.assertIn('nearby estimate', prompt)
        self.assertIn('acacia_stairs', prompt)
        self.assertNotIn('spruce_stairs', prompt)
        delivered = []

        def check(args, **kwargs):
            name = args[args.index('--agent') + 1]
            profile = (Path(kwargs['cwd'])/'.claude/agents'/f'{name}.md').read_text()
            for biome, nearby, roof, walls, logs, _ in looks:
                self.assertIn(f'{biome} + {nearby} → {roof} stairs and slabs, {walls}, {logs}', profile)
            self.assertEqual(kwargs['input'], prompt)
            delivered.append(name)
            return subprocess.CompletedProcess(args, 0, json.dumps({'modelUsage':{'opus-test':{}},'result':'ok'}))

        with tempfile.TemporaryDirectory() as out, patch.dict(os.environ, {}, clear=True), patch.object(agents.subprocess, 'run', check):
            for name in agents.NAMES:
                agents.invoke(name, Path(out), name, prompt)
        self.assertEqual(delivered, ['alder', 'willow'])
