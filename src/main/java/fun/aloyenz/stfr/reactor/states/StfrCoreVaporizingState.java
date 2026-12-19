package fun.aloyenz.stfr.reactor.states;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.world.World;

import fun.aloyenz.stfr.reactor.StfrReactor.RunState;
import fun.aloyenz.stfr.reactor.effects.StfrSteamJets;
import fun.aloyenz.stfr.reactor.physics.StfrTurbineOverheat;

public final class StfrCoreVaporizingState {

    public static final int BEAMS_RED = 16, SURGE = 300, STEAM = 343, PURGE = 686, COLLAPSE = 943, SHIELD_END = 999,
            IMPACT = 1008, MUSIC_END = 1200, END = 1600;
    private static final int[] BREAKS = {PURGE, 761, 825, 868, 911, COLLAPSE};
    private static final EnumFacing[] SIDES = {EnumFacing.NORTH, EnumFacing.SOUTH, EnumFacing.WEST, EnumFacing.EAST,
            EnumFacing.DOWN, EnumFacing.UP};

    public static int remainingRotors(double tick) {
        int remaining = 0;
        for (int time : BREAKS)
            if (tick < time)
                remaining++;
        return remaining;
    }

    public static double afterglow(double tick) {
        if (tick < IMPACT || tick >= END)
            return 0;
        double t = (tick - IMPACT) / (END - IMPACT);
        return (1 - t) * (1 - .5 * t);
    }

    public static double formation(double tick) {
        double t = Math.max(0, Math.min(1, (tick - BEAMS_RED) / (SURGE - BEAMS_RED)));
        return t * t * (3 - 2 * t);
    }

    public static double collapse(double tick) {
        double t = Math.max(0, Math.min(1, (tick - COLLAPSE) / (SHIELD_END - COLLAPSE)));
        return t * t * (3 - 2 * t);
    }

    /** Clear the sightline before the last rotor detaches, including steam already in flight. */
    public static double steamClearance(double tick) {
        double t = Math.max(0, Math.min(1, (tick - COLLAPSE + 32) / 32));
        return t * t * (3 - 2 * t);
    }

    public static double coreRadius(double tick) {
        if (tick >= IMPACT)
            return 0;
        double loss = Math.max(0, Math.min(1, (tick - PURGE) / (COLLAPSE - PURGE)));
        return .94 - .24 * loss - .2 * collapse(tick);
    }

    public static double light(double tick) {
        return formation(tick) * (1 - collapse(tick)) * (.47 + .065 * Math.sin(tick * .4) + .2 * disruption(tick));
    }

    public static double disruption(double tick) {
        for (int time : BREAKS)
            if (tick >= time && tick < time + 12)
                return 1 - (tick - time) / 12;
        return 0;
    }

    private static final String TEXT = "message.hbmstfr.scene.core_vaporizing.";

    private StfrCoreVaporizingState() {
    }

    static void enter(StfrEmergencyController c, World world) {
        c.r.core().eventShield(0);
        c.music(world, "music.carpenter_brut_hang_em_all", 10, 1);
        announce(c, world, "start", 1);
    }

    static void tick(StfrEmergencyController c, World world, int tick) {
        int rotors = remainingRotors(tick);
        c.r.emergencyTick(tick, rotors > 0 ? StfrTurbineOverheat.MAX_SPEED : 0);
        if (rotors > 0)
            StfrTurbineOverheatState.runningRotors(c, world, rotors);
        else if (tick == COLLAPSE)
            StfrTurbineOverheatState.stopRunningRotors(c, world);
        c.r.emergencyStopOutput();
        c.r.core().eventShield(0);
        if (tick < MUSIC_END)
            c.resumeMusic(world);

        switch (tick) {
            case 100 -> announce(c, world, "evacuate", 3);
            case SURGE -> c.surge(world);
            case STEAM -> {
                c.r.failure().shake(world, 256, SHIELD_END - STEAM, 120, 15, true);
                c.sound(world, "vapor_steam", 5, 1F);
                c.r.failure().shake(world, 128, 12, 180, 22);
            }

            case COLLAPSE -> c.r.failure().fadeShake(world, 256, SHIELD_END - COLLAPSE);
            case IMPACT -> {
                c.r.failure().crashMainframes(world, 1300);
                c.r.core().deactivate();
                c.r.failure().blastDamage(world, c.r.center, 8F);
                c.r.emitVaporizingRadiation(world, 12);
                c.burst(world, false);
                c.particles(world, c.r.center, EnumParticleTypes.SMOKE_LARGE, 180, 3, .14);
            }
            case MUSIC_END -> c.finishMusic();
            case END -> {
                c.r.emergencyEnter(world, RunState.OFFLINE);
                c.r.requestUnlock();
                return;
            }
            default -> {
            }
        }

        for (int i = 0; i < BREAKS.length; i++) {
            int remaining = BREAKS[i] - tick;
            if (remaining > 0 && remaining <= 18 && tick % 2 == 0)
                c.particles(world, c.r.center.offset(SIDES[i], 9), EnumParticleTypes.FIREWORKS_SPARK, 18, 1, .2);
            if (remaining == 0)
                eject(c, world, SIDES[i]);
        }
        if (tick >= STEAM && tick < SHIELD_END + StfrSteamJets.LIFE)
            c.r.vaporizingSteam(world, tick);
        if (tick >= PURGE && tick < IMPACT)
            c.r.core().purge(.04);
        if (tick >= STEAM && tick < IMPACT && (tick - STEAM) % 100 == 0)
            c.r.emitVaporizingRadiation(world, 3 + (tick - STEAM) / 200D);
        if (tick >= IMPACT && tick < MUSIC_END && tick % 5 == 0)
            c.particles(world, c.r.center, EnumParticleTypes.SMOKE_LARGE, 1 + (MUSIC_END - tick) / 12, 2.7, .05);
    }

    private static void eject(StfrEmergencyController c, World world, EnumFacing side) {
        c.r.ejectVaporizingSection(world, side);
        c.rotorExplosion(world, side, true);
    }

    private static void announce(StfrEmergencyController c, World world, String line, int severity) {
        c.broadcast(world, "", line, severity, TEXT + line);
    }
}
