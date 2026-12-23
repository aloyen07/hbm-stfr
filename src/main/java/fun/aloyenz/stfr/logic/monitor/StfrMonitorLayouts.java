package fun.aloyenz.stfr.logic.monitor;
import java.util.Arrays;
import java.util.function.BiFunction;

/** Layout zero is the factory default. The other IDs match the wand's one-based preset numbers. */
public final class StfrMonitorLayouts {

    // Control characters cannot occur in user-entered lines. Keep the layout and its live
    // arguments together in the existing four NBT strings, even after server expansion.
    private static final String SEPARATOR = "\001";
    private static final String[][] TOKENS = {{"$STATE", "$FUEL", "$CTEMP", "$STEAM"},
            {"", "$FUEL", "$FTYPE", "$FLEFT"}, {"", "$OFFSET", "$RPM", "$TURB"}, {"", "$RF", "$RR", "$RXHE"},
            {"", "$LASER", "$CTEMP", "$CAP"}, {"", "$VENT", "$PRESS", "$PROD"}, {"", "$PERM", "$CHE4", "$CASEHE4"},
            {"", "$STATE", "$CORE", "$SEAL"}, {"", "$SSTATUS", "$SHIELD", "$MSSR"},
            {"", "$SSTRESS", "$PSTRESS $SPSTRESS", "$RSTRESS"}, {"", "$RR", "$HTR", "$RXHE"},
            {"", "$RAD", "$COOL", "$GEN"}, {"", "$CAP", "$POWER", "$UPTIME"}, {"", "$RPM", "$CTEMP", "$CPRESS"},
            {"", "$PRESS", "$TEMP", "$SSTRESS"}, {"$DEUT", "$HE4MB", "$PO210", "$YARONITE"},
            {"", "$REACT", "$CTEMP", "$RR"}, {"", "$LUBE", "", "$WATER"}, {"", "$TEMP", "$WATER", "$STEAM"},
            {"", "$TURB", "$SEAL", "$ERR"}, {"", "$KEY", "$SSTB", "$BRK"}, {"", "$SFLUID", "$SCOLD", "$SHOT"},
            {"", "$SFLOW $SSET", "$SOPEN", "$SHEAT $SDRAIN"}, {"$TBSTATUS", "$TIN", "$TOUT", "$TNET"}};

    private StfrMonitorLayouts() {
    }

    public static int count() {
        return TOKENS.length - 1;
    }

    public static String[] lines(int layout) {
        String[] lines = new String[StfrMonitorText.LINES];
        for (int i = 0; i < lines.length; i++) {
            String tokens = TOKENS[layout][i];
            lines[i] = SEPARATOR + layout + "." + i
                    + (tokens.isEmpty() ? "" : SEPARATOR + tokens.replace(" ", SEPARATOR));
        }
        return lines;
    }

    public static boolean builtIn(String[] lines) {
        if (lines.length != StfrMonitorText.LINES || lines[0] == null || !lines[0].startsWith(SEPARATOR))
            return false;
        for (int i = 0; i < TOKENS.length; i++)
            if (Arrays.equals(lines(i), lines))
                return true;
        return false;
    }

    public static String localize(String line, BiFunction<String, Object[], String> translate) {
        if (!line.startsWith(SEPARATOR))
            return line;
        String[] parts = line.substring(1).split(SEPARATOR, -1);
        return translate.apply("gui.hbmstfr.monitor.layout." + parts[0], Arrays.copyOfRange(parts, 1, parts.length));
    }
}
