"""Portable FP32 policy weights and a dependency-free SVG of training progress."""
import json
import os
import struct


def export_policy(directory, model, config):
    # Dense weights are [out, in]. PyTorch GRU gate order is reset, update, new.
    tensors = []
    offset = 0
    for name, value in model.state_dict().items():
        if name.startswith("critic."):
            continue
        data = value.detach().cpu().contiguous().numpy().astype(">f4").tobytes()
        tensors.append((dict(name=name, shape=list(value.shape), offset=offset), data))
        offset += len(data)
    header = dict(version=1, config=config, tensors=[t[0] for t in tensors],
                  gate_order="rzn", interval=5, dtype="float32-be")
    metadata = json.dumps(header, separators=(",", ":")).encode()
    tmp = directory/"policy.tmp"
    with tmp.open("wb") as file:
        file.write(struct.pack(">4sI", b"STFR", len(metadata)))
        file.write(metadata)
        for _, data in tensors:
            file.write(data)
    os.replace(tmp, directory/"policy.bin")


def plot(directory):
    rows = [json.loads(line) for line in (directory/"metrics.jsonl").read_text().splitlines()]
    points = {k: [(r["update"], r[k]["reward"]) for r in rows if k in r]
              for k in ("train", "hold", "greedy")}
    ys = [y for series in points.values() for _, y in series]
    lo, hi = min(ys)-.05, max(ys)+.05
    end = rows[-1]["update"]
    with (directory/"reward.svg").open("w") as out:
        print('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 760 320">'
              '<rect width="760" height="320" fill="#121d28"/>'
              '<g font-family="sans-serif" font-size="13" fill="#eee">', file=out)
        for i in range(5):
            y = 44+56*i
            print(f'<path d="M66 {y}h660" stroke="#334251"/>'
                  f'<text x="6" y="{y+4}">{hi-(hi-lo)*i/4:.2f}</text>', file=out)
        for i, (name, color) in enumerate(zip(points, ("#79baff", "#ffcb70", "#6aefbe"))):
            line = " ".join(f"{66+660*x/end:.1f},{44+224*(hi-y)/(hi-lo):.1f}" for x,y in points[name])
            print(f'<text x="{80+160*i}" y="24" fill="{color}">{name}</text>'
                  f'<polyline points="{line}" fill="none" stroke="{color}" stroke-width="2"/>', file=out)
        print(f'<text x="65" y="302">Mean reward per decision</text>'
              f'<text x="585" y="302">PPO updates: {end}</text></g></svg>', file=out)


def paired_summary(rows, baseline):
    """Aggregate only matched scenarios. A mean alone hides regressions on rare fuels."""
    import statistics
    keys = ("row", "seed", "physics_seed", "source", "destination", "mode", "coolant", "fault")
    if not rows or len(rows) != len(baseline) or any(
            a[k] != b[k] for a, b in zip(rows, baseline) for k in keys):
        raise ValueError("Mismatched comparison rows")
    deltas = [a["reward"]-b["reward"] for a, b in zip(rows, baseline)]
    return dict(count=len(rows), reward=statistics.mean(r["reward"] for r in rows),
                delta=statistics.mean(deltas), wins=sum(d > 1e-8 for d in deltas),
                losses=sum(d < -1e-8 for d in deltas), failures=sum(r["failed"] for r in rows),
                shield=min(r["min_shield"] for r in rows), he=statistics.mean(r["he"] for r in rows),
                accepted=sum(r["accepted"] for r in rows), proposals=sum(r["proposals"] for r in rows))
