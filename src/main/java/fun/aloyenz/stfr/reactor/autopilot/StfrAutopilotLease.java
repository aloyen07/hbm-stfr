package fun.aloyenz.stfr.reactor.autopilot;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.math.BlockPos;

/** Saved owner of an already engaged autopilot; live controls still require a network check. */
public final class StfrAutopilotLease implements AutopilotStatus {

    private boolean armed;
    private boolean stabilized;

    public boolean stabilized() {
        return stabilized;
    }

    public void markStable() {
        stabilized = true;
    }
    private int level;
    private BlockPos owner;
    private long engagedTick;

    public boolean armed() {
        return armed;
    }

    public BlockPos owner() {
        return owner;
    }

    public long engagedTick() {
        return engagedTick;
    }

    public void remember(BlockPos owner, int level, long engagedTick) {
        this.armed = true;
        this.owner = owner.toImmutable();
        this.level = level;
        this.engagedTick = Math.max(0L, engagedTick);
    }

    public void clear() {
        armed = false;
        stabilized = false;
        owner = null;
        level = 0;
        engagedTick = 0L;
    }

    public boolean canResume(BlockPos owner, int level, boolean online, boolean destabilizing) {
        return armed && online && !destabilizing && this.level == level && owner.equals(this.owner);
    }

    public void write(NBTTagCompound tag) {
        tag.setBoolean("autopilotArmed", armed);
        if (armed && owner != null) {
            tag.setBoolean("autopilotStable", stabilized);
            tag.setLong("autopilotOwnerPos", owner.toLong());
            tag.setInteger("autopilotArmedLevel", level);
            tag.setLong("autopilotEngagedTick", engagedTick);
        }
    }

    public void read(NBTTagCompound tag, boolean online) {
        clear();
        if (!online || !tag.getBoolean("autopilotArmed") || !tag.hasKey("autopilotOwnerPos"))
            return;
        int savedLevel = tag.getInteger("autopilotArmedLevel");
        if (savedLevel < 1 || savedLevel > 3)
            return;
        stabilized = tag.getBoolean("autopilotStable");
        remember(BlockPos.fromLong(tag.getLong("autopilotOwnerPos")), savedLevel, tag.getLong("autopilotEngagedTick"));
    }
}
