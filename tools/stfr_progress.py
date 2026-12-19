"""Dependency-free terminal progress, with occasional lines for redirected logs."""
import shutil
import sys
import time


def duration(seconds):
    minutes, seconds = divmod(int(seconds), 60)
    hours, minutes = divmod(minutes, 60)
    return f"{hours:02}:{minutes:02}:{seconds:02}"


class Progress:
    def __init__(self, total, interval=20):
        self.interval = interval
        self.total = total
        self.tty = sys.stderr.isatty()
        self.last = -1e9
        self.phase = ""

    def begin(self, start):
        self.start = start
        self.started = time.monotonic()
        self.check_seconds = 0.
        self.check_count = 0

    def checked(self):
        self.check_seconds += time.monotonic()-self.check_start
        self.check_count += 1

    def show(self, phase, done, total, info="", force=False):
        now = time.monotonic()
        if not force and phase == self.phase and now-self.last < (.5 if self.tty else 20):
            return
        if phase == "Проверка" and self.phase != phase:
            self.check_start = now
        self.phase, self.last = phase, now
        n = int(20*done/total)
        line = f"{phase} [{'#'*n}{'-'*(20-n)}] {done/total:6.2%} {int(done)}/{total}"
        if phase == "PPO" and done > self.start:
            remaining = (now-self.started-self.check_seconds)*(total-done)/(done-self.start)
            if self.check_count:
                checks = (total-1)//self.interval - int(done)//self.interval + 1 if done < total else 0
                remaining += checks*self.check_seconds/self.check_count
            line += f" ETA {duration(remaining)}"
        line += " " + info
        if self.tty:
            line = line[:max(1, shutil.get_terminal_size().columns-1)]
        print(("\r\033[K" if self.tty else "") + line,
              end="" if self.tty else "\n", file=sys.stderr, flush=True)

    def finish(self):
        if self.tty:
            print(file=sys.stderr)
