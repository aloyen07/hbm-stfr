package fun.aloyenz.stfr.logic.monitor;

import java.util.Arrays;

/** Exercises the packaged layout codec without loading Minecraft or the development classes. */
public final class MonitorJarVerifier {

    private MonitorJarVerifier() {
    }

    public static void main(String[] args) {
        for (int layout = 0; layout <= StfrMonitorLayouts.count(); layout++) {
            String[] lines = StfrMonitorLayouts.lines(layout);
            if (lines.length != 4 || !StfrMonitorLayouts.builtIn(lines))
                throw new AssertionError("Rejected built-in layout " + layout);
            for (int row = 0; row < lines.length; row++) {
                String expected = "gui.hbmstfr.monitor.layout." + layout + "." + row;
                String key = StfrMonitorLayouts.localize(lines[row], (name, values) -> name);
                if (!expected.equals(key) || lines[row].charAt(0) != 1)
                    throw new AssertionError("Invalid layout key " + expected);
            }
        }
        String legacy = "\0029.2\002$PSTRESS\001$SPSTRESS";
        String repaired = StfrMonitorLayouts.restore(legacy);
        if (!repaired.equals(StfrMonitorLayouts.lines(9)[2]))
            throw new AssertionError("Invalid legacy layout repair");
        StfrMonitorLayouts.localize(repaired, (key, values) -> {
            if (!Arrays.equals(values, new String[]{"$PSTRESS", "$SPSTRESS"}))
                throw new AssertionError("Lost monitor tokens");
            return key;
        });
        String custom = "&aFuel $FUEL";
        if (!custom.equals(StfrMonitorLayouts.restore(custom)))
            throw new AssertionError("Modified custom monitor text");
        System.out.println("PASS monitor default and " + StfrMonitorLayouts.count() + " presets");
    }
}
