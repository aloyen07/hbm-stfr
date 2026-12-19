"""Catalog-independent Deep Sets input. Names are lookup keys only."""
import math

WIDTH = 32
SCHEMA = "physical_sets_v1"


class Physics:
    def __init__(self, catalog, ids):
        self.ids = ids
        self.reference = catalog["reference"]
        self.nominal = catalog["nominal"]
        self.materials = {}
        for name, s in catalog["substances"].items():
            self.materials[name] = [
                0., math.log1p(s["muPerMb"])/10, math.log1p(s["massPerMu"]),
                math.log1p(s["heatCapacityPerMu"])/4, s["pressureWeight"],
                s["radiativeLossWeight"], s["permeabilityFactor"], s["ventFactor"],
                float(s["kind"] == "antimatter")]
        self.reactions = []
        for r in catalog["reactions"]:
            if not r["enabled"]:
                continue
            t, e, k = r["temperature"], r["energy"], r["kinetics"]
            d = e["distribution"]
            fixed = [
                1., t["minimumTheta"], t["peakTheta"], t["width"],
                float(t["curve"] == "legacy"), float(t["curve"] == "none"),
                math.log1p(k["rateConstant"])/10, math.log1p(e["perReaction"])/10,
                d["core"], d["case"], d["neutrons"], d["escape"],
                float(r["controls"]["suppression"]), float(r["controls"]["confinement"]),
                float(r["policy"] == "annihilation"), r["priority"]/1000,
                sum(r["reactants"].values()), sum(r["products"].values()),
                sum(k["orders"].values()), len(r["reactants"])]
            self.reactions.append((r["id"], r["reactants"], k["orders"], fixed))
        self.size = WIDTH*(len(self.materials)+len(self.reactions))

    def encode(self, row, sides):
        slots = [int(row["fuel."+side]) for side in sides]
        feeds = [self.ids[i] if i >= 0 else None for i in slots]
        present = set(feeds)
        values = []
        for name, fixed in self.materials.items():
            core, case, burn = (row[p+name] for p in ("core.", "case.", "burn."))
            if not (core or case or burn or name in present):
                continue
            if core:
                present.add(name)
            token = [1.] + [float(f == name) for f in feeds] + fixed
            token.extend((core/self.reference, case/self.reference, math.asinh(burn)/10))
            values.extend(token + [0.]*(WIDTH-len(token)))
        theta = row["coreTemperature"]/self.nominal
        for name, inputs, orders, fixed in self.reactions:
            power = row["reaction."+name]
            if not power and not present.issuperset(inputs):
                continue
            limit = min(row["core."+k]/v for k,v in inputs.items())
            activity = sum(v*math.log(max(1e-12, row["core."+k]/self.reference))
                           for k,v in orders.items())
            # Connect every reaction to the actual feed controls involved, including
            # reactions about to start when a replacement capsule reaches the core.
            values.extend([1.] + [inputs.get(f, 0.) for f in feeds] + fixed +
                          [limit/self.reference, math.asinh(power)/10, activity/10,
                           theta-fixed[1], (theta-fixed[2])/fixed[3]])
        return [min(10., max(-10., v)) for v in values] + [0.]*(self.size-len(values))


def physical_policy(base, controls, policy):
    import torch
    from torch import nn

    class SetPolicy(policy):
        def __init__(self):
            super().__init__(base+7*16, controls)
            self.element = nn.Sequential(nn.Linear(WIDTH-7, 32), nn.Tanh(),
                                         nn.Linear(32, 16), nn.Tanh())

        def forward(self, x, mask, memory=None):
            tokens = x[..., base:].unflatten(-1, (-1, WIDTH))
            # Seven sums: composition of the reactor and context of each of six feeds.
            # Zero weights mask padding even if the shared network has biases.
            weights = tokens[..., :7].transpose(-1, -2)
            pooled = weights @ self.element(tokens[..., 7:])
            features = torch.cat((x[..., :base], pooled.flatten(-2)), dim=-1)
            return super().forward(features, mask, memory)

    return SetPolicy()
