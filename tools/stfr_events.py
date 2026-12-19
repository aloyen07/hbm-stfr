"""Reproducible external interventions at five-tick decision boundaries."""
from dataclasses import dataclass
import random

KINDS = ("cooling", "eject", "swap", "lock", "manual")
PROTECTION_CASES = ("blackout", "transient", "operator")


@dataclass(frozen=True)
class Event:
    kind: str
    start: int
    end: int
    side: str
    value: int


class Schedule:
    def __init__(self, count, steps, seed, kind="mixed"):
        if steps < 20:
            raise ValueError("Dynamic episodes require at least 20 decisions")
        self.secondary = None
        if kind == "compound":
            self.secondary = Schedule(count, steps, seed+7919, "cooling")
        rng = random.Random(seed)
        self.events = []
        self.saved = {}
        for i in range(count):
            name = KINDS[(i+seed) % len(KINDS)] if kind == "mixed" else kind
            if self.secondary:
                name = KINDS[1+(seed+i) % (len(KINDS)-1)]
            start = rng.randint(steps//8, steps//4)
            end = start + rng.randint(steps//6, steps//3)
            side = rng.choice(("north", "south", "west", "east"))
            value = rng.randint(40, 50) if name == "manual" else rng.randint(10, 20)
            self.events.append(Event(name, start, end, side, value))
            if self.secondary:
                other = self.secondary.events[i]
                self.secondary.events[i] = Event("cooling", start, start+other.end-other.start, side, 0)

    def apply(self, sim, step):
        if self.secondary:
            self.secondary.apply(sim, step)
        # A complete cooling outage drains the remaining water and interrupts both supplies.
        for command in ("waterIn 0", "water 0"):
            changes = [command if step == e.start and e.kind in ("blackout", "transient") else ""
                       for e in self.events]
            if any(changes):
                sim.events(changes)
        restore = ["waterIn 3600000" if e.kind == "transient" and step == e.start+6 else ""
                   for e in self.events]
        if any(restore):
            sim.events(restore)
        commands = [""]*len(self.events)
        for i, (row, event) in enumerate(zip(sim.rows, self.events)):
            if row["done"]:
                continue
            side = event.side
            if step == event.start:
                if event.kind in ("cooling", "blackout", "transient"):
                    commands[i] = "pumpBudget 0"
                elif event.kind == "operator":
                    commands[i] = "requestStop"
                elif event.kind in ("eject", "swap"):
                    original = sim.substances[int(row["fuel."+side])]
                    self.saved[i] = f'fuel {side} {original} {int(row["amount."+side])}'
                    other = "balefire" if original == "schrabidium" else "schrabidium"
                    commands[i] = f"eject {side}" if event.kind == "eject" else f"fuel {side} {other} 100000"
                elif event.kind == "manual":
                    commands[i] = f"suppression {event.value}"
                elif event.kind == "lock":
                    commands[i] = f"input {side} {event.value}"
            elif event.kind == "transient" and step == event.start+6:
                commands[i] = "pumpBudget 1000000"
            elif step == event.end:
                if event.kind == "cooling":
                    commands[i] = "pumpBudget 1000000"
                elif event.kind in ("eject", "swap"):
                    commands[i] = self.saved[i]
        if any(commands):
            sim.events(commands)
        for row, event in zip(sim.rows, self.events):
            if event.kind == "lock" and event.start <= step < event.end:
                row["operator_lock"] = event.side
