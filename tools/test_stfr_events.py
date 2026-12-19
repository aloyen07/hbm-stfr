"""Integration test against a built standalone workspace."""
import os
import unittest
from pathlib import Path

from workspace_client import Workspace
from stfr_events import Schedule

JAR = os.getenv("STFR_JAR", "build/workspace/stfr-workspace-21.jar")


@unittest.skipUnless(Path(JAR).is_file(), "Build the workspace first")
class EventsTest(unittest.TestCase):
    def test_protection_is_local_and_latched(self):
        with Workspace(JAR, "bf_sb", reactors=5) as sim:
            sim.step([{}]*5, 80)
            sim.protect([(), (), (), (), ("offset",)])
            sim.events(["waterIn 0", "waterIn 0", "", "", ""])
            sim.events(["water 0", "water 0", "", "", ""])
            sim.events(["pumpBudget 0", "pumpBudget 0", "pumpBudget 0", "requestStop", "requestStop"])
            sim.step([{}]*5, 30)
            sim.events(["", "waterIn 3600000", "", "", ""])
            sim.events(["", "pumpBudget 1000000", "", "", ""])
            sim.step([{}]*5, 50)
            status = sim.protection_status()
            self.assertEqual([x["reason"] for x in status],
                             ["COOLING_LOSS", "NONE", "NONE", "OPERATOR", "OPERATOR"])
            self.assertEqual(sim.rows[4]["set.offset"], 79)
            sim.forecast([[{}] for _ in sim.rows])
            self.assertEqual(status, sim.protection_status())
            sim.step([{"lasers": 100}, {}, {}, {"lasers": 100}, {}], 600)
            self.assertEqual(sim.rows[0]["set.lasers"], 0)
            self.assertEqual(sim.rows[3]["set.lasers"], 0)
            sim.step([{}]*5, 1000)
            states = [sim.states[int(r["state"])] for r in sim.rows]
            self.assertEqual(states[:4], ["OFFLINE", "ONLINE", "ONLINE", "OFFLINE"])
            self.assertEqual(sim.rows[4]["set.offset"], 79)
            sim.reset([True, False, False, False, False])
            self.assertEqual(sim.protection_status()[0]["reason"], "DISABLED")
            self.assertEqual(sim.protection_status()[3]["reason"], "OPERATOR")

    def test_forecast(self):
        with Workspace(JAR, "bf_sb", reactors=2) as sim:
            sim.step([{}, {}], 87)
            sim.events(["pumpBudget 0", "eject north"])
            initial = sim.rows
            paths = [[{}, {"suppression": 50}], [{"flow": 70}]]
            predicted = sim.forecast(paths)
            self.assertEqual(sim.forecast(paths), predicted)
            self.assertEqual(sim.events(["", ""]), initial)
            self.assertNotEqual(predicted[0][0], predicted[0][1])
            for i in range(20):
                sim.step([{"suppression": min(50, 33+i)}, {"flow": 99-i}])
                if i % 4 == 3:
                    for row, options in zip(sim.rows, predicted):
                        for key, value in options[-1][i//4].items():
                            self.assertEqual(row[key], value, key)

    def test_compound_overlap_and_recovery(self):
        plan = Schedule(4, 40, 0, "compound")
        with Workspace(JAR, "bf_sb", reactors=4) as sim:
            initial = sim.rows
            for step in range(40):
                plan.apply(sim, step)
                old = sim.rows
                sim.step([{}]*4)
                for i, event in enumerate(plan.events):
                    if step == event.start:
                        self.assertFalse(sim.rows[i]["pumpPowered"])
                        if event.kind == "lock":
                            self.assertEqual(old[i]["operator_lock"], event.side)
                        elif event.kind == "manual":
                            self.assertEqual(old[i]["set.suppression"], event.value)
                        else:
                            key = "fuel."+event.side
                            self.assertNotEqual(old[i][key], initial[i][key])
            for i, event in enumerate(plan.events):
                self.assertTrue(sim.rows[i]["pumpPowered"])
                key = "fuel."+event.side
                self.assertEqual(sim.rows[i][key], initial[i][key])
                self.assertNotIn("operator_lock", sim.rows[i])

    def test_all_events(self):
        schedule = Schedule(5, 40, 0)
        self.assertEqual(schedule.events, Schedule(5, 40, 0).events)
        with Workspace(JAR, "bf_sb", reactors=5, workers=2) as sim:
            initial = sim.rows
            for step in range(40):
                schedule.apply(sim, step)
                for i, (row, event) in enumerate(zip(sim.rows, schedule.events)):
                    side = event.side
                    self.assertEqual(step*5, row["tick"])
                    active = event.start <= step < event.end
                    if event.kind == "lock":
                        self.assertEqual(row.get("operator_lock"), side if active else None)
                        if active:
                            self.assertEqual(row["set."+side], event.value)
                    if event.kind in ("eject", "swap"):
                        self.assertEqual(row["fuel."+side] != initial[i]["fuel."+side], active)
                        if event.kind == "eject" and active:
                            self.assertEqual(row["amount."+side], 0)
                            self.assertEqual(row["refueling"], 1)
                    if event.kind == "manual" and step == event.start:
                        self.assertEqual(row["set.suppression"], event.value)
                sim.step([{}]*5)
                e = schedule.events[0]
                self.assertEqual(bool(sim.rows[0]["pumpPowered"]), not e.start <= step < e.end)
            self.assertEqual(sim.reset([True]*5), initial)


if __name__ == "__main__":
    unittest.main()
