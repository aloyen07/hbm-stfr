"""Recurrent PPO for STFR workspace v1. One rollout is a batch of independent episodes."""
import argparse
import json
import math
import os
from pathlib import Path

import torch
from torch import nn
from torch.distributions import Categorical

from stfr_policy import MODES, TRACKING, Task, correction
from workspace_client import Workspace
from stfr_events import Schedule
from stfr_paired import INTERVAL, paired_reward, preview
from stfr_report import export_policy, plot

PROFILES = {"QUICK": (4, 48, 8), "STANDARD": (16, 128, 300), "EXTENDED": (32, 256, 2000)}


class Policy(nn.Module):
    def __init__(self, features, controls):
        super().__init__()
        self.input = nn.Sequential(nn.Linear(features, 128), nn.Tanh())
        self.gru = nn.GRU(128, 64)
        self.hidden = nn.Sequential(nn.Linear(64, 64), nn.Tanh())
        self.actor = nn.Linear(64, controls*3)
        self.critic = nn.Linear(64, 1)
        nn.init.orthogonal_(self.actor.weight, .01)
        nn.init.zeros_(self.actor.bias)
        with torch.no_grad():
            self.actor.bias[1::3] = .25

    def forward(self, x, mask, memory=None):
        output, memory = self.gru(self.input(x), memory)
        hidden = self.hidden(output)
        logits = self.actor(hidden).unflatten(-1, (-1, 3)).masked_fill(~mask, -1e9)
        return Categorical(logits=logits), self.critic(hidden).squeeze(-1), memory


def inputs(rows, task, device):
    values, masks = zip(*(task.encode(row) for row in rows))
    return (torch.tensor(values, device=device).unsqueeze(0),
            torch.tensor(masks, device=device).unsqueeze(0))


@torch.no_grad()
def rollout(sim, task, model, horizon, device, strategy="sample", events=None, progress=None):
    initial = memory = getattr(events, "memory", None)
    offset = getattr(events, "elapsed", 0)
    previous_swaps = sum(getattr(events, "swaps", ()))
    minimum = 100.
    collecting = strategy == "sample"
    paired = getattr(events, "reference", None)
    guided = getattr(task, "guided", False) and strategy != "hold"
    proposals = accepted = compared = 0
    baseline = delta = objective = 0.
    samples = []
    metrics = dict(reward=0., generation=0., shield=0., error=0., moves=0.)
    count = 0
    for step in range(horizon):
        if progress and step % 8 == 0:
            progress(step)
        if events:
            external = events.apply(sim, step+offset)
        old = sim.rows
        if strategy == "hold":
            commands = [{} for _ in old]
        else:
            x, mask = inputs(old, task, device)
            if guided and (step+offset) % INTERVAL:
                mask[..., 0] = mask[..., 2] = False
            dist, value, memory = model(x, mask, memory)
            action = dist.sample() if collecting else dist.logits.argmax(-1)
            commands = [task.commands(r, a) for r, a in zip(old, action[0].tolist())]
        gains = [0.]*len(old)
        if guided and (step+offset) % INTERVAL == 0:
            commands, gains, attempted = preview(sim, task, commands)
            proposals += attempted
            accepted += sum(bool(c) for c in commands)
        if paired:
            reference = paired.advance(task, old, external)
        new = sim.step(commands, ticks=5)
        if hasattr(events, "tag"):
            events.tag(new, step+offset)
        rewards = []
        for idx, (before, after) in enumerate(zip(old, new)):
            valid_row = not before["done"] and not before.get("warming", False)
            reward = task.reward(before, after) if valid_row else 0.
            learning = reward
            if paired and valid_row:
                other = reference[idx]
                if other is not None:
                    compared += 1
                    baseline += other
                    delta += reward-other
                learning = paired_reward(reward, other, gains[idx], after["done"])
                objective += learning
            rewards.append(learning)
            if valid_row:
                minimum = min(minimum, after["shield"])
                count += 1
                metrics["reward"] += reward
                metrics["generation"] += after["generatedHE"]
                metrics["shield"] += after["shield"]
                metrics["error"] += (abs(after["caseTemperature"]-before["caseTemperature"])
                                     if "goal" in before else abs(after["caseTemperature"]-520))
                metrics["moves"] += sum(before["set."+k] != after["set."+k] for k in sim.actions)
        if collecting:
            samples.append((x, mask, action, dist.log_prob(action).sum(-1), value,
                        torch.tensor([rewards], device=device),
                        torch.tensor([[not r["done"] for r in new]], device=device),
                        torch.tensor([[not r["done"] and not r.get("warming", False) for r in old]], device=device)))
        if all(r["done"] for r in new):
            break
    metrics = {k: round(v/count, 6) for k, v in metrics.items()}
    metrics["failures"] = sum(r["done"] for r in sim.rows)
    metrics["decisions"] = count
    if guided:
        metrics.update(proposals=proposals, accepted=accepted)
    if paired:
        metrics.update(compared=compared, baseline=baseline/max(1, compared),
                       paired_delta=delta/max(1, compared), objective=objective/count)
    if hasattr(events, "swaps"):
        events.elapsed = offset+step+1
        events.memory = memory
        metrics["min_shield"] = minimum
        metrics["swaps"] = sum(events.swaps)-previous_swaps
        metrics["case_delta"] = metrics.pop("error")
    if not collecting:
        return None, metrics
    # Bootstrap time limits, but never propagate value beyond an emergency.
    _, following, _ = model(*inputs(sim.rows, task, device), memory)
    x, mask, actions, logp, values, rewards, alive, valid = map(torch.cat, zip(*samples))
    adv = torch.zeros_like(values)
    carry = 0.
    for i in reversed(range(len(values))):
        delta = rewards[i] + .99*alive[i]*following[0] - values[i]
        carry = delta + .99*.95*alive[i]*carry
        adv[i] = carry
        following = values[i:i+1]
    return (x, mask, actions, logp, adv, values+adv, valid, initial), metrics


