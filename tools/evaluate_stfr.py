"""Paired BF-SB tests without relying on the training reward."""
import argparse
import json
from pathlib import Path
import statistics

import torch

from stfr_policy import TRACKING, Task, correction
from train_stfr import Policy, inputs
from workspace_client import Workspace
from stfr_events import KINDS, PROTECTION_CASES, Schedule
from stfr_forecast import Planner


@torch.no_grad()
def measure(sim, task, model, steps, reference=None, events=None, planner=None, protect=False):
    memory = None
    samples = [[] for _ in sim.rows]
    moves = {k: 0 for k in sim.actions}
    previous_locks = None
    for step in range(steps):
        if events:
            events.apply(sim, step)
        if protect:
            locks = [task.locks.union([r["operator_lock"]] if "operator_lock" in r else []) for r in sim.rows]
            if locks != previous_locks:
                # The event transport returns a new telemetry vector without client-side metadata.
                local = [r.get("operator_lock") for r in sim.rows]
                sim.protect(locks)
                for r, key in zip(sim.rows, local):
                    if key:
                        r["operator_lock"] = key
                previous_locks = locks
        before = sim.rows
        if model is not None:
            dist, _, memory = model(*inputs(before, task, "cpu"), memory)
            choices = dist.logits.argmax(-1)[0].tolist()
            commands = [task.commands(r, a) for r, a in zip(before, choices)]
        elif reference:
            commands = []
            for row in before:
                _, masks = task.encode(row)
                bands = task.bands(row)
                desired = [1 + correction(row["set."+k], bands[k]) for k in sim.actions]
                commands.append(task.commands(row, [v if m[v] else 1 for v, m in zip(desired, masks)]))
        else:
            commands = [{} for _ in before]
        if planner and protect:
            for row, status in zip(before, sim.protection_status()):
                row["stopping"] = status["requested"] >= 0
        if planner:
            planner.choose(sim, task, commands, step)
        for seq, old, r in zip(samples, before, sim.step(commands)):
            if old["done"]:
                continue
            locked = old.get("operator_lock")
            if locked and old["set."+locked] != r["set."+locked]:
                raise RuntimeError("Operator lock violated")
            for k in moves:
                moves[k] += int(old["set."+k] != r["set."+k])
            seq.append((abs(r["caseTemperature"]-520), abs(r["coreTemperature"]/38.4e6-1)*100,
                        abs(r["pressure"]/3462669-1)*100, r["generatedHE"], r["shield"], r["pressure"], r["caseTemperature"], r["stress"]))
        if all(r["done"] for r in sim.rows):
            break
    statuses = [sim.states[int(r["state"])] for r in sim.rows]
    failures = [state not in ("ONLINE", "SHUTDOWN", "OFFLINE") for state in statuses]
    case, core, pressure, he, shield, raw_pressure, temperatures, stress = zip(*(point for seq in samples for point in seq))
    result = dict(case_mae=statistics.mean(case), final_case_mae=statistics.mean(s[-1][0] for s in samples),
                core_error_pct=statistics.mean(core), pressure_error_pct=statistics.mean(pressure),
                mean_he=statistics.mean(he), min_shield=min(shield), moves=moves,
                peak_case=max(temperatures), peak_stress=max(stress),
                min_pressure=min(raw_pressure), max_pressure=max(raw_pressure),
                failures=sum(failures), decisions=len(case))


    if protect or "SHUTDOWN" in statuses or "OFFLINE" in statuses:
        reports = sim.protection_status()
        for state, report in zip(statuses, reports):
            report["state"] = state
        result.update(offline=statuses.count("OFFLINE"), stops=reports,
                      pending=sum(r["requested"] >= 0 and r["state"] in ("ONLINE", "SHUTDOWN")
                                  for r in reports))
    if planner:
        result.update(paths=planner.paths, overrides=planner.changes)
    if events:
        result["events"] = {}
        for kind in KINDS + PROTECTION_CASES:
            group = [(s, e) for s, e in zip(samples, events.events) if e.kind == kind]
            if not group:
                continue
            result["events"][kind] = dict(
                count=len(group), failures=sum(failures[i] for i, e in enumerate(events.events) if e.kind == kind),
                final_case_mae=statistics.mean(s[-1][0] for s, e in group),
                case_mae=statistics.mean(p[0] for s, e in group for p in s),
                peak_case_error=max(p[0] for s, e in group for p in s),
                pressure_error_pct=statistics.mean(p[2] for s, e in group for p in s))
    return result


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("checkpoint", type=Path)
    parser.add_argument("--jar", default="build/workspace/stfr-workspace-21.jar")
    parser.add_argument("--java", default="java")
    parser.add_argument("--seed", type=int, default=90210)
    parser.add_argument("--reactors", type=int, default=32)
    parser.add_argument("--matrix", choices=("steady", "switch"),
                        help="All six modes per fuel family, with or without a switch")
    parser.add_argument("--steps", type=int, default=240)
    parser.add_argument("--variation", type=int, nargs="+", default=[0, 5, 10])
    parser.add_argument("--events", choices=("mixed", "compound", *KINDS, *PROTECTION_CASES))
    parser.add_argument("--forecast", action="store_true")
    parser.add_argument("--compare-guidance", action="store_true",
                        help="Compare hold, raw policy, guided policy and guided random actions every 20 ticks")
    parser.add_argument("--protect", action="store_true", help="Compare against supervised shutdown")
    parser.add_argument("--config", type=Path, help="Physical model catalog directory")
    parser.add_argument("--physics-seed", type=int, help="Test a reproducible unseen reaction catalog")
    args = parser.parse_args()
    torch.set_num_threads(2)
    state = torch.load(args.checkpoint, weights_only=True, map_location="cpu")
    cfg = state["config"]
    if cfg.get("schema") in ("universal_v1", "physical_sets_v1"):
        from universal_stfr import evaluate
        return evaluate(args, state, Policy)
    if args.config or args.physics_seed is not None or args.matrix or args.compare_guidance:
        parser.error("Catalog options require a physical model")
    if cfg["mode"] != "STABILITY" or cfg["scenario"] != "bf_sb" or args.steps <= 0:
        parser.error("Expected BF-SB STABILITY and positive --steps")
    if "reference" in cfg and cfg.get("tracking") != list(TRACKING):
        parser.error("Checkpoint uses incompatible reference features")
    options = dict(jar=args.jar, java=args.java, trace=cfg["trace"], scenario=cfg["scenario"],
                   seed=args.seed, reactors=args.reactors, workers=4)
    for variation in args.variation:
        report = dict(update=state["update"], seed=args.seed, variation=variation,
                      reactors=args.reactors, steps=args.steps)
        if args.events:
            report["schedule"] = args.events
        strategies = ["hold"]
        if "reference" in cfg:
            strategies.append("restore")
        if cfg.get("feed_targets"):
            strategies.append("adaptive")
        strategies.append("model")
        if args.forecast:
            if not cfg.get("feed_targets"):
                parser.error("--forecast requires an adaptive BF-SB checkpoint")
            strategies.append("forecast")
        if args.protect:
            strategies.append("protected")
        for strategy in strategies:
            with Workspace(**options, variation=variation) as sim:
                task = Task(sim, cfg["mode"], cfg["target"], cfg["locks"], cfg.get("reference"),
                            cfg.get("feed_targets") if strategy in ("model", "adaptive", "forecast", "protected") else None)
                if task.feed_targets and (cfg.get("initial_fuels") != task.initial_fuels
                                          or cfg.get("control_rule") != "bf_sb_paired_v1"):
                    raise ValueError("Incompatible BF-SB controller or capsule layout")
                if (sim.actions != cfg["actions"] or sim.substances != cfg["substances"]
                        or list(task.scales.items()) != list(cfg["scales"].items())):
                    raise ValueError("Incompatible workspace schema")
                model = None
                if strategy in ("model", "forecast", "protected"):
                    model = Policy(len(task.encode(sim.rows[0])[0]), len(sim.actions))
                    model.load_state_dict(state["model"])
                    model.eval()
                report[strategy] = measure(sim, task, model, args.steps,
                                           cfg.get("reference") if strategy in ("restore", "adaptive") else None,
                                           Schedule(args.reactors, args.steps, args.seed, args.events)
                                           if args.events else None,
                                           Planner(args.reactors) if args.forecast and strategy in ("forecast", "protected") else None,
                                           protect=strategy == "protected")
        print(json.dumps(report), flush=True)


if __name__ == "__main__":
    main()
