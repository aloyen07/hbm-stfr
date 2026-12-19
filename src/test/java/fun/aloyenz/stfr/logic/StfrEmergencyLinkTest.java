package fun.aloyenz.stfr.logic;

import static fun.aloyenz.stfr.logic.StfrLogicNetwork.Snapshot.emergencyCommand;
import static fun.aloyenz.stfr.reactor.StfrReactor.RunState.*;
import static fun.aloyenz.stfr.reactor.physics.StfrTurbineOverheat.*;
import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import fun.aloyenz.stfr.logic.signal.StfrSignal;

final class StfrEmergencyLinkTest {

    @Test
    void damagedPortOnlyCarriesSstbDuringRecovery() {
        for (StfrSignal signal : StfrSignal.values()) {
            assertFalse(emergencyCommand(signal, TURBINE_OVERHEAT, RECOVERY - 1));
            assertEquals(signal == StfrSignal.SSTB, emergencyCommand(signal, TURBINE_OVERHEAT, RECOVERY));
            assertEquals(signal == StfrSignal.SSTB, emergencyCommand(signal, TURBINE_OVERHEAT, LOCKOUT - 1));
            assertFalse(emergencyCommand(signal, TURBINE_OVERHEAT, LOCKOUT));
            assertFalse(emergencyCommand(signal, CORE_VAPORIZING, RECOVERY));
            assertFalse(emergencyCommand(signal, ONLINE, RECOVERY));
        }
    }
}
