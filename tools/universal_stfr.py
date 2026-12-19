"""Domain-randomized online STFR episodes. No trace, reference controls or action teacher."""
from dataclasses import dataclass
import math
import random

from stfr_policy import MODES
from stfr_paired import INTERVAL, STAGES, Reference, curriculum, preview, rank, stage_for
from stfr_randomization import domain_seed, fingerprint, variant
from stfr_physics import Physics, physical_policy, SCHEMA, WIDTH

FAMILIES = {
    "dd": (1., ("deuterium",)),
    "dt": (.6, ("deuterium", "tritium")),
    "tt": (1., ("tritium",)),
    "d_he3": (1.6, ("deuterium", "helium3")),
    "he3": (2.4, ("helium3",)),
    "h_b11": (2.8, ("hydrogen", "boron11")),
    "lithium": (1., ("deuterium", "tritium", "lithium6")),
    "bf": (1., ("balefire",)),
    "sb": (1., ("schrabidium",)),
    "bf_sb": (1., ("balefire", "schrabidium")),
}
COOLANTS = ("", "COOLANT", "PERFLUOROMETHYL", "SODIUM", "LEAD")
SIDES = ("down", "up", "north", "south", "west", "east")
SCALES = dict(coreTemperature=3.15e7, caseTemperature=1000., pressure=3e6, casePressure=70000.,
              rpm=120000., shield=100., stress=100., water=3600000., steam=84000000.,
              cold=300000., hot=300000., circulation=1., open=1., cooling=30000., transfer=10000.,
              blockedSteam=1., pumpPowered=1., coverage=1., stabilizers=6., products=600000.,
              effectiveVent=100., effectivePermeability=100., peak=3.15e7, capacitor=1e6)


@dataclass
class Episode:
    source: str
    destination: str
    mode: str
    coolant: str
    config: dict
    changes: dict
    target_ratio: float
    fault: str
    start: int
    end: int
    side: str


def families_for(catalog):
    families = dict(FAMILIES)
    known = {frozenset(mix) for _, mix in families.values()}
    for r in catalog["reactions"]:
        mix = tuple(r["reactants"])
        if not r["enabled"] or len(mix) > 6 or frozenset(mix) in known:
            continue
        if all(catalog["substances"][k].get("fluid") and not k.endswith("_residue")
               and catalog["substances"][k]["kind"] != "antimatter" for k in mix):
            families["reaction."+r["id"]] = (r["temperature"]["peakTheta"], mix)
            known.add(frozenset(mix))
    return families


