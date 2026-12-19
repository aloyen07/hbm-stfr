import unittest
from pathlib import Path

from stfr_paired import Reference, curriculum, paired_reward, preview, rank, stage_for
from universal_stfr import Batch, UniversalTask, generate, matrix, FAMILIES
from workspace_client import Workspace

JAR = Path(__file__).resolve().parents[1]/"build/workspace/stfr-workspace-21.jar"


class PairedTraining(unittest.TestCase):
    def test_random_control_respects_masks_and_policy_activity(self):
        import random
        from universal_stfr import random_proposal
        masks = [[False, True, False], [False, True, True], [True, True, False], [True]*3]
        for seed in range(25):
            rng = random.Random(seed)
            proposal = random_proposal([1, 2, 0, 1], masks, rng)
            self.assertEqual(proposal.count(1), 2)
            self.assertTrue(all(mask[a] for mask, a in zip(masks, proposal)))
            self.assertEqual(random_proposal([1]*4, masks, rng), [1]*4)

    def test_comparison_rejects_unrelated_baselines(self):
        from stfr_report import paired_summary
        row = dict(seed=2, physics_seed=None, row=0, source="dd", destination="tt", mode="POWER",
                   coolant="", fault="none", reward=.5, min_shield=100, failed=False, he=540,
                   proposals=2, accepted=1)
        stats = paired_summary([row], [dict(row, reward=.25)])
        self.assertEqual((stats["wins"], stats["losses"], stats["delta"]), (1, 0, .25))
        with self.assertRaises(ValueError):
            paired_summary([row], [dict(row, destination="dd")])

    def test_curriculum(self):
        self.assertEqual([stage_for(i, 2000) for i in (1, 400, 401, 801, 1201, 1601, 2000)],
                         [0, 0, 1, 2, 3, 4, 4])
        for stage in range(5):
            cases = curriculum(matrix(3, 240, FAMILIES, "test", False), stage, 5)
            self.assertEqual(any(e.changes for e in cases), stage >= 3)
            self.assertEqual(any(e.fault != "none" for e in cases), stage == 4)
            if stage == 0:
                self.assertEqual({e.mode for e in cases}, {"STABILITY"})

    def test_safety_and_ranking(self):
        def metrics(shield, score, generation, failures=0):
            return dict(min_shield=shield, reward=score, generation=generation, failures=failures)
        baseline = metrics(90, 0, 1e6)
        winner = rank(metrics(99.8, -.1, 1e6), baseline)
        self.assertGreater(winner, rank(metrics(100, -2, 4e5), baseline))
        self.assertGreater(winner, rank(metrics(100, 2, 2e6, 1), baseline))
        self.assertEqual(paired_reward(-50, -50, 2, True), -50)
        self.assertGreater(paired_reward(.5, -.1, 0, False), paired_reward(.5, .8, 0, False))

    @unittest.skipUnless(JAR.exists(), "Requires the training JAR")
    def test_forecast_and_twin(self):
        with Workspace(JAR, reactors=2) as sim, Workspace(JAR, reactors=2) as twin:
            task = UniversalTask(sim)
            cases = [generate(19, i, 48) for i in (1, 9)]
            batch = Batch(sim, cases)
            reference = Reference(twin, batch, task)
            # Exercise refuelling/locks and switches, including the latch restoring a capsule.
            cases[0].fault = "refuel"
            cases[1].fault = "lock"
            for step in range(48):
                commands = batch.apply(sim, step)
                old = sim.rows
                rewards = reference.advance(task, old, commands)
                rows = sim.step([{}, {}])
                self.assertEqual(rows, twin.rows)
                self.assertEqual(rewards, [task.reward(a,b) for a,b in zip(old, rows)])
            batch.tag(rows, 48)
            self.assertEqual(preview(sim, task, [{}, {}]), ([{}, {}], [0., 0.], 0))
            forecasts = sim.forecast([[{}], [{"suppression": rows[1]["set.suppression"]+1}]], detailed=True)
            for k in range(2):
                rows = sim.step([{}, {"suppression": old[1]["set.suppression"]+1}], 20)
                for i in range(2):
                    self.assertEqual(rows[i], forecasts[i][0][k])
