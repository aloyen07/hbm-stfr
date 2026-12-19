"""Receding-horizon supervisory control for the BF-SB workspace."""
from stfr_policy import correction


def cost(path):
    total = 0.
    for p in path:
        if p["done"] or p["shield"] < 90:
            return 1e6
        pressure = p["pressure"]
        total += (abs(p["caseTemperature"]-520)
                  + 3*max(0, p["caseTemperature"]-750)
                  + abs(p["coreTemperature"]-38.4e6)/2e5
                  + abs(pressure-3462669)/14000
                  + max(0, pressure-3770000)/1200
                  + max(0, 3080000-pressure)/1200
                  + max(0, p["stress"]-70)*3
                  + max(0, 4500000-p["generatedHE"])/1e5)
    return total


class Planner:
    def __init__(self, count):
        self.targets = [{} for _ in range(count)]
        self.last = [None]*count
        self.paths = 0
        self.changes = 0

    def choose(self, sim, task, commands, step):
        # Replan every 20 ticks and immediately after an observed change in availability.
        batches = []
        masks = []
        for i, row in enumerate(sim.rows):
            bands = task.bands(row)
            _, mask = task.encode(row)
            allowed = {k for k, m in zip(task.actions, mask) if m[0] or m[2]}
            masks.append(allowed)
            signature = (row["pumpPowered"], row.get("operator_lock"),
                         tuple(row["fuel."+k] for k in task.sides))
            replan = step % 4 == 0 or signature != self.last[i]
            self.last[i] = signature
            options = []
            batches.append(options)
            if row.get("stopping"):
                self.targets[i] = {}
                continue
            if row["done"] or not replan:
                continue
            self.targets[i] = {}
            if (row["pumpPowered"] and abs(row["caseTemperature"]-520) < 15
                    and abs(row["pressure"]-3462669) < 180000 and row["set.permeability"] == 26):
                continue
            base = {k: min(hi, max(lo, row["set."+k])) for k, (lo, hi) in bands.items() if k in allowed}
            options.append(base)
            if row["pumpPowered"] and row["caseTemperature"] < 535:
                # After circulation resumes allow gradual replenishment and recovery.
                variants = ((24, 33, 0), (28, 33, 0), (26, 29, 0), (28, 30, -6),
                            (26, 32, -10), (26, 38, 0), (30, 32, -12))
            else:
                variants = ((22, 38, 0), (18, 45, 0), (14, 50, 0), (14, 45, 20),
                            (20, 40, 10), (28, 33, 0), (26, 45, 10))
            for permeability, suppression, trim in variants:
                target = dict(base)
                for k, v in (("permeability", permeability), ("suppression", suppression)):
                    if k in allowed:
                        target[k] = v
                if trim:
                    for side in task.sides:
                        if side in allowed:
                            target[side] = max(0, min(100, base[side]-trim))
                options.append(target)
        if any(batches):
            for i, paths in enumerate(sim.forecast(batches)):
                if not paths:
                    continue
                self.paths += len(paths)
                scores = [cost(p) for p in paths]
                best = min(range(len(paths)), key=scores.__getitem__)
                if scores[best]+5 < scores[0]:
                    self.targets[i] = batches[i][best]
        for row, command, targets, allowed in zip(sim.rows, commands, self.targets, masks):
            for key, value in targets.items():
                if key in allowed:
                    old = int(row["set."+key])
                    chosen = old+correction(old, (value, value))
                    self.changes += int(command[key] != chosen)
                    command[key] = chosen
