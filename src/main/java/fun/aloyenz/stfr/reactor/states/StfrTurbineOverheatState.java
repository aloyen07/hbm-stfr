package fun.aloyenz.stfr.reactor.states;

import static fun.aloyenz.stfr.reactor.StfrReactor.RunState.CORE_VAPORIZING;
import static fun.aloyenz.stfr.reactor.StfrReactor.RunState.TURBINE_OVERHEAT;
import static fun.aloyenz.stfr.reactor.physics.StfrTurbineOverheat.*;

import java.util.Random;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;

import fun.aloyenz.stfr.block.STFRBlocks;
import fun.aloyenz.stfr.network.packet.StfrCoreFlashPacket;
import fun.aloyenz.stfr.network.packet.StfrVoicePacket;
import fun.aloyenz.stfr.reactor.effects.StfrEmergencyEffects;
import fun.aloyenz.stfr.reactor.effects.StfrRotorArc;
import fun.aloyenz.stfr.reactor.world.StfrAdvancements;
import fun.aloyenz.stfr.sound.StfrSceneSounds;
import fun.aloyenz.stfr.structure.StfrRadialSymmetry;

final class StfrTurbineOverheatState {

    private static final String TRACK = "music.alexandr_zhelanov_soul_ripper";
    private static final String ROTOR_SOUND = "rumbling";
    private static final String TEXT = "message.hbmstfr.scene.turbine_overheat.";

    private StfrTurbineOverheatState() {
    }

    static void enter(StfrEmergencyController c, World world) {
        StfrAdvancements.grant(world, c.r.center, "turbine_overheat");
        c.arcSeed = world.rand.nextInt();
        c.overheatRotorSpeed = c.r.rotorVelocity();
        c.rotorSoundAge = 0;
        c.r.failure().crashMainframes(world, RESERVE);
        c.music(world, TRACK, 16, 1);
        c.burst(world);
        if (c.overheatRotorSpeed > 0)
            c.sound(world, ROTOR_SOUND, SoundCategory.AMBIENT, 3, .8F);
        c.r.failure().shake(world, 128, 259, 100, 10);
    }

    static void tick(StfrEmergencyController c, World world, int tick) {
        c.r.emergencyTick(tick, rotorSpeed(tick, c.overheatRotorSpeed));
        c.r.emergencyStopOutput();
        c.r.failure().decayBroadcastLoad(world);
        if (tick < DETONATION) {
            // Saves made during an older version of the scene may reference a retired track.
            if (!c.music.isEmpty())
                c.music = TRACK;
            c.resumeMusic(world);
        }
        if (tick <= SHIELD_LOST)
            c.r.core().loseShieldFraction(1D / (SHIELD_LOST - tick + 1));

        if (tick == DETONATION) {
            c.r.detonateTurbineOverheat(world);
            return;
        }
        event(c, world, tick);
        if (canRecover(tick))
            StfrOverheatRecovery.tick(c, world);
        effects(c, world, tick);
    }

