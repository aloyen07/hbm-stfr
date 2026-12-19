"""Small standard-library client for STFR binary protocol 1. No Python required for the JAR itself."""
import argparse
import json
import struct
import subprocess


class Workspace:
    def __init__(self, jar, scenario=None, reactors=4, workers=2, java="java", config=None,
                 trace=None, frame="random", variation=0, seed=1):
        if scenario is None:
            if trace is not None:
                raise ValueError("A trace requires a scenario for the capsule layout")
            scenario = "dd_nominal"
        # Unified VM logging arrived after Java 8. Keep diagnostics off the binary channel.
        command = [java, "-XX:+IgnoreUnrecognizedVMOptions", "-XX:-UsePerfData", "-Xlog:all=warning:stderr", "-cp", str(jar), "fun.aloyenz.stfr.ai.workspace.WorkspaceMain",
                   "--mode", "training", "--scenario", str(scenario),
                   "--reactors", str(reactors), "--workers", str(workers)]
        if config is not None:
            command.extend(["--config", str(config)])
        if trace is not None:
            command.extend(["--trace", str(trace), "--frame", str(frame),
                            "--variation", str(variation), "--seed", str(seed)])
        self.process = subprocess.Popen(command, stdin=subprocess.PIPE, stdout=subprocess.PIPE)
        try:
            magic, version, self.count = self._unpack("III")
            if (magic, version, self.count) != (0x53544652, 1, reactors):
                raise ValueError(f"Unexpected STFR greeting {magic:08x} {version} {self.count}, expected {reactors} rows")
            self.actions, self.fields, self.substances, self.states = [self._names() for _ in range(4)]
            self._receive()
        except BaseException:
            self.close()
            raise

    def _read(self, size):
        data = self.process.stdout.read(size)
        if len(data) != size:
            raise EOFError("STFR workspace closed the stream")
        return data

    def _unpack(self, fmt):
        packet = struct.Struct(">" + fmt)
        return packet.unpack(self._read(packet.size))

    def _names(self):
        return [self._read(self._unpack("I")[0]).decode("utf8") for _ in range(self._unpack("I")[0])]

    def _receive(self):
        packet = struct.Struct(">?%df" % len(self.fields))
        data = self._read(packet.size * self.count)
        self.rows = [dict(zip(("done", *self.fields), row)) for row in packet.iter_unpack(data)]
        return self.rows

    def _send(self, data):
        self.process.stdin.write(data)
        self.process.stdin.flush()
        return self._receive()

    def step(self, settings, ticks=5):
        """One dictionary per reactor. Unspecified controls keep their current setting."""
        if len(settings) != self.count or not 1 <= ticks <= 1200:
            raise ValueError("Expected one action per reactor and 1..1200 ticks")
        data = bytearray(struct.pack(">BI", 1, ticks))
        for changes, row in zip(settings, self.rows):
            if changes.keys() - set(self.actions):
                raise ValueError("Unknown action")
            for key in self.actions:
                value = changes.get(key, row["set." + key])
                if int(value) != value or not (-100 if key == "offset" else 0) <= value <= (1 if key == "heater" else 100):
                    raise ValueError(key)
                data.extend(struct.pack(">h", int(value)))
        return self._send(data)

    def forecast(self, candidates, detailed=False):
        """One list of up to eight target dictionaries per row. No clock advance."""
        if len(candidates) != self.count:
            raise ValueError("Expected one candidate list per reactor")
        packet = bytearray([9 if detailed else 4])
        for row, paths in zip(self.rows, candidates):
            if len(paths) > 8:
                raise ValueError("Maximum eight forecasts per reactor")
            packet.append(len(paths))
            for path in paths:
                if path.keys() - set(self.actions):
                    raise ValueError("Unknown forecast control")
                for key in self.actions:
                    value = path.get(key, row["set."+key])
                    if int(value) != value or not (-100 if key == "offset" else 0) <= value <= (1 if key == "heater" else 100):
                        raise ValueError(key)
                    packet.extend(struct.pack(">h", int(value)))
        self.process.stdin.write(packet)
        self.process.stdin.flush()
        if detailed:
            keys = ("done", *self.fields)
            point = struct.Struct(">" + str(len(keys)) + "f")
            raw = self._read(2*sum(map(len, candidates))*point.size)
            values = point.iter_unpack(raw)
            return [[[dict(zip(keys, next(values))) for _ in range(2)]
                     for _ in paths] for paths in candidates]
        fields = ("caseTemperature", "coreTemperature", "pressure", "shield", "stress", "generatedHE", "done")
        return [[[dict(zip(fields, self._unpack("7f"))) for _ in range(5)]
                 for _ in paths] for paths in candidates]

    def events(self, commands):
        """Apply one external scenario command per row, or an empty string to skip."""
        if len(commands) != self.count:
            raise ValueError("Expected one command per reactor")
        packet = bytearray([3])
        for command in commands:
            data = command.encode("ascii")
            if len(data) > 65535 or 0 in data:
                raise ValueError("Invalid event command")
            packet.extend(struct.pack(">H", len(data)))
            packet.extend(data)
        return self._send(packet)

    def protect(self, locks=None):
        """Arm automatic protection or update a row's operator locks."""
        if locks is None:
            locks = [()] * self.count
        masks = [sum(1 << self.actions.index(key) for key in set(keys)) for keys in locks]
        return self.events([f"protect {mask}" for mask in masks])

    def protection_status(self):
        self.process.stdin.write(bytes([5]))
        self.process.stdin.flush()
        result = []
        for _ in range(self.count):
            reason, blocker, requested, started = self._read(self._unpack("H")[0]).decode().split()
            result.append(dict(reason=reason, blocker=blocker, requested=int(requested), started=int(started)))
        return result

    def catalog(self):
        """Exact resolved parameters used by the running simulator (operation 7)."""
        self.process.stdin.write(bytes([7]))
        self.process.stdin.flush()
        return json.loads(self._read(self._unpack("I")[0]))

    def scenarios(self, configs, reactions=None):
        """Replace rows with validated scenario objects. None preserves a row."""
        if len(configs) != self.count:
            raise ValueError("Expected one scenario per reactor")
        packet = bytearray([6 if reactions is None else 8])
        if reactions is not None:
            if None in configs:
                raise ValueError("Changing physics requires a full reset")
            payload = json.dumps(reactions, allow_nan=False, separators=(",", ":")).encode()
            if len(payload) > 16*1024*1024:
                raise ValueError("Reaction catalog too large")
            packet.extend(struct.pack(">I", len(payload)))
            packet.extend(payload)
        for config in configs:
            data = b"" if config is None else json.dumps(config, allow_nan=False).encode("ascii")
            if len(data) > 65535:
                raise ValueError("Scenario too large")
            packet.extend(struct.pack(">H", len(data)))
            packet.extend(data)
        return self._send(packet)

    def reset(self, mask):
        if len(mask) != self.count:
            raise ValueError("Expected one reset flag per reactor")
        return self._send(bytes([2, *map(bool, mask)]))

    def close(self):
        try:
            self.process.stdin.close()
            self.process.stdout.close()
            self.process.wait(timeout=5)
        except (BrokenPipeError, subprocess.TimeoutExpired):
            self.process.kill()
            self.process.wait()

    def __enter__(self):
        return self

    def __exit__(self, *_):
        self.close()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description="Exercise the STFR workspace binary interface")
    parser.add_argument("jar")
    parser.add_argument("--java", default="java")
    args = parser.parse_args()
    with Workspace(args.jar, scenario="dt_fusion", java=args.java) as sim:
        initial = sim.rows
        batch = sim.step([{"north": 33}, {}, {"heater": 1}, {}], 21)
        assert batch[0]["set.north"] == 33 and batch[1]["set.north"] == 28
        assert batch[2]["set.heater"] == 1 and batch[0]["tick"] == 21
        assert sim.reset([False, True, False, True]) == [batch[0], initial[1], batch[2], initial[3]]
        print("PASS binary IPC,", len(sim.actions), "controls,", len(sim.fields), "observations")
