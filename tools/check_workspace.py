"""Cross-check the packaged binary training API across JVMs and worker counts."""
import argparse
import math
from workspace_client import Workspace


def check(args, scenario, **episode):
    with Workspace(args.jar8, scenario, 4, 1, args.java8, **episode) as a, Workspace(
            args.jar21, scenario, 4, 3, args.java21, **episode) as b:
        if (a.actions, a.fields, a.substances, a.states) != (b.actions, b.fields, b.substances, b.states):
            raise ValueError(f"{scenario}: incompatible schemas")
        for step in range(33):
            for index, (left, right) in enumerate(zip(a.rows, b.rows)):
                for key in left:
                    if not math.isclose(left[key], right[key], abs_tol=1e-6, rel_tol=1e-6):
                        raise ValueError(f"{scenario} step {step} row {index} {key}: {left[key]} != {right[key]}")
            if step == 32:
                break
            if step in (8, 24):
                mask = [False, True, False, True]
                for sim in (a, b):
                    before = sim.rows
                    after = sim.reset(mask)
                    for i, reset in enumerate(mask):
                        if (after[i]["tick"] != 0 if reset else after[i] != before[i]):
                            raise ValueError(f"{scenario}: incorrect selective reset of row {i}")
            else:
                actions = [{"flow": (step * 5 + i * 19) % 101, "heater": i % 2,
                            "offset": 60 - i * 10} for i in range(4)]
                for sim in (a, b):
                    sim.step(actions, 10)
        for sim in (a, b):
            # Forecast slews by one unit every five ticks. Test a single increment.
            targets = [{} if row["done"] else {"flow": row["set.flow"] + (1 if row["set.flow"] < 100 else -1)}
                       for row in sim.rows]
            predicted = sim.forecast([[target] for target in targets], detailed=True)
            for point in range(2):
                rows = sim.step(targets if point == 0 else [{} for _ in targets], 20)
                for i, row in enumerate(rows):
                    for key, value in predicted[i][0][point].items():
                        if not math.isclose(value, row[key], abs_tol=1e-6, rel_tol=1e-6):
                            raise ValueError(f"{scenario} forecast +{20*(point+1)} row {i} "
                                             f"{key}: {value} != {row[key]}")
        print(f"PASS {scenario}, {len(a.fields)} observations per reactor, forecasts +20/+40")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("jar8")
    parser.add_argument("jar21")
    parser.add_argument("--java8", required=True)
    parser.add_argument("--java21", required=True)
    parser.add_argument("--bf-sb-trace", help="Additional BF-SB recording for randomized reset checks")
    options = parser.parse_args()
    for preset in ("dd_nominal", "bf_sb", "d_he3", "cooling_failure", "stabilizer_loss"):
        check(options, preset)
    if options.bf_sb_trace:
        check(options, "bf_sb", trace=options.bf_sb_trace, frame="random", variation=5, seed=10)
