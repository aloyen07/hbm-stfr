"""STFR training controls and rewards. Units are those of Workspace v1."""
import math

MODES = ("STABILITY", "ECONOMY", "POWER", "TARGET_ELECTRICITY", "TARGET_POWER", "BREEDER")
SCALES = dict(coreTemperature=38.4e6, caseTemperature=520, pressure=3.46e6,
              casePressure=55000, rpm=1e5, shield=100, stress=100, powerU=14300,
              generatedHE=5e6, water=36e5, steam=84e6, cold=3e5, hot=3e5, open=1,
              circulation=1, coverage=1, stabilizers=6, cooling=28000, transfer=9300,
              products=6e5, blockedSteam=1, pumpPowered=1, effectiveVent=100,
              effectivePermeability=100, capacitor=1e6)


TRACKING = (("caseTemperature", 520, 10), ("coreTemperature", 38.4e6, 1e6),
            ("pressure", 3462669, 1e5))


def distance(row):
    return sum(min(3., abs(row[key]-target)/width) for key, target, width in TRACKING)/len(TRACKING)


def correction(value, band):
    low, high = band
    return 1 if value < low else -1 if value > high else 0


class Task:
    def __init__(self, sim, mode, target, locks, reference=None, feed_targets=None):
        self.feed_targets = feed_targets
        self.reference = reference
        self.actions = sim.actions
        self.sides = sim.actions[:6]
        if feed_targets:
            self.initial_fuels = {k: int(sim.rows[0]["fuel."+k]) for k in self.sides}
        self.mode = mode
        self.target = target
        self.locks = set(locks)
        if self.locks.difference(sim.actions):
            raise ValueError("Unknown locked control")
        if mode.startswith("TARGET") and not (0 < target < math.inf):
            raise ValueError("Positive --target required")
        self.tritium = sim.substances.index("tritium") if "tritium" in sim.substances else None
        if mode == "BREEDER" and self.tritium is None:
            raise ValueError("Missing tritium")
        self.scales = dict(SCALES)
        for key in sim.fields:
            prefix = key.split(".")[0]
            scale = {"core": 2e5, "case": 2e5, "burn": 1000, "reaction": 14300,
                     "fuel": len(sim.substances), "amount": 1e5, "locked": 1, "buffer": 1,
                     "set": 1 if key == "set.heater" else 100}.get(prefix)
            if scale:
                self.scales[key] = scale

    def bands(self, row):
        if not self.feed_targets:
            return self.reference
        # Redistribute each fuel's recorded total only over usable capsules.
        bands = self.reference.copy()
        for fuel, total in self.feed_targets.items():
            free = []
            for i, side in enumerate(self.sides):
                if (row["fuel."+side] != fuel or not row["locked."+side]
                        or not row["amount."+side] or int(row["disabledSides"]) & (1 << i)):
                    continue
                if side in self.locks or row.get("operator_lock") == side:
                    total -= int(row["set."+side])
                else:
                    free.append(side)
            if not free:
                continue
            # A replacement must not displace two healthy feeds at once. Adjust
            # the swapped side in sync with the channel making up the deficit.
            regular = [side for side in free if self.initial_fuels[side] == fuel]
            if regular and len(regular) < len(free) and sum(self.reference[k][0] for k in regular) == total:
                for side in free:
                    if side not in regular:
                        bands[side] = (0, 0)
                continue
            weights = [self.reference[side][0] for side in free]
            remaining = max(0, min(100*len(free), total))
            for i, side in enumerate(free):
                budget = sum(weights[i:])
                share = weights[i]/budget if budget else 1/(len(free)-i)
                minimum = remaining-100*(len(free)-i-1)
                target = max(minimum, min(100, round(remaining*share)))
                bands[side] = (target, target)
                remaining -= target
        if not row["pumpPowered"] and row["caseTemperature"] > 540:
            low, high = self.reference["suppression"]
            bands["suppression"] = (min(100, low+12), min(100, high+12))
        return bands

    def encode(self, row):
        values = [max(-5, min(5, row[k]/s)) for k, s in self.scales.items()]
        values.extend(float(m == self.mode) for m in MODES)
        values.append(self.target / (5e6 if self.mode == "TARGET_ELECTRICITY" else 14300))
        masks = []
        for i, key in enumerate(self.actions):
            enabled = key not in self.locks and row.get("operator_lock") != key
            if i < 6:
                enabled = bool(enabled and row["locked."+key] and row["amount."+key] > 0
                               and not int(row["disabledSides"]) & (1 << i))
            v = row["set."+key]
            masks.append([enabled and v > (-100 if key == "offset" else 0), True,
                          enabled and v < (1 if key == "heater" else 100)])
            values.append(float(enabled))
        values.append(float(bool(row["warnings"])))
        if self.reference:
            # One control increment matters even when the absolute setting is near 100%.
            bands = self.bands(row)
            for k in self.actions:
                step = correction(row["set."+k], bands[k])
                values.extend((float(step > 0), float(step < 0)))
            values.extend(max(-3., min(3., (row[k]-target)/width))
                          for k, target, width in TRACKING)
        return values, masks

    def commands(self, row, choices):
        return {key: int(row["set."+key])+choice-1 for key, choice in zip(self.actions, choices)}

    @staticmethod
    def supply(row, side):
        return row["amount."+side]+row["buffer."+side]

    def reward(self, old, r):
        if r["done"]:
            return -50.
        # Count only actual withdrawals, including fuel left in the fractional feeds.
        fuel = incoming = 0.
        for side in self.sides:
            if old["fuel."+side] != r["fuel."+side] or not r["locked."+side]:
                continue
            used = max(0, self.supply(old, side)-self.supply(r, side))
            fuel += used
            if r["fuel."+side] == self.tritium:
                incoming += used
        power = max(0, r["powerU"]/14300)
        live = min(1., power*10)
        safety = (max(0, 100-r["shield"])*.2 + max(0, r["stress"]-70)*.03
                  + max(0, r["caseTemperature"]-750)/100 + .4*bool(r["warnings"])
                  + r["blockedSteam"] + max(0, abs(r["rpm"]-115000)-34000)/10000)
        moves = sum(abs(old["set."+k]-r["set."+k]) for k in self.actions)
        drift = sum(abs(old[k]-r[k])/s for k, s in
                    (("caseTemperature", 5), ("coreTemperature", 4e5), ("pressure", 5e4)))
        if self.mode == "STABILITY":
            error = (abs(r["coreTemperature"]/38.4e6-1) + abs(r["pressure"]/3462669-1)
                     + abs(r["caseTemperature"]/520-1))
            objective = 1-min(3, 5*error+drift)
            if self.reference:
                # Reward approaching the operating point, including rapid recovery.
                previous, current = distance(old), distance(r)
                objective = 1 - current + 2*(previous-current)
        elif self.mode == "ECONOMY":
            objective = min(2, power) - min(3, fuel*.25)
        elif self.mode == "POWER":
            objective = min(3, power)
        elif self.mode.startswith("TARGET"):
            output = r["generatedHE"] if self.mode == "TARGET_ELECTRICITY" else r["powerU"]
            objective = 1-min(3, abs(output/self.target-1)*3)
        else:
            # Standard catalog mu/mB. Subtract tritium injected from capsules.
            def stock(x):
                return (x["core.tritium"]+x["case.tritium"])/4166.666666666667+x["product.TRITIUM"]
            objective = math.tanh(10*(stock(r)-stock(old)-incoming))
        return .25 + live*objective - 2*(1-live) - min(5, safety) - .025*moves
