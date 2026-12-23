package fun.aloyenz.stfr.client.render.core;

import static fun.aloyenz.stfr.reactor.physics.StfrTurbineOverheat.*;

import java.util.Random;

import fun.aloyenz.stfr.reactor.physics.StfrTurbineOverheat;

final class StfrOverheatPulse {

    private static final double AMPLITUDE = .09;
    private static final double[] OFFSETS = buildOffsets();

    private StfrOverheatPulse() {
    }

    static double radius(double tick) {
        double base = StfrTurbineOverheat.radius(tick);
        if (tick < LIGHTNING || tick >= GROWTH)
            return base;
        int index = (int) tick - LIGHTNING;
        double fraction = tick - Math.floor(tick);
        return base * (1 + OFFSETS[index] + fraction * (OFFSETS[index + 1] - OFFSETS[index]));
    }

    private static double[] buildOffsets() {
        // Keep playback identical across clients, frame rates and save reloads.
        Random random = new Random(0x53544652L);
        double[] offsets = new double[GROWTH - LIGHTNING + 1];
        int impact = LOCKOUT - LIGHTNING;
        oscillate(offsets, random, 0, impact - 1, -.05);
        offsets[impact] = AMPLITUDE;
        oscillate(offsets, random, impact, offsets.length - 1, 0);
        return offsets;
    }

    private static void oscillate(double[] offsets, Random random, int start, int end, double last) {
        while (start < end) {
            int next = Math.min(end, start + 2 + random.nextInt(6));
            double peak = AMPLITUDE * (.25 + .75 * random.nextDouble());
            double target = next == end ? last : offsets[start] > 0 ? -peak : peak;
            for (int i = start + 1; i <= next; i++) {
                double t = (double) (i - start) / (next - start);
                offsets[i] = offsets[start] + (target - offsets[start]) * t * t * (3 - 2 * t);
            }
            start = next;
        }
    }
}
