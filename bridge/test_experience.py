import json
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest

from bridge import experience


TORCH = dict(action='craft', recipe='torch')
STICK = dict(action='craft', recipe='stick')
VISIT = dict(action='visit', site='table_1')
HERE = 'world 0 51 -20'


def event(seq, step=TORCH, ok=False, reason='Missing STICK', at=HERE, world='abc'):
    return dict(id=seq, world=world, step=step, success=ok, position=at, reason=reason if not ok else 'Done')


class ExperienceTests(unittest.TestCase):
    def setUp(self):
        temp = TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)

    def observe(self, *events, name='Alder', step=TORCH, at=HERE, world='abc', blocked=''):
        return experience.observe(dict(name=name, world=world, position=at, job='mine',
            planner=dict(steps=[step] if step else [], blocked=blocked, outcomes=list(events))), self.root)

    def test_replay_across_turns_and_restart(self):
        self.assertEqual(self.observe(event(1), event(2, STICK, True)), [])
        self.observe(event(2, STICK, True), event(3, ok=True), step=None)
        # Each observe loads from disk, as it would after a restart.
        example, = self.observe(name='Willow')
        self.assertEqual(example, dict(bot='Alder', step='craft torch', at=HERE, blockedBy='Missing STICK',
                                       between=['craft stick'], retry='succeeded'))
        self.assertEqual(self.observe(step=STICK), [])
        self.assertEqual(self.observe(world='xyz'), [])
        self.assertEqual(self.observe(at='world 0 69 -20'), [])
        self.assertEqual(self.observe(at='world 100 69 20', blocked='craft at world 100 69 20: Missing STICK'), [example])

    def test_failed_workaround_and_local_repetition(self):
        chain = [event(1), event(2, dict(action='bench'), True), event(3)]
        repeated, retry = self.observe(*chain)
        self.assertEqual(repeated['failures'], 2)
        self.assertEqual(retry['retry'], 'failed')
        self.assertEqual(retry['between'], ['bench'])
        self.assertEqual(self.observe(*chain), [repeated, retry])
        self.assertEqual(self.observe(event(4, ok=True)), [retry])

    def test_sequence_gap_and_incomplete_work_do_not_teach_recipes(self):
        self.assertEqual(self.observe(event(1), event(3, STICK, True), event(4, ok=True)), [])
        self.assertEqual(self.observe(event(5), event(6, STICK), event(7, ok=True)), [])
        self.assertEqual(self.observe(event(8), event(9, STICK, True, world='xyz'), event(10, ok=True)), [])
        self.assertEqual(self.observe(event(11), event(12, STICK, True), event(13, ok=True)), self.observe(event(11)))
        self.assertEqual(len(self.observe()), 1)

    def test_verified_partner_recovery_survives_three_example_limit(self):
        self.observe(event(1), event(2, STICK, True), event(3, ok=True), name='Willow')
        failures = [event(1)]
        for i in range(1, 4):
            failures.extend([event(2*i, dict(action='wood', count=i), True), event(2*i+1)])
        examples = self.observe(*failures)
        self.assertEqual(len(examples), 3)
        self.assertEqual(examples[0]['failures'], 4)
        self.assertEqual(examples[1]['bot'], 'Willow')
        self.assertEqual(examples[1]['retry'], 'succeeded')
        # The exact same approach later failed for Willow.
        self.observe(event(4), event(5, STICK, True), event(6), name='Willow')
        self.assertFalse(any(e.get('retry') == 'succeeded' for e in self.observe()))

    def test_visit_ids_are_private(self):
        self.assertTrue(self.observe(event(1), event(2, VISIT, True), event(3, ok=True)))
        self.assertEqual(self.observe(name='Willow'), [])
        self.assertTrue(self.observe(event(4, VISIT), event(5, VISIT), step=VISIT))
        self.assertEqual(self.observe(name='Willow', step=VISIT), [])

    def test_implicit_mining_and_idempotent_windows(self):
        mine = {'action':'mine'}
        self.assertEqual(self.observe(event(1, mine), step=None), [])
        self.assertEqual(self.observe(event(1, mine), step=None), [])
        example, = self.observe(event(2, mine), step=None)
        self.assertEqual(example['failures'], 2)
        self.assertEqual(self.observe(event(3, mine, at='world 0 69 -20'), step=None), [])

    def test_storage_bound_and_malformed_data(self):
        path = self.root/'experience.json'
        path.write_text('{broken')
        self.assertEqual(self.observe({}, None, dict(event(1), success='true')), [])
        for i in range(1, 160, 2):
            self.observe(event(i), event(i+1, dict(action='wood', count=i), True))
        self.assertLessEqual(len(json.loads(path.read_text())['Alder']), 128)
        result = self.observe(event(161))
        self.assertEqual(len(result), 3)
        self.assertLessEqual(len(json.dumps(result)), 1200)

    def test_new_world_can_reuse_old_sequence_numbers(self):
        self.observe(event(1), event(2))
        self.assertEqual(self.observe(event(1, world='xyz'), world='xyz'), [])
        example, = self.observe(event(2, world='xyz'), world='xyz')
        self.assertEqual(example['failures'], 2)

    def test_changing_progress_counters_do_not_hide_the_same_stall(self):
        reason = 'no progress for 15 active seconds. No safe route'
        first = event(1, reason=reason+' logs=4 mined=10')
        second = event(2, reason=reason+' logs=4 mined=12')
        self.observe(second)
        example, = self.observe(first)
        self.assertEqual(example['blockedBy'], reason)
        self.assertEqual(example['failures'], 2)

    def test_model_claims_are_never_outcomes(self):
        obs = dict(name='Alder', world='abc', position=HERE, memory='Success', history=['Claim'],
                   planner=dict(steps=[TORCH], lastResult='Crafted TORCH', blocked='Missing STICK'))
        self.assertEqual(experience.observe(obs, self.root), [])
        self.assertFalse((self.root/'experience.json').exists())
