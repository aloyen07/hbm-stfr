package fun.aloyenz.stfr.reactor;

import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import fun.aloyenz.stfr.reactor.StfrReactor.LockState;
import fun.aloyenz.stfr.reactor.StfrReactor.RunState;
import fun.aloyenz.stfr.structure.StfrBlockRole;

final class StfrReactorLocks {

    private StfrReactorLocks() {
    }

    static boolean canRemoveCapsule(StfrReactor r, BlockPos slotPos) {
        if (r.runState == RunState.SHUTDOWN_FAILURE && r.emergency.recoveryTicks() == 0)
            return true;
        if (r.catastrophic())
            return false;
        if (r.lockState == LockState.UNLOCKED || r.lockState == LockState.UNLOCKING)
            return true;
        EnumFacing own = r.fuelSlotDirection(slotPos);
        if (own == null)
            return true;
        return (r.refuelingMask & ~(1 << own.ordinal())) == 0;
    }

    static LockState lockState(StfrReactor r) {
        return r.lockState;
    }

    static boolean canLock(StfrReactor r) {
        return r.workingTurbines >= 2 && r.blockedChamberAir == 0;
    }

    static boolean requestLock(StfrReactor r, World world) {
        r.refresh(world);
        if (!r.keyOn || r.runState != RunState.OFFLINE || r.lockState != LockState.UNLOCKED || !r.canLock())
            return false;
        r.lockState = LockState.LOCKING;
        r.enter(RunState.STARTUP);
        return true;
    }

    static boolean requestUnlock(StfrReactor r) {
        if (r.autopilotActive || r.catastrophic())
            return false;
        if (r.lockState != LockState.LOCKED && r.lockState != LockState.LOCKING)
            return false;
        if (r.runState == RunState.ONLINE || r.runState == RunState.STARTUP_CONFIRMED) {
            if (!r.nominalShutdownAllowed())
                return false;
            r.enter(RunState.SHUTDOWN);
        } else if (r.runState == RunState.STARTUP)
            r.enter(RunState.OFFLINE);
        r.lockState = LockState.UNLOCKING;
        return true;
    }

    static boolean requestUnlock(StfrReactor r, World world) {
        if (r.catastrophic())
            return false;
        if (r.dirtyShutdown && r.runState == RunState.SHUTDOWN)
            return true;
        if (r.core.exists() && !r.caseIntact(world)) {
            StfrDirtyShutdown.begin(r, world);
            return true;
        }
        return requestUnlock(r);
    }

    static boolean protectsHatch(StfrReactor r, StfrBlockRole role) {
        return r.lockState != LockState.UNLOCKED && r.lockState != LockState.UNLOCKING
                && (role == StfrBlockRole.HATCH_FIXED || role == StfrBlockRole.HATCH_FREE);
    }
}
