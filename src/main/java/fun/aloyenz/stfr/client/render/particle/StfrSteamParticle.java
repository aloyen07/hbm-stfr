package fun.aloyenz.stfr.client.render.particle;

import net.minecraft.client.Minecraft;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.entity.Entity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.RayTraceResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import fun.aloyenz.stfr.StfrClientEffectsConfig;
import fun.aloyenz.stfr.reactor.effects.StfrSteamJets;
import fun.aloyenz.stfr.reactor.states.StfrCoreVaporizingState;

/** Fast front followed by a larger, cooling cloud sliding along the impact surface. */
public final class StfrSteamParticle extends Particle {

    private final Vec3d direction;
    private final BlockPos center;
    private final int birthTick;
    private boolean drifting;
    private final float phase = rand.nextFloat() * 6.283185F;

    public static void emit(World world, BlockPos center, int tick) {
        Minecraft mc = Minecraft.getMinecraft();
        int stride = 1 << mc.gameSettings.particleSetting;
        for (int i = tick % stride; i < StfrSteamJets.count(tick); i += stride)
            mc.effectRenderer.addEffect(new StfrSteamParticle(world, center, tick, StfrSteamJets.direction(tick, i)));
    }

    public static void vent(World world, BlockPos center, int age) {
        Minecraft mc = Minecraft.getMinecraft();
        int stride = 1 << mc.gameSettings.particleSetting;
        for (EnumFacing axis : EnumFacing.VALUES) {
            BlockPos hub = center.offset(axis, 9);
            int port = 0;
            for (EnumFacing side : EnumFacing.VALUES) {
                if (side.getAxis() == axis.getAxis())
                    continue;
                if ((age + port++) % stride != 0)
                    continue;
                BlockPos outlet = hub.offset(side, 2);
                Vec3d outward = new Vec3d(side.getDirectionVec());
                Vec3d tangent = outward.crossProduct(new Vec3d(axis.getDirectionVec()));
                int count = age < 10 ? 2 : age < 65 || age % 2 == 0 ? 1 : 0;
                for (int i = 0; i < count; i++) {
                    double spread = .24 * Math.sin(age * 2.4 + port + i * 3);
                    Vec3d direction = outward.add(tangent.scale(spread)).normalize();
                    mc.effectRenderer.addEffect(new StfrSteamParticle(world, outlet, -1, direction));
                }
            }
        }
    }

    private StfrSteamParticle(World world, BlockPos center, int tick, Vec3d direction) {
        super(world, center.getX() + .5, center.getY() + .5, center.getZ() + .5);
        this.direction = direction;
        this.center = center;
        this.birthTick = tick;
        particleMaxAge = 46 + rand.nextInt(26);
        setParticleTextureIndex(7);
        setAlphaF(.55F);
    }

    // The core is drawn in RenderWorldLast. Test terrain depth but never occlude
    // the later core pass with the depth of a translucent smoke sprite.
    @Override
    public boolean shouldDisableDepth() {
        return true;
    }

    // Batch the extra puffs around one simulated front, sharing collisions and light sampling.
    @Override
    public void renderParticle(BufferBuilder b, Entity camera, float partial, float rightX, float upY, float rightZ,
            float upX, float upZ) {
        int density = StfrClientEffectsConfig.steamDensity;
        double x = prevPosX + (posX - prevPosX) * partial - interpPosX;
        double y = prevPosY + (posY - prevPosY) * partial - interpPosY;
        double z = prevPosZ + (posZ - prevPosZ) * partial - interpPosZ;

        float u = particleTextureIndexX / 16F, v = particleTextureIndexY / 16F;
        float size = .1F * particleScale;
        float spread = size * (drifting ? 1.15F : .85F);
        float alpha = particleAlpha;
        double clearance = birthTick < 0
                ? 0
                : StfrCoreVaporizingState.steamClearance(birthTick + particleAge + partial);
        if (clearance > 0) {
            // Project the shield onto the plane through this puff, accounting for its full footprint.
            double cx = center.getX() + .5 - interpPosX;
            double cy = center.getY() + .5 - interpPosY;
            double cz = center.getZ() + .5 - interpPosZ;
            double depth = Math.max(0, (x * cx + y * cy + z * cz) / Math.max(.01, cx * cx + cy * cy + cz * cz));
            double dx = x - depth * cx, dy = y - depth * cy, dz = z - depth * cz;
            double gap = Math.sqrt(dx * dx + dy * dy + dz * dz) - 2.7 * depth - size * 1.42 - spread;
            double cover = Math.max(0, Math.min(1, 1 - gap / 2));
            alpha *= 1 - clearance * cover * cover * (3 - 2 * cover);
            if (alpha < .005F)
                return;
        }
        int light = getBrightnessForRender(partial);
        for (int i = 0; i < density; i++) {
            double angle = phase + i * 2.39996323 + (particleAge + partial) * .014;
            float dx = i == 0 ? 0 : (float) Math.cos(angle) * spread;
            float dy = i == 0 ? 0 : (float) Math.sin(angle) * spread;
            double cx = x + rightX * dx + upX * dy;
            double cy = y + upY * dy;
            double cz = z + rightZ * dx + upZ * dy;
            for (int corner = 0; corner < 4; corner++) {
                boolean right = corner >= 2, top = corner == 1 || corner == 2;
                float sx = right ? size : -size, sy = top ? size : -size;
                b.pos(cx + rightX * sx + upX * sy, cy + upY * sy, cz + rightZ * sx + upZ * sy)
                        .tex(u + (right ? 0 : .0624375F), v + (top ? 0 : .0624375F))
                        .color(particleRed, particleGreen, particleBlue, alpha)
                        .lightmap(light >> 16 & 65535, light & 65535).endVertex();
            }
        }
    }

    @Override
    public void onUpdate() {
        prevPosX = posX;
        prevPosY = posY;
        prevPosZ = posZ;
        if (particleAge >= particleMaxAge) {
            setExpired();
            return;
        }
        if (!drifting) {
            double speed = StfrSteamJets.distance(particleAge + 1) - StfrSteamJets.distance(particleAge);
            Vec3d start = new Vec3d(posX, posY, posZ);
            Vec3d end = start.add(direction.scale(speed));
            RayTraceResult hit = world.rayTraceBlocks(start, end, false, true, false);
            if (hit != null)
                end = hit.hitVec.subtract(direction.scale(.12));
            setPosition(end.x, end.y, end.z);
            if (hit != null || particleAge + 1 >= StfrSteamJets.LIFE) {
                drifting = true;
                Vec3d drift = direction.scale(.27);
                if (hit != null && hit.sideHit != null) {
                    Vec3d normal = new Vec3d(hit.sideHit.getDirectionVec());
                    drift = drift.subtract(normal.scale(drift.dotProduct(normal) - .04));
                }
                motionX = drift.x;
                motionY = drift.y;
                motionZ = drift.z;
            }
        } else {
            move(motionX, motionY, motionZ);
            motionX *= .92;
            motionZ *= .92;
            motionY = motionY * .92 + .005;
        }
        float life = ++particleAge / (float) particleMaxAge;
        setParticleTextureIndex(7 - (int) (life * 7));
        particleScale = 6 + 23 * life;
        setAlphaF((drifting ? .24F : .58F) * (1 - life));
        float heat = Math.max(0, 1 - particleAge / 6F);
        setRBGColorF(.94F, .97F - .48F * heat, 1F - .56F * heat);
    }
}
