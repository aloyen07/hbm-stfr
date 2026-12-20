package fun.aloyenz.stfr.client.render.core;

import static fun.aloyenz.stfr.client.render.core.CoreBeamRenderer.*;
import static fun.aloyenz.stfr.client.render.core.CoreGeometry.*;
import static fun.aloyenz.stfr.client.render.core.CoreParticleRenderer.*;
import static fun.aloyenz.stfr.client.render.core.CoreVaporizationRenderer.*;

import java.util.List;

import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import org.lwjgl.opengl.GL11;

import fun.aloyenz.stfr.client.render.particle.StfrGlowMotes;
import fun.aloyenz.stfr.reactor.StfrReactor;
import fun.aloyenz.stfr.reactor.physics.StfrSelfDestructPalette;
import fun.aloyenz.stfr.reactor.physics.StfrTurbineOverheat;
import fun.aloyenz.stfr.reactor.states.StfrCoreVaporizingState;
import fun.aloyenz.stfr.structure.StfrElectrodes;

/** Client-only visual of the six electrode groups, forming core and shield. */
public final class RenderReactorCore {

    private RenderReactorCore() {
    }

    public static void preview(double startup, double time, float opacity, List<StfrElectrodes.Chain> chains) {
        int state = (startup < 895 ? StfrReactor.RunState.STARTUP_CONFIRMED : StfrReactor.RunState.ONLINE).getId();
        render(0, 0, 0, state, startup, time, 0, chains, true, false, 0, 0, opacity);
        GlStateManager.disableLighting();
        GlStateManager.glLineWidth(1);
    }

    public static void simulator(double startup, double time, float opacity, double strength,
            List<StfrElectrodes.Chain> chains) {
        int state = (startup < 895 ? StfrReactor.RunState.STARTUP_CONFIRMED : StfrReactor.RunState.ONLINE).getId();
        render(0, 0, 0, state, startup, time, 0, chains, true, false, 0, 0, opacity, strength);
        GlStateManager.disableLighting();
        GlStateManager.glLineWidth(1);
    }

    public static void previewShutdown(double tick, double time, List<StfrElectrodes.Chain> chains) {
        render(0, 0, 0, StfrReactor.RunState.SHUTDOWN.getId(), tick, time, 0, chains, tick < 470, false, 0);
        GlStateManager.disableLighting();
        GlStateManager.glLineWidth(1);
    }

    public static void render(double x, double y, double z, int stateId, double ticks, double animationTime,
            double recoveryTicks, List<StfrElectrodes.Chain> electrodes, boolean coreExists, boolean digamma,
            int destabilizerStage) {
        render(x, y, z, stateId, ticks, animationTime, recoveryTicks, electrodes, coreExists, digamma,
                destabilizerStage, 0, -1);
    }

    public static double render(double x, double y, double z, int stateId, double ticks, double animationTime,
            double recoveryTicks, List<StfrElectrodes.Chain> electrodes, boolean coreExists, boolean digamma,
            int destabilizerStage, float selfCharge, float coreOpacity) {
        return render(x, y, z, stateId, ticks, animationTime, recoveryTicks, electrodes, coreExists, digamma,
                destabilizerStage, selfCharge, coreOpacity, 1);
    }
    private record Intensities(double beam, double core, double shield, double fuel, double opacity) {

    }

