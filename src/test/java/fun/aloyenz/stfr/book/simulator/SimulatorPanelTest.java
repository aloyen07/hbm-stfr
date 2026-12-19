package fun.aloyenz.stfr.book.simulator;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;

import org.junit.jupiter.api.Test;

class SimulatorPanelTest {

    @Test
    void formulas() {
        SimulatorPanel panel = new SimulatorPanel();
        Map<String, Double> values = new HashMap<>();
        values.put("RPM", 16D);
        panel.variables.put("HALF", "max(1,$RPM/2)");
        panel.variables.put("LIMIT", "abs(-HALF)+sqrt(RPM)*2>=16");
        panel.expand(values);
        assertEquals(8D, values.get("HALF"));
        assertEquals(1D, values.get("LIMIT"));
        assertTrue(Double.isNaN(panel.eval("RPM/0", values)));
        assertTrue(Double.isNaN(panel.eval("sqrt(", values)));
    }
}
