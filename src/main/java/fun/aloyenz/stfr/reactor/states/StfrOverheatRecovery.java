package fun.aloyenz.stfr.reactor.states;

import net.minecraft.tileentity.TileEntity;
import net.minecraft.world.World;

import fun.aloyenz.stfr.block.logic.BlockLogicDevice;
import fun.aloyenz.stfr.logic.StfrLogicNetwork;
import fun.aloyenz.stfr.tile.logic.TileEntityLogicDevice;

/** One objective per server tick. Stage numbers are persisted in the emergency snapshot. */
final class StfrOverheatRecovery {

    static final int LENSES = 0, DISCONNECT = 1, BREAKERS = 2, RECONNECT = 3, SSTB = 4;
    private static final String MANUAL = "message.hbmstfr.scene.stfr.manual_restab.";

    private StfrOverheatRecovery() {
    }

    static int next(int stage, int lenses, boolean connected, int closed) {
        if (lenses != 6)
            return LENSES;
        return switch (stage) {
            case LENSES -> connected ? DISCONNECT : LENSES;
            case DISCONNECT -> !connected && closed == 0 ? BREAKERS : DISCONNECT;
            case BREAKERS -> connected ? DISCONNECT : closed >= 15 ? RECONNECT : BREAKERS;
            case RECONNECT, SSTB -> closed < 15 ? (connected ? DISCONNECT : BREAKERS) : connected ? SSTB : RECONNECT;
            default -> LENSES;
        };
    }

    static void tick(StfrEmergencyController c, World world) {
        int lenses = StfrTurbineOverheatState.installedLenses(c, world);
        if (lenses != 6 && c.stage == LENSES)
            return;
        StfrLogicNetwork.Snapshot panel = c.connectedMainframe(world);
        int closed = c.stage == LENSES ? 0 : c.closedBreakers(world);
        if (panel == null && (c.stage == BREAKERS || c.stage == RECONNECT) && closed < 15)
            closed = Math.max(closed, detachedBreakers(c, world));
        int next = next(c.stage, lenses, panel != null, closed);
        if (next == DISCONNECT && (c.stage != DISCONNECT || closed > 0)) {
            if (c.stage == LENSES)
                c.manualNetwork = panel.networkId;
            c.openRecoveryBreakers(world);
        }
        if (next == c.stage)
            return;
        if (c.stage == DISCONNECT && next == BREAKERS || c.stage == RECONNECT && next == SSTB)
            c.signalRecoveryStep(world);
        c.stage = next;
        if (next == RECONNECT)
            c.r.setBreakersOn(true);
        if (next == BREAKERS)
            c.r.setBreakersOn(false);
        c.broadcast(world, next == LENSES ? "message.hbmstfr.scene.turbine_overheat.instructions" : hint(next), 1);
    }

    // Cutting the control cable can leave the whole breaker bank on the Mainframe side.
    // Never combine partial counts from different buses or use a detached count for SSTB.
    private static int detachedBreakers(StfrEmergencyController c, World world) {
        for (TileEntity tile : world.loadedTileEntityList) {
            if (!(tile instanceof TileEntityLogicDevice device) || device.kind() != BlockLogicDevice.Kind.MAINFRAME)
                continue;
            StfrLogicNetwork.Snapshot panel = StfrLogicNetwork.inspect(world, tile.getPos());
            int closed = panel.detachedPanelBreakers(c.manualNetwork);
            if (closed >= 15)
                return closed;
        }
        return 0;
    }

    static boolean ready(StfrEmergencyController c, World world) {
        return c.stage == SSTB && StfrTurbineOverheatState.installedLenses(c, world) == 6 && c.mainframeConnected(world)
                && c.closedBreakers(world) >= 15;
    }

    static String hint(int stage) {
        return switch (stage) {
            case DISCONNECT -> MANUAL + "disconnect_panel";
            case BREAKERS -> MANUAL + "breakers";
            case RECONNECT -> MANUAL + "reconnect_panel";
            case SSTB -> "message.hbmstfr.scene.turbine_overheat.sstb";
            default -> "gui.hbmstfr.mainframe.hint.turbine_overheat";
        };
    }
}