    private static void event(StfrEmergencyController c, World world, int tick) {
        switch (tick) {
            case 58 -> say(c, world, "stabilizers_failed", 3);
            case ROTORS_STOP -> stopRotorSound(c, world);
            case BACKUP -> {
                c.burst(world);
                c.r.failure().glassBlowout(world);
                say(c, world, "connect_backup", 1);
            }
            case RESERVE -> {
                c.burst(world);
                c.sound(world, "charge_up.motor_rampup", SoundCategory.AMBIENT, 4, .85F);
                say(c, world, "backup_online", 1);
            }
            case SHIELD_LOST -> say(c, world, "turbines_failed", 3);
            case RECOVERY -> {
                c.r.ejectOverheatCasing(world);
                flash(c, world, 1F, 125);
                world.playSound(null, c.r.center, SoundEvents.ENTITY_GENERIC_EXPLODE, SoundCategory.BLOCKS, 6, 1.2F);
                c.particles(world, c.r.center, EnumParticleTypes.EXPLOSION_LARGE, 14, .75, .12);
                say(c, world, "unstable", 3);
                say(c, world, "instructions", 0);
            }
            case ARC, RELAPSE -> {
                boolean relapse = tick == RELAPSE;
                if (relapse) {
                    StfrEmergencyPresentation.burst(c, world, true, false);
                } else {
                    c.sound(world, "explosion.shieldboom", SoundCategory.AMBIENT, 12, 1.1F);
                    c.particles(world, c.r.center, EnumParticleTypes.EXPLOSION_HUGE, 2, 1.5, 0);
                    c.particles(world, c.r.center, EnumParticleTypes.FIREWORKS_SPARK, 180, 1, .75);
                }
                StfrCoreFlashPacket.selfDestruct(world, c.r.center, relapse ? 1.85F : 1.55F, 155, 0);
                world.playSound(null, c.r.center, SoundEvents.ENTITY_LIGHTNING_THUNDER, SoundCategory.WEATHER, 4, 1);
                c.r.failure().shake(world, 128, relapse ? 40 : 32, 125, relapse ? 16 : 12);
                say(c, world, tick == ARC ? "arc" : "relapse", 3);
            }
            case VENT_WARNING -> say(c, world, "vent", 1);
            case ANALYSIS -> say(c, world, "analysis", 1);
            case EMP -> say(c, world, "emp", 1);
            case NOMINAL -> {
                c.r.failure().shake(world, 128, 30, 125, 14);
                c.sound(world, "explosion.nominal_blast", SoundCategory.AMBIENT, 8, 1);
                c.particles(world, c.r.center, EnumParticleTypes.EXPLOSION_HUGE, 2, 1, 0);
                stopRunningRotors(c, world);
            }
            case STABILIZATION_SIGNS -> say(c, world, "nominal", 1);
            case LIGHTNING -> say(c, world, "pressure", 3);
            case LOCKOUT -> {
                stopRunningRotors(c, world);
                StfrEmergencyPresentation.burst(c, world, false, false);
                StfrCoreFlashPacket.selfDestruct(world, c.r.center, 1.8F, 240, 0);
                c.r.failure().shake(world, 128, 18, 155, 1);
                c.r.failure().blastDamage(world, c.r.center, 6F);
                for (EnumFacing side : EnumFacing.VALUES) {
                    c.r.ejectSelfDestructRotor(world, side);
                    c.rotorBlast(world, side);
                }
                c.sound(world, "explosion.bang2", SoundCategory.MASTER, 10, .8F);
                c.r.failure().crashMainframes(world, DETONATION - LOCKOUT);
                say(c, world, "evacuate", 3);
            }
            case RED_LIGHT -> flash(c, world, 1.7F, 210);
            case GROWTH -> say(c, world, "diameter", 3);
            case FOUR_BLOCKS -> flash(c, world, 1F, 125);
            default -> {
            }
        }
        int countdown = countdownSeconds(tick);
        if (countdown > 0)
            say(c, world, "lockout_" + countdown, 1);

    }

    private static void effects(StfrEmergencyController c, World world, int tick) {
        StfrRotorArc.tick(c.r, world, c.arcSeed, tick);
        if (tick % 4 == 0 && !nominal(tick)) {
            c.particles(world, c.r.center, EnumParticleTypes.FLAME, 20, .5, .06);
            c.particles(world, c.r.center, EnumParticleTypes.SMOKE_LARGE, 8, .5, .01);
            EnumParticleTypes rotorParticle = tick < RESERVE || tick >= LOCKOUT
                    ? EnumParticleTypes.SMOKE_LARGE
                    : tick < RECOVERY ? EnumParticleTypes.CLOUD : EnumParticleTypes.FLAME;
            c.rotorParticles(world, rotorParticle, 8);
        }
        if (tick >= RESERVE && tick < SHIELD_LOST)
            for (EnumFacing side : EnumFacing.VALUES) {
                int age = tick - restartTick(c.r.center.toLong(), side.ordinal());
                if (age >= 0 && age < 20 && age % 4 == 0 && restartMode(c.r.center.toLong(), side.ordinal()) == 2)
                    c.particles(world, c.r.center.offset(side, 9), EnumParticleTypes.FLAME, 12, .4, .1);
            }
        if (canRecover(tick) && !nominal(tick))
            runningRotors(c, world, 6);
        if (sirenDue(tick))
            c.sound(world, "alarms.airraidsiren", SoundCategory.AMBIENT, 8, 1.037F);
        if (tick >= LIGHTNING) {
            c.r.core().eventPressure(c.r.core().pressure() + 6000 + 20D * (tick - LIGHTNING));
            if ((tick - LIGHTNING) % 14 == 0) {
                world.playSound(null, c.r.center, SoundEvents.ENTITY_LIGHTNING_THUNDER, SoundCategory.WEATHER, 3, 1.2F);
                c.particles(world, c.r.center, EnumParticleTypes.FIREWORKS_SPARK, 24, .7, .35);
                StfrCoreFlashPacket.selfDestruct(world, c.r.center, .35F, 95, 0);
            }
        }
        if (tick >= GROWTH)
            c.r.tickOverheatSurface(world, radius(tick), tick);
        if (tick >= FULL_SIZE && surfaceBlastDue(c.r.center, tick))
            surfaceBlast(c, world, tick);
    }