def generate(seed, index, steps, split="train", families=FAMILIES):
    rng = random.Random(seed*1000003+index)
    names = tuple(families)
    n = len(names)
    src = index % n
    # Reserve two entire directed transition sets, including all ratios and layouts.
    shift = {"validation": 1, "test": 2, "train": rng.choice([0, *range(3, n)])}[split]
    source, dest = names[src], names[(src+shift) % n]
    theta, fuels = families[source]
    mode = MODES[(index//n+src) % len(MODES)]
    if mode == "BREEDER" and "lithium" not in (source, dest):
        mode = MODES[rng.randrange(len(MODES)-1)]
    coolant = rng.choice(COOLANTS)
    sides = list(SIDES[2:] if rng.random() < .6 and max(len(fuels),len(families[dest][1])) <= 4 else SIDES)
    rng.shuffle(sides)
    def layout(mix):
        result = [mix[i % len(mix)] for i in range(len(sides))]
        rng.shuffle(result)
        return dict(zip(sides, result))
    initial = layout(fuels)
    weights = {k: rng.uniform(.5, 1.5) for k in fuels}
    mass = rng.uniform(140000, 310000)
    core = {k: v*mass/sum(weights.values()) for k, v in weights.items()}
    config = dict(seed=rng.randrange(2**31), theta=theta*rng.uniform(.75, 1.25),
                  caseTemperature=rng.uniform(350, 680), rpm=rng.uniform(90000, 135000),
                  coolant=coolant, core=core, casing={k: v*rng.uniform(.2, 1.) for k,v in core.items()},
                  suppression=rng.randint(15, 65), offset=rng.randint(45, 90), vent=rng.randint(65, 100),
                  permeability=rng.randint(18, 36), flow=rng.randint(60, 100), productOut=0,
                  capsules={s: dict(fuel=f, input=rng.randint(15, 55), amount=rng.randint(8000, 100000))
                            for s, f in initial.items()})
    changes = {}
    if source != dest:
        final = layout(families[dest][1])
        switch = rng.randint(steps//5, steps//3)
        gap = rng.randint(1, max(1, steps//20))
        for i, side in enumerate(sides):
            if final[side] != initial[side]:
                changes[switch+i*gap] = f"fuel {side} {final[side]} {rng.randint(8000, 100000)}"
    start = steps*2//3
    fault = rng.choice(("none", "none", "lock", "pump", "manual", "refuel"))
    if fault == "pump" and not coolant:
        fault = "manual"
    return Episode(source, dest, mode, coolant, config, changes, rng.uniform(.6, 1.4),
                   fault, start, start+steps//6, rng.choice(sides))


class Batch:
    def __init__(self, sim, episodes, task=None, seed=None):
        self.episodes = episodes
        self.seed = seed
        configs = [e.config for e in episodes]
        if task is None:
            sim.scenarios(configs)
        else:
            catalog = task.base if seed is None else variant(task.base, seed)
            sim.scenarios(configs, reactions=catalog["reactions"])
            task.physics = Physics(catalog, sim.substances)
        sim.step([{} for e in episodes], 60)
        if any(r["done"] for r in sim.rows):
            raise ValueError("Terminal initial state")
        self.goals = [self.goal(e, r) for e, r in zip(episodes, sim.rows)]
        self.warming = {}
        self.saved = {}
        self.swaps = [0]*len(episodes)
        self.tag(sim.rows, 0)

    @staticmethod
    def goal(e, row):
        base = max(1., row["powerU"])
        electric = max(1., row["generatedHE"])
        target = e.target_ratio*(electric if e.mode == "TARGET_ELECTRICITY" else base)
        return (e.mode, e.coolant, base, electric, target)

    def refill(self, sim, replacements):
        """Replace only terminated rows at a PPO boundary, before taking a new GRU snapshot."""
        dead = [i for i, row in enumerate(sim.rows) if row["done"]]
        if not dead:
            return 0
        configs = [None]*len(sim.rows)
        ready = self.elapsed+12  # 60 ticks of masked warmup for each replacement
        for i in dead:
            e = replacements[i]
            e.changes = {ready+t: command for t, command in e.changes.items()}
            e.start += ready
            e.end += ready
            self.episodes[i] = e
            self.saved.pop(i, None)
            self.warming[i] = ready
            configs[i] = e.config
        sim.scenarios(configs)
        if getattr(self, "reference", None):
            self.reference.sim.scenarios(configs)
        self.memory[:, dead, :] = 0
        for i in dead:
            self.goals[i] = self.goal(self.episodes[i], sim.rows[i])
        return len(dead)

    def tag(self, rows, step):
        for row, goal, e in zip(rows, self.goals, self.episodes):
            row.pop("operator_lock", None)
            row["goal"] = goal
            if e.fault == "lock" and e.start <= step < e.end:
                row["operator_lock"] = e.side

    def apply(self, sim, step):
        for i, ready in list(self.warming.items()):
            if step >= ready:
                self.goals[i] = self.goal(self.episodes[i], sim.rows[i])
                del self.warming[i]
        commands = []
        for i, (row, e) in enumerate(zip(sim.rows, self.episodes)):
            cmd = ""
            if not row["done"]:
                if step in e.changes:
                    cmd = e.changes[step]
                    self.swaps[i] += 1
                elif step == e.start:
                    if e.fault == "refuel":
                        fuel = sim.substances[int(row["fuel."+e.side])]
                        self.saved[i] = f"fuel {e.side} {fuel} 100000"
                        cmd = f"eject {e.side}"
                    else:
                        cmd = {"pump": "pumpBudget 0", "steam": "steamOut 0", "manual": "suppression 70",
                               "lock": f"input {e.side} 10"}.get(e.fault, "")
                elif step == e.end:
                    cmd = {"pump": "pumpBudget 1000000", "steam": "steamOut 84000000"}.get(
                        e.fault, self.saved.get(i, ""))
            commands.append(cmd)
        if any(commands):
            sim.events(commands)
        self.tag(sim.rows, step)
        for i in self.warming:
            sim.rows[i]["warming"] = True
        return commands


class UniversalTask:
    def __init__(self, sim, locks=(), physical=True):
        catalog = sim.catalog() if physical else None
        self.base = catalog
        self.physics = Physics(catalog, sim.substances) if physical else None
        self.families = families_for(catalog) if physical else FAMILIES
        self.actions = sim.actions
        self.locks = set(locks)
        if self.locks.difference(self.actions):
            raise ValueError("Unknown control")
        self.ids = sim.substances
        self.tritium = self.ids.index("tritium")
        self.scales = dict(SCALES)
        for key in sim.fields:
            scale = {"core": 2e5, "case": 2e5, "burn": 1000, "amount": 1e5, "buffer": 1,
                     "set": 1 if key == "set.heater" else 100}.get(key.split(".")[0])
            if scale and (not physical or key.startswith(("set.", "amount.", "buffer."))):
                self.scales[key] = scale

    def encode(self, row):
        mode, coolant, base, electric, target = row["goal"]
        x = [max(-5., min(5., row[k]/s)) for k,s in self.scales.items()]
        x.extend(float(k == mode) for k in MODES)
        x.extend(float(c == coolant) for c in COOLANTS)
        x.extend((math.log1p(base)/10, math.log1p(electric)/16,
                  min(5., row["powerU"]/base), min(5., row["generatedHE"]/electric),
                  target/electric if mode == "TARGET_ELECTRICITY" else target/base if mode == "TARGET_POWER" else 0.,
                  float(bool(row["warnings"]))))
        masks = []
        for i, k in enumerate(self.actions):
            enabled = not row.get("warming", False) and k not in self.locks and row.get("operator_lock") != k
            if i < 6:
                fuel = int(row["fuel."+k])
                if not self.physics:
                    x.extend(float(j == fuel) for j in range(len(self.ids)))
                enabled = bool(enabled and fuel >= 0 and row["locked."+k] and row["amount."+k] > 0
                               and not int(row["disabledSides"]) & (1 << i))
            if k in ("heater", "flow") and not coolant:
                enabled = False
            x.append(float(enabled))
            v = row["set."+k]
            masks.append([enabled and v > (-100 if k == "offset" else 0), True,
                          enabled and v < (1 if k == "heater" else 100)])
        if self.physics:
            x.extend(self.physics.encode(row, SIDES))
        return x, masks

    def model(self, policy, row):
        size = len(self.encode(row)[0])
        if self.physics:
            return physical_policy(size-self.physics.size, len(self.actions), policy)
        return policy(size, len(self.actions))

    def commands(self, row, choices):
        return {k: int(row["set."+k])+a-1 for k,a in zip(self.actions, choices)}

    def reward(self, old, r):
        if r["done"]:
            return -50.
        mode, _, base, electric, target = old["goal"]
        energy = max(0., r["powerU"]/base)
        live = min(1., 5*energy)
        # Penalize departure from operating limits and rapid changes without prescribing a setpoint.
        risk = (max(0., 100-r["shield"])*.2 + max(0., r["stress"]-65)*.04
                + max(0., r["caseTemperature"]-850)/180 + max(0., r["casePressure"]-65000)/15000
                + max(0., 1100000-r["pressure"], r["pressure"]-4800000)/3e5
                + max(0., abs(r["rpm"]-115000)-33000)/10000
                + .25*bool(r["warnings"]) + r["blockedSteam"] + .4*(1-r["open"]))
        drift = sum(abs(r[k]-old[k])/max(floor, abs(old[k])) for k,floor in
                    (("caseTemperature", 100), ("coreTemperature", 1e6), ("pressure", 1e5)))
        moves = sum(old["set."+k] != r["set."+k] for k in self.actions)
        if mode == "STABILITY":
            obj = 1-min(2., 15*drift)
        elif mode == "POWER":
            obj = math.log1p(min(energy, 6.))
        elif mode.startswith("TARGET"):
            value = r["generatedHE"] if mode == "TARGET_ELECTRICITY" else r["powerU"]
            obj = 1-min(3., 2*abs(value/target-1))
        else:
            fuel = incoming = 0.
            for side in SIDES:
                used = max(0., old["amount."+side]-r["amount."+side]+old["buffer."+side]-r["buffer."+side])
                fuel += used
                if old["fuel."+side] == self.tritium:
                    incoming += used
            if mode == "ECONOMY":
                obj = math.log1p(min(6., energy)/(1+fuel))
            else:
                def stock(v):
                    return (v["core.tritium"]+v["case.tritium"])/4166.666666666667+v["product.TRITIUM"]
                obj = math.tanh(10*(stock(r)-stock(old)-incoming))
        damage = max(0., old["shield"]-r["shield"])
        penalty = min(20., 2*damage + .1*max(0., 100-r["shield"]))
        return .3+live*obj-2*(1-live)-min(6., risk)-min(.5, 2*drift)-.02*moves-penalty


def compare_actions(args, model, task, device, horizon, progress):
    """Rank short interventions on identical simulator copies, including holding still."""
    import torch
    from workspace_client import Workspace
    groups = [SIDES] + [(k,) for k in task.actions[6:]]
    width = 1+2*len(groups)
    examples = []
    with Workspace(args.jar, config=args.config, reactors=8*width, workers=args.workers, java=args.java) as sim:
        rounds = 8 if args.profile == "QUICK" else 96
        for i in range(rounds):
            progress.show("Сравнение действий", i, rounds)
            episodes = [generate(args.seed+50000, i*8+j, horizon, families=task.families) for j in range(8)]
            batch = Batch(sim, [e for e in episodes for _ in range(width)],
                          task, None if args.fixed_physics else domain_seed(args.seed, "compare", i))
            if i % 2:
                for step in sorted(set().union(*(e.changes for e in episodes))):
                    batch.apply(sim, step)
                    sim.step([{}]*sim.count, 5)
                batch.tag(sim.rows, 0)
            initial = sim.rows[::width]
            candidates = []
            for row in initial:
                x, mask = task.encode(row)
                options = [([1]*len(mask), {})]
                for group in groups:
                    for direction in (0, 2):
                        label, command = [1]*len(mask), {}
                        for j, key in enumerate(task.actions):
                            if key in group and mask[j][direction]:
                                label[j] = direction
                                command[key] = max(-100 if key == "offset" else 0,
                                    min(1 if key == "heater" else 100, row["set."+key]+(direction-1)*6))
                        options.append((label, command))
                candidates.append((x, mask, options))
            future = sim.step([cmd for _,_,opts in candidates for _,cmd in opts], 45)
            for j, (x, mask, opts) in enumerate(candidates):
                scores = []
                for r in future[j*width:(j+1)*width]:
                    # Amortize the cost of an intervention over the forecast window.
                    cost = sum(initial[j]["set."+k] != r["set."+k] for k in task.actions)
                    scores.append(task.reward(initial[j], r) + (.017*cost if not r["done"] else 0))
                best = max(range(width), key=scores.__getitem__)
                examples.append((x, mask, opts[best][0]))
    features, masks, labels = [torch.tensor(v, device=device) for v in zip(*examples)]
    opt = torch.optim.Adam(model.parameters(), lr=.002)
    for epoch in range(24):
        progress.show("Предобучение", epoch, 24)
        for ids in torch.randperm(len(labels), device=device).split(64):
            dist, _, _ = model(features[ids].repeat(5,1,1), masks[ids].repeat(5,1,1,1))
            loss = -(dist.log_prob(labels[ids]) * torch.where(labels[ids] == 1, 1., 4.)).mean()
            opt.zero_grad()
            loss.backward()
            opt.step()


def stock_cases(seed, cycle, steps, families, size=32):
    """Balanced nominal and switching cases, with extra rows for weak fuels."""
    names = list(families)
    weak = ["dd", "dt", "lithium", "d_he3"]
    result = []
    for j in range(size):
        if j < 20:
            src = (j+cycle*10) % len(names)
        else:
            src = names.index(weak[(j-20) % len(weak)])
        index = (cycle*size+j)*len(names)+src
        e = generate(seed, index, steps, "train", families)
        if j < 10 or (j >= 20 and (j//4+cycle) % 2 == 0):
            e.destination, e.changes = e.source, {}
        e.mode = MODES[(cycle+src+j//10) % len(MODES)]
        if e.mode == "BREEDER" and "lithium" not in (e.source, e.destination):
            e.mode = MODES[(cycle+j) % (len(MODES)-1)]
        result.append(e)
    return result


def matrix(seed, steps, families, split, steady):
    cases = []
    for i in range(len(families)*len(MODES)):
        e = generate(seed, i, steps, split, families)
        e.mode = MODES[i//len(families)]
        if steady:
            e.destination, e.changes = e.source, {}
        cases.append(e)
    return cases


def validate(sim, task, model, args, device, rollout, horizon, progress, current):
    extended = args.profile == "EXTENDED"
    tests = ["steady", "switch"] if extended else ["switch"]
    if not args.fixed_physics:
        tests += ["variant1", "variant2"]
    results = []
    for j, kind in enumerate(tests):
        seed = domain_seed(args.seed, "validation", j) if kind.startswith("variant") else None
        cases = (matrix(args.seed+10000+j, horizon, task.families, "validation", kind == "steady")
                 if extended else [generate(args.seed+10000+j, k, horizon, "validation", task.families)
                                   for k in range(sim.count)])
        result = dict(kind=kind, physics_seed=seed)
        for k, strategy in enumerate(("hold", "greedy")):
            check = Batch(sim, cases, task, seed)
            def tick(step):
                progress.show("Проверка", (2*j+k)*horizon+step, 2*len(tests)*horizon,
                              f"PPO {current}/{progress.total} {kind} {strategy}")
            _, result[strategy] = rollout(sim, task, model, horizon, device, strategy, check, tick)
        results.append(result)
    length = 2*len(tests)*horizon
    progress.show("Проверка", length, length, f"PPO {current}/{progress.total}", force=True)
    summary = dict(validation=results)
    for strategy in ("hold", "greedy"):
        summary[strategy] = {}
        for key in results[0][strategy]:
            values = [v[strategy][key] for v in results]
            summary[strategy][key] = (min(values) if key == "min_shield" else
                                      sum(values) if key in ("decisions", "failures", "swaps", "proposals", "accepted")
                                      else sum(values)/len(values))
    return summary


def ranking(metrics, hold=None):
    return rank(metrics, hold)


def train(args, Policy, profiles, rollout, update, save):
    import json
    from pathlib import Path
    import torch
    from workspace_client import Workspace
    from stfr_report import export_policy, plot

    if args.reference or args.events or args.compound or args.target or args.scenario or args.variation is not None or args.mode != "STABILITY":
        raise ValueError("Universal runs sample modes, events and scenarios automatically")
    from stfr_progress import Progress
    size, horizon, total = profiles[args.profile]
    extended = args.profile == "EXTENDED"
    if extended:
        horizon = 240
    if args.updates is not None:
        total = args.updates
    if total <= 0:
        raise ValueError("Expected positive update count")
    device = args.device if args.device != "auto" else ("cuda" if torch.cuda.is_available() else "cpu")
    torch.set_num_threads(2)
    torch.manual_seed(args.seed)
    out = args.out or Path("build/stfr-training")/("paired-"+args.profile.lower())
    out.mkdir(parents=True, exist_ok=True)
    latest = out/"latest.pt"
    if latest.exists() and not args.resume:
        raise ValueError("Use --resume or a new output directory")
    progress = Progress(total, 4 if args.profile == "QUICK" else 20)
    print("Universal PPO", device, args.profile, "stock" if args.fixed_physics else "random", out)
    from contextlib import ExitStack
    with ExitStack() as stack:
        def workspace():
            return stack.enter_context(Workspace(args.jar, config=args.config, reactors=size,
                                                  workers=args.workers, java=args.java))
        sim, twin = workspace(), workspace()
        task = UniversalTask(sim, args.lock)
        task.guided = True
        budget = profiles[args.profile][2]
        config = dict(training_version=4, curriculum_budget=budget, forecast_ticks=40,
                      action_interval=5*INTERVAL, domain="fixed" if args.fixed_physics else "random_v1", schema=SCHEMA, token_width=WIDTH, scales=task.scales, actions=sim.actions,
                      modes=list(MODES), coolants=list(COOLANTS), seed=args.seed, profile=args.profile, locks=args.lock)
        def batch(i, cycle):
            seed = None if args.fixed_physics else domain_seed(args.seed, "train", cycle+1)
            chunks = (10, 20, 30)[cycle % 3] if extended else 1
            cases = (stock_cases(args.seed+i, cycle, chunks*horizon, task.families, size)
                     if extended else [generate(args.seed+i, (i-1)*size+j, horizon, "train", task.families)
                                       for j in range(size)])
            curriculum(cases, stage_for(i, budget), args.seed+i)
            episode = Batch(sim, cases, task, seed)
            episode.reference = Reference(twin, episode, task)
            return episode, chunks
        batch(1, 0)
        model = task.model(Policy, sim.rows[0]).to(device)
        optimizer = torch.optim.Adam(model.parameters(), lr=.00005)
        start, best, cycle = 0, None, 0
        best_active = None
        if args.resume:
            state = torch.load(latest, map_location="cpu", weights_only=True)
            if state["config"] != config or state.get("base_hash") != fingerprint(task.base):
                raise ValueError("Incompatible universal checkpoint")
            model.load_state_dict(state["model"])
            optimizer.load_state_dict(state["optimizer"])
            start, best = state["update"], state["best"]
            cycle = state["cycle"]
            best_active = state.get("best_active")
            torch.set_rng_state(state["rng"])
            if device == "cuda" and state["cuda"] is not None:
                torch.cuda.set_rng_state(state["cuda"])
        elif args.init_from:
            source = torch.load(args.init_from, map_location="cpu", weights_only=True)
            for key in ("schema", "token_width", "actions", "modes", "coolants", "scales"):
                if source["config"].get(key) != config[key]:
                    raise ValueError("Incompatible initial model: "+key)
            model.load_state_dict(source["model"])
            # A critic trained against absolute reward estimates a different quantity.
            model.critic.reset_parameters()
            print("Исходные веса", args.init_from, "обновление", source["update"])
        else:
            compare_actions(args, model, task, device, horizon, progress)
        progress.begin(start)
        remaining = 0
        check_size = len(task.families)*len(MODES) if extended else size
        with Workspace(args.jar, config=args.config, reactors=check_size, workers=args.workers, java=args.java) as check:
            check_task = UniversalTask(check, args.lock)
            check_task.guided = True
            for i in range(start+1, total+1):
                stage = stage_for(i, budget)
                if i == start+1 or stage != stage_for(i-1, budget):
                    remaining = 0
                    print(f"Этап {stage+1}/5  {STAGES[stage]}")
                refilled = 0
                if remaining == 0:
                    episodes, remaining = batch(i, cycle)
                    cycle += 1
                elif any(r["done"] for r in sim.rows):
                    replacements = stock_cases(args.seed+i, cycle-1, remaining*horizon-12, task.families, size)
                    curriculum(replacements, stage, args.seed+i)
                    refilled = episodes.refill(sim, replacements)
                def tick(step):
                    progress.show("PPO", i-1+step/horizon, total, f"эпизод {cycle}, шаг {step}/{horizon}")
                samples, metrics = rollout(sim, task, model, horizon, device, events=episodes, progress=tick)
                remaining = 0 if all(r["done"] for r in sim.rows) else remaining-1
                progress.show("PPO", i-0.01, total, "обновление весов")
                log = dict(update=i, stage=STAGES[stage], cycle=cycle, refilled=refilled, elapsed=episodes.elapsed, physics_seed=episodes.seed,
                           train=metrics, loss=update(model, optimizer, samples),
                           episodes=[[e.source, e.destination, e.coolant, e.mode, e.fault] for e in episodes.episodes])
                del samples
                improved = active_improved = False
                if i in (1, total) or i % progress.interval == 0:
                    log.update(validate(check, check_task, model, args, device, rollout, horizon, progress, i))
                    progress.checked()
                    score = ranking(log["greedy"], log["hold"])
                    active = log["greedy"]["moves"] > 0
                    active_improved = active and (best_active is None or score > best_active)
                    if active_improved:
                        best_active = score
                    improved = best is None or score > best
                    if improved:
                        best = score
                state = dict(config=config, base_hash=fingerprint(task.base), model=model.state_dict(), optimizer=optimizer.state_dict(),
                             cycle=cycle, update=i, best=best, best_active=best_active, rng=torch.get_rng_state(),
                             cuda=torch.cuda.get_rng_state() if device == "cuda" else None)
                if active_improved:
                    save(out/"best-active.pt", state)
                if improved:
                    save(out/"best.pt", state)
                    export_policy(out, model, config)
                save(latest, state)
                status = f"Δ пары {metrics['paired_delta']:+.3f} щит ≥{metrics['min_shield']:.1f}% аварий {metrics['failures']}"
                if "greedy" in log:
                    progress.finish()
                    m = log["greedy"]
                    activity = f"изменений за шаг {m['moves']:.4f}" if active else "ВНИМАНИЕ, сеть не меняла настройки"
                    print(f"Проверка {i}/{total}  {activity}  щит ≥{m['min_shield']:.1f}%  "
                          f"аварий {m['failures']}  принято {m['accepted']}/{m['proposals']}  Δ награды {m['reward']-log['hold']['reward']:+.3f}")
                progress.show("PPO", i, total, status + (" ★ best" if improved else ""), force=True)
                with (out/"metrics.jsonl").open("a") as file:
                    print(json.dumps(log), file=file)
                if "greedy" in log:
                    plot(out)


        progress.finish()
        print("Готово", out/"best.pt", "оценка", best)
        if best_active is None:
            print("Во всех проверках настройки остались без изменений.")
        else:
            print("Лучшие веса с действиями", out/"best-active.pt", "оценка", best_active)


def screen(sim, commands):
    """Only accept a proposed change if its 100-tick forecast beats holding."""
    def cost(row, path):
        mode, _, _, electric, target = row["goal"]
        total = 0.
        for point in path:
            if point["done"] or point["shield"] < 95:
                return math.inf
            p = point["pressure"]
            total += (.2*(100-point["shield"]) + max(0., point["stress"]-65)*.04
                      + max(0., point["caseTemperature"]-850)/180
                      + max(0., 1100000-p, p-4800000)/3e5)
            if mode == "TARGET_ELECTRICITY":
                total += min(3., 2*abs(point["generatedHE"]/target-1))
            elif mode == "STABILITY":
                total += sum(abs(point[k]-row[k])/max(1., abs(row[k]))
                             for k in ("pressure", "caseTemperature", "coreTemperature"))
        return total
    paths = sim.forecast([[{}, cmd] if not r["done"] and any(r["set."+k] != v for k,v in cmd.items())
                           else [] for r,cmd in zip(sim.rows, commands)])
    return [cmd if pair and cost(r, pair[1])+.002 < cost(r, pair[0]) else {}
            for r, cmd, pair in zip(sim.rows, commands, paths)]


def random_proposal(choices, masks, rng):
    """Match the number of policy edits, respecting locks and actuator boundaries."""
    feasible = {i: [a for a in (0, 2) if mask[a]] for i, mask in enumerate(masks)
                if mask[0] or mask[2]}
    proposal = [1]*len(choices)
    for i in rng.sample(list(feasible), sum(a != 1 for a in choices)):
        proposal[i] = rng.choice(feasible[i])
    return proposal


def evaluate(args, state, Policy):
    """Paired tests on directed transitions that were never sampled for training."""
    import json
    import statistics
    import torch
    from workspace_client import Workspace
    if args.steps < 24 or args.events or args.protect:
        raise ValueError("Universal evaluation uses its own event suite and requires >=24 decisions")
    cfg = state["config"]
    physical = cfg["schema"] == SCHEMA
    if (args.config or args.physics_seed is not None) and not physical:
        raise ValueError("Old checkpoints require the original catalog")
    if args.matrix:
        with Workspace(args.jar, config=args.config, reactors=1, java=args.java, workers=1) as probe:
            args.reactors = len(families_for(probe.catalog()) if physical else FAMILIES)*len(MODES)
    with Workspace(args.jar, config=args.config, reactors=args.reactors, java=args.java, workers=4) as sim:
        task = UniversalTask(sim, cfg["locks"], physical)
        episodes = (matrix(args.seed, args.steps, task.families, "test", args.matrix == "steady")
                    if args.matrix else [generate(args.seed, j, args.steps, "test", task.families)
                                         for j in range(args.reactors)])
        if (sim.actions != cfg["actions"] or (not physical and sim.substances != cfg["substances"])
                or (physical and cfg["token_width"] != WIDTH)
                or list(task.scales.items()) != list(cfg["scales"].items())
                or list(MODES) != cfg["modes"] or list(COOLANTS) != cfg["coolants"]):
            raise ValueError("Incompatible universal schema")
        paired = cfg.get("training_version", 0) >= 4
        strategies = (("hold", "raw", "forecast", "random_forecast") if args.compare_guidance
                      else ("hold", "forecast" if args.forecast or paired else "model"))
        baseline = None
        for strategy in strategies:
            results = []
            seed = None if args.physics_seed is None else f"test/{args.physics_seed}"
            batch = Batch(sim, episodes, task if seed else None, seed)
            model = task.model(Policy, sim.rows[0])
            model.load_state_dict(state["model"])
            model.eval()
            memory = None
            samples = [[] for _ in episodes]
            proposals = [0]*len(episodes)
            accepted = [0]*len(episodes)
            rngs = [random.Random(args.seed*1000003+i) for i in range(len(episodes))]
            for step in range(args.steps):
                batch.apply(sim, step)
                old = sim.rows
                commands = [{} for _ in old]
                if strategy != "hold":
                    x, masks = zip(*(task.encode(r) for r in old))
                    with torch.no_grad():
                        dist, _, memory = model(torch.tensor([x]), torch.tensor([masks]), memory)
                        choices = dist.logits.argmax(-1)[0].tolist()
                    interval = INTERVAL if paired or args.compare_guidance or args.forecast else 1
                    if step % interval == 0:
                        if strategy == "random_forecast":
                            choices = [random_proposal(a, m, rng) for a, m, rng in zip(choices, masks, rngs)]
                        commands = [task.commands(r, a) if not r["done"] and any(x != 1 for x in a) else {}
                                    for r, a in zip(old, choices)]
                        for i, cmd in enumerate(commands):
                            proposals[i] += bool(cmd)
                        if strategy in ("forecast", "random_forecast"):
                            if paired or args.compare_guidance:
                                commands = preview(sim, task, commands)[0]
                            else:
                                commands = screen(sim, commands)
                        for i, cmd in enumerate(commands):
                            accepted[i] += bool(cmd)
                rows = sim.step(commands, 5)
                for i, (a, b) in enumerate(zip(old, rows)):
                    if a["done"]:
                        continue
                    moves = sum(a["set."+k] != b["set."+k] for k in sim.actions)
                    samples[i].append((task.reward(a,b), b["generatedHE"], moves,
                                       b["caseTemperature"], b["shield"], b["powerU"]))
            for i, (e, seq) in enumerate(zip(episodes,samples)):
                scores, he, moves, temp, shield, power = zip(*seq)
                switched = max(e.changes, default=0)
                results.append(dict(strategy=strategy, physics_seed=seed, update=state["update"], row=i,
                     source=e.source, destination=e.destination, mode=e.mode, coolant=e.coolant,
                     proposals=proposals[i], accepted=accepted[i], seed=args.seed, steps=len(seq),
                     fault=e.fault, swaps=batch.swaps[i], planned=len(e.changes), moves=sum(moves),
                     post_moves=sum(moves[switched:]), reward=statistics.mean(scores),
                     he=statistics.mean(he), min_shield=min(shield), max_case=max(temp),
                     final_power=power[-1], failed=bool(sim.rows[i]["done"])))
            for result in results:
                print(json.dumps(result))
            if args.compare_guidance:
                import sys
                from stfr_report import paired_summary
                if strategy == "hold":
                    baseline = results
                stats = paired_summary(results, baseline)
                print(strategy, ("Δ {delta:+.4f}  лучше {wins}/{count}  хуже {losses}/{count}  "
                                 "HE/t {he:,.0f}  щит ≥{shield:.1f}%  аварий {failures}  "
                                 "команды {accepted}/{proposals}").format(**stats), file=sys.stderr)
