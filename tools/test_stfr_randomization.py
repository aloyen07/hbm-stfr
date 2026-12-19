import json
import unittest
from pathlib import Path

from stfr_randomization import domain_seed, fingerprint, variant


class ReactionDomains(unittest.TestCase):
    def setUp(self):
        path = Path(__file__).resolve().parents[1]/"src/main/resources/assets/hbmstfr/config/reactions.json"
        self.catalog = json.loads(path.read_text())

    def test_independent_reproducible_catalogs(self):
        original = fingerprint(self.catalog)
        seed = domain_seed(44, "train", 1)
        first = variant(self.catalog, seed)
        self.assertNotEqual(first, self.catalog)
        self.assertEqual(first, variant(self.catalog, seed))
        self.assertNotEqual(first, variant(self.catalog, domain_seed(44, "validation", 1)))
        self.assertEqual(original, fingerprint(self.catalog))
        self.assertIsNone(domain_seed(44, "train", 5))

    def test_constraints_and_ranges(self):
        for seed in range(20):
            randomized = variant(self.catalog, seed)
            for a, b in zip(self.catalog["reactions"], randomized["reactions"]):
                if a["policy"] == "annihilation" or a["model"] != "mass_action" or not a["enabled"]:
                    self.assertEqual(a, b)
                    continue
                for key in ("reactants", "products", "controls", "id"):
                    self.assertEqual(a[key], b[key])
                d = b["energy"]["distribution"]
                self.assertAlmostEqual(sum(d.values()), 1.)
                for k, v in a["energy"]["distribution"].items():
                    if not v:
                        self.assertEqual(d[k], 0.)
                for section, key, low, high in (("energy", "perReaction", .65, 1.5),
                                                 ("kinetics", "rateConstant", .5, 1.8)):
                    self.assertTrue(low*a[section][key] <= b[section][key] <= high*a[section][key])
