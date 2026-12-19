"""Paired training and short-horizon action evaluation for the STFR simulator."""
import math

from stfr_policy import MODES
from stfr_randomization import variant

STAGES = ("stability", "power", "economy", "switch", "faults")
INTERVAL = 4  # decisions spaced by 4 x 5 ticks


def stage_for(update, budget):
    return min(4, (update-1)*5//budget)


def curriculum(cases, stage, seed):
    """Keep earlier goals in later stages, with no surprise faults during warmup."""
    for j, e in enumerate(cases):
        if stage < 3:
            e.destination, e.changes = e.source, {}
        if stage < 4:
            e.fault = "none"
        elif j % 4 == 0:
            e.fault = "steam"
            e.end = min(e.end, e.start+24)
        if stage == 0:
            e.mode = "STABILITY"
        elif stage == 1:
            e.mode = ("STABILITY", "POWER", "TARGET_POWER", "TARGET_ELECTRICITY")[(seed+j) % 4]
        elif stage == 2:
            e.mode = ("ECONOMY" if (seed+j) % 2 else MODES[(seed+j//2) % len(MODES)])
            if e.source == "lithium":
                e.mode = "BREEDER"
        if e.mode == "BREEDER" and "lithium" not in (e.source, e.destination):
            e.mode = "ECONOMY"
    return cases


class Reference:
    """Independent episode with identical initial conditions and external commands."""
    def __init__(self, sim, batch, task):
        self.sim = sim
        catalog = task.base if batch.seed is None else variant(task.base, batch.seed)
        sim.scenarios([e.config for e in batch.episodes], reactions=catalog["reactions"])
        sim.step([{}]*sim.count, 60)

    def advance(self, task, rows, events):
        if any(events):
            self.sim.events([cmd if not r["done"] else "" for cmd, r in zip(events, self.sim.rows)])
        old = self.sim.rows
        for before, controlled in zip(old, rows):
            before["goal"] = controlled["goal"]
        after = self.sim.step([{}]*len(rows), 5)
        # A dead reference cannot keep paying the agent a terminal bonus.
        return [None if a["done"] else task.reward(a, b) for a, b in zip(old, after)]


def paired_reward(actual, reference, advantage, failed):
    if failed:
        return actual
    # Bound the credit for a poor baseline, especially when it has just failed.
    relative = actual if reference is None else actual-max(-8., reference)
    return max(-12., min(8., relative)) + .25*actual + advantage


def path_score(task, row, path):
    score = 0.
    before = row
    for point in path:
        if point["done"]:
            return -50.
        point["goal"] = row["goal"]
        # One forecast point spans four reward intervals. Charge a change once
        # across that interval, not at every simulated five-tick step.
        moves = sum(before["set."+k] != point["set."+k] for k in task.actions)
        score += .5*(task.reward(before, point) + .02*(1-1/INTERVAL)*moves)
        before = point
    return score


def preview(sim, task, commands):
    """Same frozen state, same time horizon, two branches. Keep the sampled PPO action
    as the proposal even if the controller subsequently declines it."""
    requests = []
    for r, cmd in zip(sim.rows, commands):
        changed = any(r["set."+k] != v for k, v in cmd.items())
        requests.append([{}, cmd] if changed and not r["done"] and not r.get("warming") else [])
    gains = [0.]*len(commands)
    selected = [{} for _ in commands]
    attempted = sum(bool(p) for p in requests)
    if not attempted:
        return selected, gains, 0
    for i, pair in enumerate(sim.forecast(requests, detailed=True)):
        if not pair:
            continue
        row = sim.rows[i]
        hold, proposed = pair
        gain = path_score(task, row, proposed)-path_score(task, row, hold)
        floor = min(95., min(p["shield"] for p in hold))
        if any(p["done"] or p["shield"] < floor for p in proposed):
            gain = min(-1., gain)
        if gain > 0.:
            selected[i] = commands[i]
        gains[i] = max(-2., min(2., gain))
    return selected, gains, attempted


def rank(metrics, hold=None):
    """Emergencies first, then a critical shield floor, then a continuous trade-off."""
    shield = metrics["min_shield"]
    score = metrics["reward"] - max(0., 95-shield)/20
    if hold is not None:
        score -= hold["reward"]
        ratio = (1+metrics["generation"])/(1+hold["generation"])
        score += .15*max(-1., min(1., math.log(ratio)))
    return (-metrics["failures"], min(80., shield), score)