    static int installedLenses(StfrEmergencyController c, World world) {
        int mask = 0;
        for (long local : c.lenses.keySet()) {
            EnumFacing side = StfrRadialSymmetry.sourceDirection(BlockPos.fromLong(local));
            if (side != null && world.getBlockState(c.worldPos(local)).getBlock() == STFRBlocks.STFR_VAPORIZING_LENS)
                mask |= 1 << side.ordinal();
        }
        return Integer.bitCount(mask);
    }

    static boolean confirm(StfrEmergencyController c, World world) {
        if (c.r.runState() != TURBINE_OVERHEAT || !canRecover(c.r.stateTicks()))
            return false;
        if (!c.canConfirmTurbineOverheat(world)) {
            int installed = installedLenses(c, world);
            if (c.r.announcementMessages())
                for (EntityPlayer player : world.playerEntities)
                    if (player.getDistanceSq(c.r.center) <= 128D * 128D)
                        player.sendMessage(installed < 6
                                ? new TextComponentTranslation(TEXT + "lenses", installed)
                                : new TextComponentTranslation(c.overheatHint()));
            return false;
        }
        say(c, world, "recovered", 0);
        c.stopMusic(world);
        StfrVoicePacket.stop(world, c.r.center);
        c.r.failure().shake(world, 128, 1, 1, 0, true);
        c.sound(world, "alarms.beep2", SoundCategory.MASTER, 8, 1);
        c.start(world, CORE_VAPORIZING);
        StfrAdvancements.grant(world, c.r.center, "core_vaporizing");
        return true;
    }

    // Both scenes share the same playback clock, including the unfinished rumble.
    static void runningRotors(StfrEmergencyController c, World world, int count) {
        int age = c.rotorSoundAge++;
        if (age % 648 == 0)
            c.sound(world, ROTOR_SOUND, SoundCategory.AMBIENT, 4F * count / 6, 1);
        if (age >= 5 && (age - 5) % 4 == 0)
            world.playSound(null, c.r.center, SoundEvents.ENTITY_ZOMBIE_VILLAGER_CONVERTED, SoundCategory.MASTER,
                    5F * count / 6, 2);
    }

    static void stopRunningRotors(StfrEmergencyController c, World world) {
        stopRotorSound(c, world);
        c.r.failure().stop(world, SoundEvents.ENTITY_ZOMBIE_VILLAGER_CONVERTED.getRegistryName().toString(), 128);
        c.rotorSoundAge = 0;
    }

    private static void stopRotorSound(StfrEmergencyController c, World world) {
        c.r.failure().stop(world, StfrSceneSounds.location(ROTOR_SOUND).toString(), 128);
    }

    private static boolean surfaceBlastDue(BlockPos center, int tick) {
        Random sequence = new Random(center.toLong());
        int next = FULL_SIZE;
        while (next < tick)
            next += 20 + sequence.nextInt(61);
        return next == tick;
    }

    private static void surfaceBlast(StfrEmergencyController c, World world, int tick) {
        Vec3d direction = StfrEmergencyEffects.rayDirection(c.r.center.toLong(), tick, 0);
        BlockPos pos = c.r.center.add(direction.x * radius(tick), direction.y * radius(tick),
                direction.z * radius(tick));
        c.particles(world, pos, EnumParticleTypes.EXPLOSION_HUGE, 3, .5, 0);
        c.particles(world, pos, EnumParticleTypes.FIREWORKS_SPARK, 40, 1, .1);
        world.playSound(null, pos, SoundEvents.ENTITY_GENERIC_EXPLODE, SoundCategory.BLOCKS, 5, .85F);
        c.r.failure().blastDamage(world, pos, 3F);
        c.r.failure().shake(world, 96, 12, 100, 7);
        StfrCoreFlashPacket.selfDestruct(world, pos, .9F, 100, 20);
    }

    private static void flash(StfrEmergencyController c, World world, float intensity, int duration) {
        c.burst(world);
        StfrCoreFlashPacket.selfDestruct(world, c.r.center, intensity, duration, 0);
    }

    private static void say(StfrEmergencyController c, World world, String id, int level) {
        c.broadcast(world, TEXT + id, level);
    }
}