def warm_start(model, task, rows, device):
    """Teach one-step corrections on synthetic changes around the recorded settings."""
    import random
    rng = random.Random(28)
    examples = []
    for i in range(4096):
        row = rows[i % len(rows)].copy()
        if task.feed_targets:
            side = rng.choice(task.sides[2:])
            kind = rng.randrange(5)
            if kind == 0:
                row["locked."+side] = 0
            elif kind == 1:
                row["fuel."+side] = next(f for f in task.feed_targets if f != row["fuel."+side])
            elif kind == 2:
                row["operator_lock"] = side
                row["set."+side] = 15
            elif kind == 3:
                row.update(pumpPowered=0, caseTemperature=600)
        labels = []
        bands = task.bands(row)
        for k in task.actions:
            if k == row.get("operator_lock"):
                labels.append(1)
                continue
            goal = rng.randint(*bands[k])
            delta = rng.choice((-2, -1, 0, 0, 0, 0, 1, 2))
            v = max(-100 if k == "offset" else 0, min(1 if k == "heater" else 100, goal+delta))
            row["set."+k] = v
            labels.append(1+correction(v, bands[k]))
        features, masks = task.encode(row)
        labels = [a if mask[a] else 1 for a, mask in zip(labels, masks)]
        examples.append((features, masks, labels))
    x, mask, labels = [torch.tensor(t, device=device) for t in zip(*examples)]
    # Do not let the warm start memorize the sixteen sampled reactors. PPO
    # subsequently trains the complete input layer on live telemetry.
    first = x.shape[1]-len(TRACKING)-2*len(task.actions)
    with torch.no_grad():
        model.input[0].weight[:, :first].zero_()
        model.input[0].weight[:, -len(TRACKING):].zero_()
    x[:, :first] = 0
    x[:, -len(TRACKING):] = 0
    opt = torch.optim.Adam(model.parameters(), lr=.004)
    for _ in range(500):
        idx = torch.randint(len(examples), (6, 64), device=device)
        dist, _, _ = model(x[idx], mask[idx])
        loss = -dist.log_prob(labels[idx]).mean()
        opt.zero_grad()
        loss.backward()
        opt.step()
    print("Synthetic correction loss", loss.item())


