import unittest
from types import SimpleNamespace
from stfr_policy import Task, MODES, correction


class PolicyTest(unittest.TestCase):
    def setUp(self):
        actions = "down up north south west east suppression offset permeability lasers vent flow heater".split()
        self.sim = SimpleNamespace(actions=actions, fields=[], substances=["tritium"])
        self.row = dict(coreTemperature=38.4e6, pressure=3462669, caseTemperature=520, rpm=98000,
                        done=False, shield=100, stress=44, warnings=0, blockedSteam=0,
                        powerU=14300, generatedHE=5e6, disabledSides=0)
        for k in ("casePressure", "water", "steam", "cold", "hot", "open", "circulation",
                  "coverage", "stabilizers", "cooling", "transfer", "products", "pumpPowered",
                  "effectiveVent", "effectivePermeability", "capacitor", "product.TRITIUM",
                  "core.tritium", "case.tritium"):
            self.row[k] = 0
        for key in actions:
            self.row["set."+key] = 0
        for key in actions[:6]:
            for field, value in (("locked", 1), ("amount", 100), ("fuel", 0), ("buffer", 0)):
                self.row[field+"."+key] = value

    def test_mask(self):
        task = Task(self.sim, "STABILITY", 0, ["north"])
        self.row.update({"set.flow": 100, "locked.south": 0, "disabledSides": 1})
        _, masks = task.encode(self.row)
        for i in (0, 2, 3):
            self.assertEqual(masks[i], [False, True, False])
        self.assertEqual(masks[7], [True, True, True])
        self.assertEqual(masks[11], [True, True, False])
        self.assertEqual(masks[12], [False, True, True])

    def test_reference_band_and_recovery(self):
        bands = {k: (0, 0) for k in self.sim.actions}
        bands["suppression"] = (32, 33)
        task = Task(self.sim, "STABILITY", 0, ["north"], bands)
        self.assertEqual([correction(v, (32, 33)) for v in range(31, 35)], [1, 0, 0, -1])
        a = dict(self.row, **{"set.suppression": 32})
        b = dict(self.row, **{"set.suppression": 33})
        self.assertEqual(task.encode(a), task.encode(b))
        hot = dict(a, caseTemperature=540)
        self.assertGreater(task.reward(hot, a), task.reward(hot, hot))
        self.assertGreater(task.reward(a, a), task.reward(a, hot))
        self.assertEqual(task.reward(hot, dict(a, done=True)), -50)
        self.assertEqual(task.encode(a)[1][2], [False, True, False])

    def test_redistribution(self):
        ref = {k: (int(v), int(v)) for k, v in zip(self.sim.actions,
               (20, 87, 31, 65, 44, 41, 32, 79, 26, 0, 100, 100, 0))}
        self.row.update({"fuel.down": -1, "fuel.up": -1, "fuel.west": 1, "fuel.east": 1,
                         "set.north": 10, "operator_lock": "north"})
        self.sim.rows = [self.row]
        task = Task(self.sim, "STABILITY", 0, [], ref, {0: 96, 1: 85})
        self.assertEqual(task.bands(self.row)["south"], (86, 86))
        self.assertEqual(task.encode(self.row)[1][2], [False, True, False])
        self.row.pop("operator_lock")
        self.row["locked.north"] = 0
        self.assertEqual(task.bands(self.row)["south"], (96, 96))
        self.row.update({"locked.north": 1, "fuel.north": 1})
        bands = task.bands(self.row)
        self.assertEqual(sum(bands[k][0] for k in ("north", "west", "east")), 85)
        self.assertEqual(bands["south"], (96, 96))
        self.assertEqual(bands["north"], (0, 0))

    def test_objectives(self):
        for mode in MODES:
            target = 5e6 if mode == "TARGET_ELECTRICITY" else 14300
            task = Task(self.sim, mode, target, [])
            reward = lambda **changes: task.reward(self.row, dict(self.row, **changes))
            self.assertGreater(reward(), reward(done=True))
            self.assertGreater(reward(), reward(powerU=0, generatedHE=0))
            self.assertGreater(reward(), reward(shield=70))
            if mode == "BREEDER":
                self.assertGreater(reward(**{"product.TRITIUM": 1}), reward())
                self.assertEqual(reward(**{"product.TRITIUM": 1, "amount.up": 99}), reward())
            if mode == "ECONOMY":
                self.assertGreater(reward(), reward(**{"amount.up": 99}))
            if mode.startswith("TARGET"):
                self.assertGreater(reward(), reward(powerU=28600, generatedHE=10e6))


if __name__ == "__main__":
    unittest.main()
