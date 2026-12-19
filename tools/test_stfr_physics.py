import json
import unittest
from pathlib import Path

from stfr_physics import Physics, physical_policy
from universal_stfr import SIDES, families_for


class PhysicalInputTest(unittest.TestCase):
    def setUp(self):
        root = Path(__file__).resolve().parents[1]/"src/main/resources/assets/hbmstfr/config"
        self.catalog = {k: json.loads((root/(k+".json")).read_text())[k]
                        for k in ("substances", "reactions")}
        self.catalog.update(reference=150000., nominal=3.15e7)
        self.catalog["substances"] = {s["id"]: s for s in self.catalog["substances"]}
        self.reaction = next(r for r in self.catalog["reactions"] if r["id"] == "dt_fusion")

    def encode(self, fuel="deuterium"):
        ids = list(self.catalog["substances"])
        row = {"coreTemperature": 2.e7}
        for k in ids:
            row.update({"core."+k: 0., "case."+k: 0., "burn."+k: 0.})
        for r in self.catalog["reactions"]:
            row["reaction."+r["id"]] = 0.
        row["core."+fuel] = 50000.
        row["core.tritium"] = 40000.
        for side in SIDES:
            row["fuel."+side] = ids.index(fuel if side == "down" else "tritium")
        return Physics(self.catalog, ids).encode(row, SIDES)

    def test_reaction_parameters_and_actual_slot(self):
        before = self.encode()
        self.reaction["energy"]["perReaction"] *= 2
        self.assertNotEqual(before, self.encode())
        self.assertIn("reaction.dt_fusion", families_for({
            **self.catalog, "reactions": [dict(self.reaction, reactants={"hydrogen": 1., "helium3": 1.})]}))

    def test_same_weights_after_reordering_renaming_and_expansion(self):
        try:
            import torch
            from train_stfr import Policy
        except ImportError:
            self.skipTest("Requires training environment")
        torch.manual_seed(42)
        model = physical_policy(1, 13, Policy)
        def decision(features):
            with torch.no_grad():
                dist, _, _ = model(torch.tensor([[[0.]+features]]), torch.ones(1,1,13,3,dtype=torch.bool))
                return dist.logits
        original = decision(self.encode())
        substances = self.catalog["substances"]
        substances["custom"] = dict(substances.pop("deuterium"), id="custom")
        substances["unused"] = dict(substances["custom"], id="unused")
        self.catalog["substances"] = dict(reversed(substances.items()))
        self.catalog["reactions"].reverse()
        for r in self.catalog["reactions"]:
            r["id"] = "custom_"+r["id"]
            for mapping in (r["reactants"], r["products"], r["kinetics"]["orders"]):
                if "deuterium" in mapping:
                    mapping["custom"] = mapping.pop("deuterium")
        torch.testing.assert_close(original, decision(self.encode("custom")), atol=1e-6, rtol=0.)