def update(model, optimizer, batch):
    x, masks, actions, old_logp, advantages, returns, valid, initial = batch
    # Forced holds between decisions train the critic but have no actor gradient.
    decisions = valid & (masks[..., 0] | masks[..., 2]).any(-1)
    if not decisions.any():
        decisions = valid
    adv = advantages[decisions]
    adv = (adv-adv.mean())/(adv.std(unbiased=False)+1e-8)
    for _ in range(4):
        # Recompute whole sequences from the same GRU state as the rollout chunk.
        dist, values, _ = model(x, masks, initial)
        ratio = (dist.log_prob(actions).sum(-1)-old_logp)[decisions].exp()
        policy = -torch.minimum(ratio*adv, ratio.clamp(.8, 1.2)*adv).mean()
        value = nn.functional.smooth_l1_loss(values[valid], returns[valid])
        entropy = dist.entropy().sum(-1)[decisions].mean()
        loss = policy+.5*value-.003*entropy
        optimizer.zero_grad()
        loss.backward()
        nn.utils.clip_grad_norm_(model.parameters(), .5, error_if_nonfinite=True)
        optimizer.step()
    return round(loss.item(), 6)


def save(path, data):
    tmp = path.with_suffix(".tmp")
    torch.save(data, tmp)
    os.replace(tmp, path)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--jar", default="build/workspace/stfr-workspace-21.jar")
    parser.add_argument("--java", default="java")
    parser.add_argument("--scenario")
    parser.add_argument("--trace", help="Legacy single-recording experiment only")
    parser.add_argument("--mode", choices=MODES, default="STABILITY")
    parser.add_argument("--profile", choices=PROFILES, default="QUICK")
    parser.add_argument("--target", type=float, default=0.)
    parser.add_argument("--lock", action="append", default=[])
    parser.add_argument("--variation", type=int)
    parser.add_argument("--seed", type=int, default=42)
    parser.add_argument("--workers", type=int, default=4)
    parser.add_argument("--updates", type=int)
    parser.add_argument("--device", choices=["cpu", "cuda", "auto"], default="auto")
    parser.add_argument("--out", type=Path)
    parser.add_argument("--compound", action="store_true", help="Alternate simultaneous and single interventions")
    parser.add_argument("--events", action="store_true", help="Random BF-SB interventions during each episode")
    parser.add_argument("--reference", action="store_true", help="BF-SB tracking with supervised initialization")
    parser.add_argument("--resume", action="store_true")
    parser.add_argument("--init-from", type=Path, help="Initialize a new paired run from a physical model")
    parser.add_argument("--config", type=Path, help="Physical model catalog directory")
    physics = parser.add_mutually_exclusive_group()
    physics.add_argument("--fixed-physics", action="store_true", help="Disable reaction randomization")
    physics.add_argument("--random-physics", action="store_true", help="Randomize even in EXTENDED")
    args = parser.parse_args()
    if args.init_from and (args.resume or args.trace):
        parser.error("--init-from requires a new universal run")
    if not args.trace:
        args.fixed_physics |= args.profile == "EXTENDED" and not args.random_physics
        from universal_stfr import train
        return train(args, Policy, PROFILES, rollout, update, save)
    if args.config or args.fixed_physics or args.random_physics:
        parser.error("Catalog options require training without --trace")
    args.scenario = args.scenario or "bf_sb"
    args.variation = 5 if args.variation is None else args.variation
    if args.compound:
        args.events = True
    if args.events and args.scenario != "bf_sb":
        parser.error("--events requires bf_sb")
    size, horizon, total = PROFILES[args.profile]
    if args.updates is not None:
        total = args.updates
    if total < 1 or not 0 <= args.variation <= 50 or not math.isfinite(args.target):
        parser.error("Invalid updates, variation or target")
    if args.out is None:
        args.out = Path("build/stfr-training") / args.profile.lower()
    args.out.mkdir(parents=True, exist_ok=True)
    latest = args.out/"latest.pt"
    if latest.exists() and not args.resume:
        parser.error("Use --resume or a new --out directory")
    device = args.device
    if device == "auto":
        device = "cuda" if torch.cuda.is_available() else "cpu"
    torch.set_num_threads(2)
    torch.manual_seed(args.seed)
    print("Device", device, "profile", args.profile, "episodes/update", size)
    options = dict(jar=args.jar, java=args.java, scenario=args.scenario, trace=args.trace,
                   variation=args.variation, reactors=size, workers=args.workers)
    reference = feed_targets = None
    if args.reference:
        if args.scenario != "bf_sb" or args.mode != "STABILITY":
            parser.error("--reference requires bf_sb STABILITY")
        with Workspace(**dict(options, variation=0, reactors=32), seed=args.seed) as anchor:
            reference = {}
            for k in anchor.actions:
                settings = [int(r["set."+k]) for r in anchor.rows]
                reference[k] = (min(settings), max(settings))
            if args.events:
                feed_targets = {}
                for side in anchor.actions[:6]:
                    fuel = int(anchor.rows[0]["fuel."+side])
                    if fuel >= 0:
                        feed_targets[fuel] = feed_targets.get(fuel, 0) + reference[side][0]
    with Workspace(**options, seed=args.seed) as sim:
        task = Task(sim, args.mode, args.target, args.lock, reference, feed_targets)
        config = dict(scales=task.scales, actions=sim.actions, substances=sim.substances,
                      mode=args.mode, target=args.target, locks=args.lock, profile=args.profile,
                      seed=args.seed, trace=args.trace, scenario=args.scenario, variation=args.variation)
        if args.events:
            config["events"] = True
            if args.compound:
                config["compound"] = True
            config["feed_targets"] = feed_targets
            if feed_targets:
                config["initial_fuels"] = task.initial_fuels
                config["control_rule"] = "bf_sb_paired_v1"
        model = Policy(len(task.encode(sim.rows[0])[0]), len(sim.actions)).to(device)
        if reference:
            config["reference"] = reference
            config["tracking"] = list(TRACKING)
            if not args.resume:
                warm_start(model, task, sim.rows, device)
        optimizer = torch.optim.Adam(model.parameters(), lr=3e-5 if reference else 3e-4)
        start, best = 0, -math.inf
        if args.resume:
            state = torch.load(latest, map_location="cpu", weights_only=True)
            if state["config"] != config:
                raise ValueError("Incompatible checkpoint configuration")
            model.load_state_dict(state["model"])
            optimizer.load_state_dict(state["optimizer"])
            start, best = state["update"], state["best"]
            torch.set_rng_state(state["rng"])
            if device == "cuda" and state["cuda"] is not None:
                torch.cuda.set_rng_state(state["cuda"])
            for _ in range(start):
                sim.reset([True]*size)
        for i in range(start+1, total+1):
            kind = "compound" if args.compound and i % 2 else "mixed"
            events = Schedule(size, horizon, args.seed+i, kind) if args.events else None
            batch, metrics = rollout(sim, task, model, horizon, device, events=events)
            log = dict(update=i, train=metrics, loss=update(model, optimizer, batch))
            improved = False
            if i == 1 or i == total or i % (4 if args.profile == "QUICK" else 20) == 0:
                for strategy in ("hold", "greedy"):
                    with Workspace(**options, seed=args.seed+1000003) as check:
                        length = max(120, horizon)
                        events = Schedule(size, length, args.seed+1000003,
                                          "compound" if args.compound else "mixed") if args.events else None
                        _, log[strategy] = rollout(check, task, model, length, device, strategy, events)
                score = log["greedy"]["reward"] - 10*log["greedy"]["failures"]
                improved = score > best
                best = max(score, best)
            state = dict(config=config, model=model.state_dict(), optimizer=optimizer.state_dict(),
                         update=i, best=best, rng=torch.get_rng_state(),
                         cuda=torch.cuda.get_rng_state() if device == "cuda" else None)
            if improved:
                save(args.out/"best.pt", state)
                export_policy(args.out, model, config)
            save(latest, state)
            print(json.dumps(log))
            with (args.out/"metrics.jsonl").open("a") as out:
                print(json.dumps(log), file=out)
            if "greedy" in log:
                plot(args.out)
            if i < total:
                sim.reset([True]*size)


if __name__ == "__main__":
    main()
