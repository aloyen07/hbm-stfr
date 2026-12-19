import unittest

from universal_stfr import Batch, COOLANTS, FAMILIES, MODES, generate


class UniversalScenarios(unittest.TestCase):
    def test_transition_partition_and_coverage(self):
        train = [generate(17, i, 48) for i in range(2000)]
        pairs = {(e.source, e.destination) for e in train}
        self.assertEqual({e.mode for e in train}, set(MODES))
        self.assertEqual({e.coolant for e in train}, set(COOLANTS))
        self.assertEqual(len(pairs), 80)
        for split in ("validation", "test"):
            for i in range(len(FAMILIES)):
                e = generate(81, i, 48, split)
                self.assertNotIn((e.source, e.destination), pairs)
                pairs.add((e.source, e.destination))
        self.assertEqual(len(pairs), len(FAMILIES)**2)

    def test_switch_reaches_requested_capsule_mix_before_fault(self):
        for i in range(500):
            e = generate(1, i, 48)
            fuels = {k: v["fuel"] for k,v in e.config["capsules"].items()}
            for tick, cmd in sorted(e.changes.items()):
                self.assertLess(tick, e.start)
                _, side, fuel, _ = cmd.split()
                self.assertIn(side, fuels)
                fuels[side] = fuel
            self.assertEqual(set(fuels.values()), set(FAMILIES[e.destination][1]))

    def test_lock_expires_without_an_event_packet(self):
        e = generate(1, 0, 48)
        e.fault = "lock"
        batch = Batch.__new__(Batch)
        batch.episodes, batch.goals = [e], [None]
        rows = [{}]
        batch.tag(rows, e.start)
        self.assertEqual(rows[0]["operator_lock"], e.side)
        batch.tag(rows, e.end)
        self.assertNotIn("operator_lock", rows[0])

    def test_forecast_rejects_shield_loss_and_ties(self):
        from universal_stfr import screen
        from unittest.mock import Mock
        point = dict(done=False, shield=100, stress=0, pressure=2e6,
                     caseTemperature=500, coreTemperature=1e7, generatedHE=50)
        row = dict(point, goal=("TARGET_ELECTRICITY", "", 1, 50, 100))
        row["set.flow"] = 20
        sim = Mock(rows=[row]*3)
        sim.forecast.return_value = [[[point], [dict(point, **change)]] for change in
                                     (dict(generatedHE=100), dict(generatedHE=100, shield=90), {})]
        self.assertEqual(screen(sim, [{"flow": 21}]*3), [{"flow": 21}, {}, {}])

    def test_extended_matrix_and_priority(self):
        from universal_stfr import stock_cases, matrix, ranking
        cases = stock_cases(42, 0, 2400, FAMILIES)
        self.assertEqual(len(cases), 32)
        self.assertEqual({e.source for e in cases if not e.changes}, set(FAMILIES))
        for name in ("dd", "dt", "lithium", "d_he3"):
            self.assertEqual(sum(e.source == name for e in cases), 5)
        for steady in (False, True):
            suite = matrix(19, 240, FAMILIES, "validation", steady)
            self.assertEqual({(e.source, e.mode) for e in suite},
                             {(k, m) for k in FAMILIES for m in MODES})
            self.assertTrue(all(bool(e.changes) != steady for e in suite))
        safe = ranking(dict(failures=0, min_shield=100., reward=-3.))
        self.assertGreater(safe, ranking(dict(failures=1, min_shield=100., reward=2.)))
        self.assertGreater(safe, ranking(dict(failures=0, min_shield=70., reward=2.)))

    def test_progress_for_resumed_training(self):
        import io
        from contextlib import redirect_stderr
        from stfr_progress import Progress
        with redirect_stderr(io.StringIO()) as stream:
            meter = Progress(2000)
            meter.begin(999)
            meter.show("PPO", 1000, 2000)
        self.assertIn("50.00%", stream.getvalue())
        self.assertIn("ETA", stream.getvalue())

    def test_replacement_preserves_live_row_and_delays_goal(self):
        from unittest.mock import Mock
        from types import SimpleNamespace
        from universal_stfr import stock_cases
        b = Batch.__new__(Batch)
        b.episodes = stock_cases(8, 0, 480, FAMILIES, 2)
        keep = b.episodes[1]
        b.elapsed, b.memory = 240, Mock()
        b.memory.__setitem__ = Mock()
        b.goals, b.warming, b.saved = [None, "unchanged"], {}, {0: "previous"}
        sim = SimpleNamespace(rows=[dict(done=True, powerU=1., generatedHE=10.),
                                    dict(done=False, powerU=42., generatedHE=20.)],
                              scenarios=Mock())
        cases = stock_cases(22, 1, 228, FAMILIES, 2)
        self.assertEqual(b.refill(sim, cases), 1)
        sim.scenarios.assert_called_once_with([cases[0].config, None])
        b.memory.__setitem__.assert_called_once_with((slice(None), [0], slice(None)), 0)
        self.assertIs(b.episodes[1], keep)
        self.assertNotIn(0, b.saved)
        sim.rows[0] = dict(done=False, powerU=3., generatedHE=5.)
        b.apply(sim, 251)
        self.assertTrue(sim.rows[0]["warming"])
        sim.rows[0] = dict(done=False, powerU=7., generatedHE=11.)
        b.apply(sim, 252)
        self.assertNotIn("warming", sim.rows[0])
        self.assertEqual(b.goals[0][2:4], (7.,11.))
        self.assertEqual(b.goals[1], "unchanged")