    private static Intensities intensities(StfrReactor.RunState state, double ticks, double animationTime,
            double recoveryTicks, boolean coreExists, float coreOpacity) {
        double beam, core, shield, fuel;
        if (state == StfrReactor.RunState.STARTUP_CONFIRMED) {
            beam = progress(ticks, 375, 430);
            // Before ignition completes the fuel is only an unstable particle cloud.
            fuel = progress(ticks, 615, 860);
            core = progress(ticks, 860, 895);
            shield = progress(ticks, 415, 585);
        } else if (state == StfrReactor.RunState.ONLINE) {
            beam = core = shield = fuel = 1;
        } else if (state == StfrReactor.RunState.STARTUP_FAILURE) {
            beam = core = fuel = 1;
            shield = recoveryTicks > 0
                    ? .2D + .8D * progress(recoveryTicks, 500, 600)
                    : .15D + .15D * Math.sin(animationTime * .8D);
        } else if (state == StfrReactor.RunState.MELTDOWN) {
            core = fuel = 1;
            beam = shield = 0;
        } else if (state == StfrReactor.RunState.SHUTDOWN) {
            // The core survives until the fiery deactivation burst at tick 470.
            beam = shield = 1D - progress(ticks, 445, 470);
            core = ticks < 470 ? 1D : 0D;
            fuel = core;
        } else if (state.emergency()) {
            beam = 1;
            core = fuel = 1;
            shield = .3;
            if (state == StfrReactor.RunState.OVERLOAD)
                shield = 0;
            if (state == StfrReactor.RunState.CORE_VAPORIZING) {
                core = coreExists && ticks < StfrCoreVaporizingState.IMPACT ? 1 : 0;
                fuel = core * (1 - progress(ticks, StfrCoreVaporizingState.PURGE, StfrCoreVaporizingState.COLLAPSE));
                beam = core * (1 - StfrCoreVaporizingState.collapse(ticks));
                shield = core * StfrCoreVaporizingState.formation(ticks);
            }
            if (state == StfrReactor.RunState.TURBINE_OVERHEAT) {
                beam = StfrTurbineOverheat.reserveBeams(ticks) ? 1 : 0;
                shield = StfrTurbineOverheat.nominal(ticks)
                        ? .8
                        : 1 - StfrTurbineOverheat.progress(ticks, 0, StfrTurbineOverheat.SHIELD_LOST);
                if (ticks >= StfrTurbineOverheat.LOCKOUT)
                    fuel = 0;
            }
            if (state == StfrReactor.RunState.REACTION_LOSS) {
                core = .85;
                shield = .12;
            }
            if (state == StfrReactor.RunState.REIGNITION) {
                shield = .12 + .88 * progress(ticks, 380, 1000);
            }
            if (state == StfrReactor.RunState.UNDERLOAD) {
                beam = shield = 0;
                core = 1;
                fuel = 0;
            }
            if (state == StfrReactor.RunState.STABILIZER_LOSS) {
                beam = ticks >= 280 || recoveryTicks > 0 ? 1 : 0;
                shield = .7;
            }
            if (state == StfrReactor.RunState.MANUAL_RESTABILIZATION)
                shield = recoveryTicks > 0 ? .4 + .6 * progress(recoveryTicks, 0, 598) : Math.max(0, 1 - ticks / 3710D);
            if (state == StfrReactor.RunState.SHUTDOWN_FAILURE) {
                core = recoveryTicks >= 990 ? 0 : Math.max(.08, 1 - ticks / 4050D);
                fuel = core;
                beam = ticks >= 4050 || recoveryTicks >= 990 ? 0 : 1;
                shield = core > 0 ? .9 : 0;
            }
            if (state == StfrReactor.RunState.SELF_DESTRUCT) {
                core = fuel = coreExists ? 1 : 0;
                beam = coreExists && ticks < 3620 ? 1 : 0;
                shield = coreExists ? (ticks < 2910 ? 1 : .2) : 0;
            }
        } else
            return null;
        double opacity = coreOpacity >= 0 ? Math.max(0, Math.min(1, coreOpacity)) : 1;
        if (coreOpacity >= 0) {
            if (state == StfrReactor.RunState.STARTUP_CONFIRMED && ticks >= 860)
                core = 1;
            if (state != StfrReactor.RunState.STARTUP_CONFIRMED || ticks >= 860)
                fuel *= opacity;
            if (opacity <= 0)
                core = 0;
        }
        return new Intensities(beam, core, shield, fuel, opacity);
    }

