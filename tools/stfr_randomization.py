"""Generate deterministic episode catalogs from the original resolved parameters."""
from copy import deepcopy
import hashlib
import json
import random


def fingerprint(catalog):
    return hashlib.sha256(json.dumps(catalog, sort_keys=True, allow_nan=False).encode()).hexdigest()


def variant(catalog, seed):
    result = deepcopy(catalog)
    for r in result["reactions"]:
        if not r["enabled"] or r["model"] != "mass_action" or r["policy"] == "annihilation":
            continue
        rng = random.Random(f"stfr-v1/{seed}/{r['id']}")

        def scale(section, key, low, high):
            section[key] = min(1e15, section[key]*rng.uniform(low, high))

        scale(r["kinetics"], "rateConstant", .5, 1.8)
        scale(r["energy"], "perReaction", .65, 1.5)
        t = r["temperature"]
        if t["curve"] == "lognormal":
            # Preserve the relative position of the ignition threshold.
            shift = rng.uniform(.75, 1.3)
            for key in ("minimumTheta", "peakTheta"):
                t[key] = min(1e15, t[key]*shift)
            scale(t, "width", .75, 1.35)
        d = r["energy"]["distribution"]
        for key in sorted(d):
            d[key] *= rng.uniform(.7, 1.3)
        total = sum(d.values())
        for key in d:
            d[key] /= total
    return result


def domain_seed(seed, split, index):
    # Keep nominal physics in one fifth of the training batches.
    if split != "validation" and index % 5 == 0:
        return None
    return f"{split}/{seed}/{index}"
