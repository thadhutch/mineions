"""Offline workflow tests. No subscription, Docker or server needed."""
import json
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

import team
import renovate


class TeamTest(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.folder = Path(tmp.name)
        (self.folder/'request.txt').write_text('Base for two')
        self.calls = []
        self.answers = {
            'plan': dict(lead='Alder', concept='bridge', draftTask='span',
                         partnerTask='deck', acceptance='crossable'),
            'original': '{"name":"Bridge","angle":0,"idea":"Cross"}\n```js\nput(1,0,1,"stone")\n```',
            'partner': dict(revision='Deck', append='put(2,0,1,"stone")'),
            'check-0': dict(approve=False, reason='Extend deck', assignee='Willow'),
            'fix-0': dict(revision='Extended', append='put(3,0,1,"stone")'),
            'check-1': dict(approve=True, reason='Crossable', assignee='Alder')
        }

    def ask(self, folder, name, stage, prompt, views=None):
        self.calls.append((name, stage, views))
        value = self.answers[stage]
        return value if isinstance(value, str) else json.dumps(value)

    def run_session(self, issues):
        def evaluate(folder, stage):
            for ext in ['plot.json', 'report.json']:
                (folder/f'{stage}.{ext}').write_text('{}')
            return {'issues': issues}, None
        with patch.object(team, 'ask', self.ask), patch.object(team, 'evaluate', evaluate), patch.object(team.subprocess, 'run') as publish:
            team.session(self.folder, 'Base for two')
            publish.assert_called_once()

    def test_director_assigns_lead_and_lead_delegates_rework(self):
        self.run_session([])
        self.assertEqual(self.calls, [
            ('Willow','plan',None), ('Alder','original',None), ('Willow','partner','view'),
            ('Alder','check-0','final'), ('Willow','fix-0','final'), ('Alder','check-1','final')])
        review = (self.folder/'review.txt').read_text()
        self.assertEqual(review.count('put('), 3)
        self.assertEqual(review.count('```'), 2)

    def test_no_publication_when_approval_contradicts_report(self):
        self.answers['fix-1'] = self.answers['fix-0']
        self.answers['check-2'] = self.answers['check-1']
        with self.assertRaisesRegex(RuntimeError, 'further review'):
            self.run_session(['unsupported lantern'])
        self.assertFalse((self.folder/'team.json').exists())

    def test_generator_failure_goes_back_to_author_before_handoff(self):
        self.answers['draft-repair-0'] = dict(find='15,0,1', replace='13,0,1')
        with patch.object(team, 'ask', self.ask), patch.object(team, 'evaluate',
                side_effect=[(None, 'Outside plot'), ({'issues': []}, None)]):
            source, report = team.render(self.folder, 'draft', 'Willow', 'put(15,0,1,"stone")')
        self.assertEqual(source, 'put(13,0,1,"stone")')
        self.assertEqual(report['issues'], [])
        self.assertEqual(self.calls, [('Willow', 'draft-repair-0', None)])

    def test_partner_patch_keeps_code_and_excludes_trailing_handoff_prose(self):
        source = self.answers['original']
        merged = team.combine(source + '\nPlease review the porch.', self.answers['partner'])
        self.assertNotIn('Please review', merged)
        self.assertEqual(merged.count('put('), 2)
        with self.assertRaises(ValueError):
            team.combine(source + '\n```js\nextra()\n```', self.answers['partner'])

    def test_metadata_fix_preserves_geometry(self):
        source = self.answers['original']
        meta, body = team.combine(source, dict(revision='Updated', idea='Both beds', handoff='Done', append='')).split('\n', 1)
        self.assertEqual(json.loads(meta)['idea'], 'Both beds')
        self.assertEqual(source.split('\n', 1)[1], body)

    def test_resume_reuses_completed_model_turn(self):
        (self.folder/'plan.txt').write_text('stored answer')
        with patch.object(team, 'invoke') as model:
            self.assertEqual(team.ask(self.folder, 'Willow', 'plan', 'same request'), 'stored answer')
            model.assert_not_called()

    def test_renovation_preserves_source_and_chains_both_contributions(self):
        base = self.answers['original']
        (self.folder/'base.txt').write_text(base)
        plan = dict(concept='refit', revision='add seat', partnerTask='add step',
                    acceptance='walkable', append='put(2,0,1,"oak_planks")')
        with patch.object(renovate, 'ask', side_effect=[json.dumps(plan),json.dumps(self.answers['partner'])]), \
             patch.object(renovate, 'render', side_effect=lambda a,b,c,source:(source,{})), \
             patch.object(renovate, 'finish') as finish:
            renovate.renovate(self.folder, 3)
            self.assertEqual(finish.call_args.args[-2].count('put('), 3)
        self.assertEqual((self.folder/'base.txt').read_text(), base)

    def test_fenced_response_keeps_original_receipt(self):
        raw = '```json\n{"approve":true}\n```'
        path = self.folder/'answer.txt'
        path.write_text(raw)
        self.assertTrue(json.loads(team.ask(self.folder,'Alder','answer',''))['approve'])
        self.assertEqual(path.read_text(), raw)

    def test_reference_is_distinguished_from_actual_views(self):
        (self.folder/'reference.png').write_bytes(b'reference')
        for shot in ('front', 'back', 'floor'):
            (self.folder/f'view-{shot}.png').write_bytes(shot.encode())

        def record(name, folder, stage, prompt, parts):
            (folder/f'{stage}.txt').write_text('{}')
            self.assertEqual(parts[-1]['source']['data'], 'cmVmZXJlbmNl')
            self.assertIn('Style reference', parts[-2]['text'])
            self.assertEqual(sum(p['type']=='image' for p in parts), 4 if stage=='partner' else 1)

        with patch.object(team, 'invoke', record):
            team.ask(self.folder, 'Willow', 'plan', 'Plan')
            team.ask(self.folder, 'Alder', 'partner', 'Furnish', 'view')

    def test_reject_unknown_designer(self):
        self.answers['plan']['lead'] = 'Other'
        with self.assertRaisesRegex(ValueError, 'Unknown lead'):
            self.run_session([])

    def test_reject_empty_contribution(self):
        with self.assertRaises(ValueError):
            team.combine(self.answers['original'], dict(revision='Nothing', append=' '))


if __name__ == '__main__':
    unittest.main()