    private static double render(double x, double y, double z, int stateId, double ticks, double animationTime,
            double recoveryTicks, List<StfrElectrodes.Chain> electrodes, boolean coreExists, boolean digamma,
            int destabilizerStage, float selfCharge, float coreOpacity, double shieldStrength) {
        StfrReactor.RunState state = StfrReactor.RunState.fromId(stateId);
        if (state == null)
            return 0;
        Intensities light = intensities(state, ticks, animationTime, recoveryTicks, coreExists, coreOpacity);
        if (light == null)
            return 0;
        double beam = light.beam(), core = light.core(), shield = light.shield();
        double fuel = light.fuel(), opacity = light.opacity();
        boolean vaporizing = state == StfrReactor.RunState.CORE_VAPORIZING;
        double impactAge = ticks - StfrCoreVaporizingState.IMPACT;
        boolean shockwave = vaporizing && impactAge >= 0 && impactAge < 18;
        if (beam <= 0 && core <= 0 && shield <= 0 && fuel <= 0 && !shockwave)
            return 0;

        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, z);
        StfrGlowMotes.prepare();
        float previousLightX = OpenGlHelper.lastBrightnessX;
        float previousLightY = OpenGlHelper.lastBrightnessY;
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, 240F, 240F);
        GlStateManager.disableTexture2D();
        GlStateManager.disableAlpha();
        GlStateManager.disableLighting();
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.enableDepth();
        GlStateManager.disableCull();

        // Both fields breathe independently. Keep the core safely inside the shield even
        // at the extrema of the two animations.
        double shieldRadius = 1.20D * (1D + .035D * Math.sin(animationTime * .043D));
        double coreRadius = plasmaRadius(core, animationTime);
        boolean overheat = state == StfrReactor.RunState.TURBINE_OVERHEAT;
        double sceneTick = ticks + animationTime - Math.floor(animationTime);
        if (vaporizing)
            coreRadius = StfrCoreVaporizingState.coreRadius(ticks);
        else if (overheat)
            coreRadius = StfrTurbineOverheat.radius(sceneTick)
                    * (sceneTick >= StfrTurbineOverheat.LIGHTNING && sceneTick < StfrTurbineOverheat.GROWTH
                            ? 1 + .09 * Math.sin(sceneTick * .8)
                            : 1);
        else
            coreRadius = Math.min(coreRadius, shieldRadius - .12D);
        // The red core is solid: write its depth before translucent scan rings and
        // sparks, so the back halves of those effects cannot shine through it.
        if (core > 0) {
            if (opacity >= .999)
                GlStateManager.depthMask(true);
            else
                GlStateManager.depthMask(false);
            boolean white = state == StfrReactor.RunState.MELTDOWN
                    || vaporizing && ticks >= StfrCoreVaporizingState.COLLAPSE;
            boolean self = state == StfrReactor.RunState.SELF_DESTRUCT;
            StfrSelfDestructPalette.Color tint = StfrSelfDestructPalette.color(ticks, selfCharge);
            boolean cold = state == StfrReactor.RunState.REACTION_LOSS || state == StfrReactor.RunState.REIGNITION;
            boolean empty = state == StfrReactor.RunState.UNDERLOAD;
            float magneticEmission = overheat && ticks >= StfrTurbineOverheat.LOCKOUT
                    ? (float) (.9 + .1 * Math.sin(animationTime * 1.3))
                    : 1;
            float redPhase = overheat
                    ? (float) StfrTurbineOverheat.progress(sceneTick, StfrTurbineOverheat.RED_LIGHT,
                            StfrTurbineOverheat.TEN_BLOCKS)
                    : 0;
            sphere(coreRadius, magneticEmission * (self ? tint.red : digamma ? .48F : cold ? .15F : 1F),
                    magneticEmission * (1 - .96F * redPhase)
                            * (self
                                    ? tint.green
                                    : digamma ? .005F : white || cold || empty ? 1F : .08F + .13F * (float) core),
                    magneticEmission * (1 - .96F * redPhase)
                            * (self ? tint.blue : digamma ? .008F : white || cold || empty ? 1F : .06F),
                    (float) opacity);
        }
        GlStateManager.depthMask(false);
        if (shockwave)
            vaporShockwave(impactAge);
        if (digamma && core > 0 && state != StfrReactor.RunState.SELF_DESTRUCT) {
            GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
            double pulse = 1.75D + .18D * Math.sin(animationTime * .16D);
            sphere(coreRadius * pulse, 1F, .005F, .008F, .22F);
            sphere(coreRadius * (pulse + .7D), .7F, 0F, .01F, .07F);
            GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        }
        if (destabilizerStage == 5 && state != StfrReactor.RunState.SELF_DESTRUCT) {
            GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
            sphere(coreRadius * (2.2D + .25D * Math.sin(animationTime * .4D)), 1F, .12F, .04F, .20F);
            GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        }
        if (state == StfrReactor.RunState.MELTDOWN) {
            GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
            sphere(coreRadius * 1.7D, 1F, 1F, 1F, .34F);
            sphere(coreRadius * 2.5D, 1F, .88F, 1F, .13F);
            GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        }
        if (vaporizing && beam > 0) {
            vaporBeams(ticks, shield, beam, electrodes);
        } else if (beam > 0) {
            beams(beam, animationTime, false, electrodes);
            beams(beam, animationTime, true, electrodes);
            primaryBeams(beam, animationTime, electrodes);
            beamParticles(beam, animationTime, electrodes);
            primaryBeamSparks(beam, animationTime, electrodes);
        }
        double cloudRadius = core > 0 ? coreRadius : .16D + .35D * fuel;
        if (fuel > 0) {
            coreParticles(cloudRadius, (coreOpacity >= 0 ? fuel : Math.max(.35D, fuel)), animationTime,
                    state == StfrReactor.RunState.SELF_DESTRUCT
                            ? StfrSelfDestructPalette.color(ticks, selfCharge)
                            : null);
        }
        if (shield > 0) {
            // Smoothstep makes the shield a genuine opacity fade-in rather than a pop.
            double shieldOpacity = smooth(shield) * shieldStrength;
            if (state == StfrReactor.RunState.CORE_VAPORIZING) {
                stripedShield(shield, ticks);
            } else {
                shieldParticles(shieldRadius, shieldOpacity, animationTime);
                sphere(shieldRadius, .95F, .97F, 1F, .30F * (float) shieldOpacity);
            }
        }

        GlStateManager.enableCull();
        GlStateManager.depthMask(true);
        GlStateManager.disableBlend();
        GlStateManager.enableLighting();
        GlStateManager.enableTexture2D();
        GlStateManager.enableAlpha();
        GlStateManager.color(1F, 1F, 1F, 1F);
        OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, previousLightX, previousLightY);
        GlStateManager.popMatrix();
        return cloudRadius;
    }

    public static double plasmaRadius(double core, double time) {
        return (.08D + .86D * core) * (1D + .055D * Math.sin(time * .087D + .8D));
    }
}
