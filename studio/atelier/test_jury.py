import unittest
from jury import score


class ScoreTests(unittest.TestCase):
    def test_architectural_weights(self):
        self.assertEqual(score({'scores':[10]*7}),100)
        self.assertEqual(score({'scores':[0,10,0,0,0,0,0]}),20)
        self.assertEqual(score({'scores':[0,0,10,0,0,0,0]}),15)

    def test_bad_ballots(self):
        for values in ([1,2],[11]*7,[True]*7,[float('nan')]*7):
            with self.assertRaises(ValueError):
                score({'scores':values})


if __name__=='__main__':
    unittest.main()
