package fun.aloyenz.stfr.book.lesson;

import java.util.*;

import net.minecraft.util.math.BlockPos;

/** Coordinates relative to STFR center. Each run includes both machine contacts. */
final class CoolingLayout {

    enum Line {

        WATER(0x47caff),
        STEAM(0xfff3cc),
        COLD(0x50edab),
        HOT(0xff7256),
        SPENT(0xd7a6ff);
        final int color;
        Line(int color) {
            this.color = color;
        }
    }
    record Run(Line line, int phase, List<BlockPos> path) {

    }
    final List<Run> runs = new ArrayList<>();
    final Map<BlockPos, Line> pipes = new LinkedHashMap<>();
    final Set<BlockPos> contacts = new HashSet<>();

    CoolingLayout() {
        // Tanks lie along Z on the sides, along X in front of the reactor.
        run(Line.WATER, 1, -19, 0, 0, -14, 0, 0);
        run(Line.STEAM, 2, 0, 0, 14, 0, 0, 19);
        run(Line.COLD, 3, 7, 17, 0, 0, 17, 0, 0, 14, 0);
        run(Line.HOT, 4, 14, 0, 0, 19, 0, 0);
        // Heater at (19,0,21), aligned east/west. Boiler directly above.
        run(Line.HOT, 5, 21, 0, 2, 23, 0, 2, 23, 0, 18, 21, 0, 18, 21, 0, 20, 20, 0, 20);
        run(Line.COLD, 5, 18, 0, 22, 16, 0, 22, 16, 0, 2, 16, 17, 2, 9, 17, 2);
        // East-facing industrial turbine. The two pairs of side ports are at X +3 and X -1.
        run(Line.STEAM, 6, 0, 0, 21, 0, 0, 23, 4, 0, 23, 4, 0, 25);
        run(Line.STEAM, 6, 18, 1, 21, 8, 1, 21, 8, 0, 21, 8, 0, 25);
        run(Line.SPENT, 7, 4, 0, 27, 4, 0, 30, -10, 0, 30, -10, 0, 28);
        run(Line.WATER, 7, -12, 0, 26, -17, 0, 26, -17, 0, 2, -19, 0, 2);
        run(Line.WATER, 7, -17, 0, 26, -17, 0, 33, 23, 0, 33, 23, 0, 21, 23, 1, 21, 20, 1, 21);
    }

    private void run(Line line, int phase, int... xyz) {
        List<BlockPos> path = new ArrayList<>();
        BlockPos pos = new BlockPos(xyz[0], xyz[1], xyz[2]);
        path.add(pos);
        for (int i = 3; i < xyz.length; i += 3) {
            BlockPos end = new BlockPos(xyz[i], xyz[i + 1], xyz[i + 2]);
            BlockPos d = end.subtract(pos);
            int x = Integer.signum(d.getX()), y = Integer.signum(d.getY()), z = Integer.signum(d.getZ());
            if (Math.abs(x) + Math.abs(y) + Math.abs(z) != 1)
                throw new IllegalArgumentException("Diagonal duct");
            while (!pos.equals(end)) {
                pos = pos.add(x, y, z);
                path.add(pos);
            }
        }
        contacts.add(path.get(0));
        contacts.add(pos);
        for (BlockPos p : path.subList(1, path.size() - 1)) {
            Line previous = pipes.put(p, line);
            if (previous != null && previous != line)
                throw new IllegalArgumentException("Mixed duct at " + p);
        }
        runs.add(new Run(line, phase, path));
    }
}
