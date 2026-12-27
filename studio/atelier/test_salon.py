import unittest
from furniture import catalogue, profile, ROOT
from salon_review import rank

class SalonTests(unittest.TestCase):
    def test_profiles_share_every_pattern_and_library_has_attribution(self):
        rows=catalogue()
        self.assertGreaterEqual(len(rows),17)
        for name in ['alder','willow']:
            self.assertIn(profile(rows),(ROOT/'.claude/agents'/f'{name}.md').read_text())
        html=(ROOT/'examples/interior-library.html').read_text()
        for row in rows:
            self.assertIn(row[1],html)
            self.assertIn(row[-1],html)

    def test_scoring_keeps_both_judges_and_rejects_invalid_marks(self):
        a=[dict(scores=[i]*5) for i in range(6)]
        b=[dict(scores=[0]*5) for _ in range(6)]
        b[2]['scores']=[10]*5
        order,total=rank([a,b])
        self.assertEqual(order[:2],[2,5])
        self.assertEqual(total[2],60)
        b[2]['scores'][0]=11
        with self.assertRaises(AssertionError):
            rank([a,b])
