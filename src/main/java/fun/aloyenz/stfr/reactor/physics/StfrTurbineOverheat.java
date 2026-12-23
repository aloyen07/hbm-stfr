package fun.aloyenz.stfr.reactor.physics;

import java.util.Random;

import fun.aloyenz.stfr.structure.StfrStructureTemplate;

/** Scene clock shared by authoritative damage and client animation. */
public final class StfrTurbineOverheat {

    public static final double CASE_THRESHOLD = 5000;
    public static final int ROTORS_STOP = 120, BACKUP = 380, RESERVE = 572, SHIELD_LOST = 657;
    public static final int RECOVERY = 764, ARC = 1340, VENT = 1724, NOMINAL = 2108, RELAPSE = 2300;
    public static final int VENT_WARNING = VENT - 20, VENT_END = VENT + 90;
    public static final int MOTOR_CHARGE = NOMINAL - 135, ELECTRIC_CHARGE = NOMINAL - 120;
    public static final int ANALYSIS = 1820, EMP = 1960, STABILIZATION_SIGNS = NOMINAL + 70;
    public static final int ARC_DURATION = 50, LIGHTNING = 3068, LOCKOUT = 3260;
    public static final int RED_LIGHT = 3360, GROWTH = 3452, FOUR_BLOCKS = 3540;
    public static final int DEBRIS = 3644, TEN_BLOCKS = 3836, FULL_SIZE = 4028, DETONATION = 4220;

    public static final int SIREN = GROWTH;
    public static final int MAX_SPEED = 600;

    private StfrTurbineOverheat() {
    }

    public static boolean nominal(double tick) {
        return tick >= NOMINAL && tick < RELAPSE;
    }

    public static int arcMask(int seed, int tick) {
        boolean multiple = tick >= RELAPSE - 30;
        int start = multiple ? RELAPSE : ARC;
        if (tick < start - 30 || tick >= start + ARC_DURATION)
            return 0;
        Random random = new Random(seed ^ start);
        int count = multiple ? 2 + random.nextInt(4) : 1;
        int mask = 0;
        while (Integer.bitCount(mask) < count)
            mask |= 1 << random.nextInt(6);
        return mask;
    }

    public static boolean sirenDue(int tick) {
        return tick >= SIREN && tick < DETONATION && (tick - SIREN) % 253 == 0;
    }

    public static boolean canRecover(int tick) {
        return tick >= RECOVERY && tick < LOCKOUT;
    }

    public static int countdownSeconds(int tick) {
        int remaining = LOCKOUT - tick;
        return canRecover(tick) && remaining % (30 * 20) == 0 ? remaining / 20 : 0;
    }

    public static double progress(double tick, int from, int to) {
        return Math.max(0, Math.min(1, (tick - from) / (to - from)));
    }

    public static double radius(double tick) {
        if (tick < FOUR_BLOCKS)
            return .94 + 1.06 * progress(tick, GROWTH, FOUR_BLOCKS);
        if (tick < DEBRIS)
            return 2 + .5 * progress(tick, FOUR_BLOCKS, DEBRIS);
        if (tick < TEN_BLOCKS)
            return 2.5 + 2.5 * progress(tick, DEBRIS, TEN_BLOCKS);
        return 5 + (StfrStructureTemplate.SIZE / 2D - 5) * progress(tick, TEN_BLOCKS, FULL_SIZE);
    }

    public static int rotorSpeed(int tick, int initialSpeed) {
        if (tick < ROTORS_STOP)
            return (int) Math.round(initialSpeed * (1 - progress(tick, 0, ROTORS_STOP)));
        if (tick < RESERVE || tick >= LOCKOUT)
            return 0;
        if (tick < SHIELD_LOST)
            return (int) Math.round(35 * progress(tick, RESERVE, SHIELD_LOST));
        if (tick < RECOVERY)
            return 35;
        return (int) Math.round(35 + (MAX_SPEED - 35) * progress(tick, RECOVERY - 1, RECOVERY + 5));
    }

    public static boolean reserveBeams(double tick) {
        return tick >= RESERVE && tick < LOCKOUT;
    }

    public static double backgroundVibration(double tick) {
        if (tick < SHIELD_LOST || nominal(tick))
            return 0;
        if (tick < NOMINAL)
            return .065 + .28 * progress(tick, NOMINAL - 48, NOMINAL);
        return .065 + .58 * progress(tick, DEBRIS, DEBRIS + 60);
    }

    public static int restartTick(long center, int side) {
        return RESERVE + new Random(center ^ (side + 1L) * 0x9E3779B97F4A7C15L).nextInt(45);
    }

    public static int restartMode(long center, int side) {
        return new Random(~center ^ (side + 1L) * 0x9E3779B97F4A7C15L).nextInt(3);
    }

    /** Per-rotor animation layered on top of the common angle during reserve startup. */
    public static double restartAngle(long center, int side, double tick) {
        if (tick < RESERVE || tick >= SHIELD_LOST)
            return 0;
        double elapsed = tick - restartTick(center, side);
        double commonTime = tick - RESERVE;
        double commonAngle = .035 * commonTime * commonTime / (2 * (SHIELD_LOST - RESERVE));
        double settle = progress(tick, SHIELD_LOST - 55, SHIELD_LOST);
        double angle = 0;
        if (elapsed > 0) {
            int mode = restartMode(center, side);
            double speedTime = Math.max(0, elapsed - 20);
            angle = switch (mode) {
                case 0 -> -.75 * Math.sin(Math.min(60, elapsed) * Math.PI / 60) + .035 * Math.max(0, elapsed - 60);
                case 1 ->
                    .014 * Math.min(20, elapsed) + .018 * Math.sin(speedTime * .8) + .035 * Math.max(0, elapsed - 45);
                default -> .035 * elapsed + .08 * Math.sin(elapsed * 1.3) * Math.exp(-elapsed / 35);
            };
        }
        return (angle - commonAngle) * (1 - settle);
    }
}
