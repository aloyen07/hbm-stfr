package fun.aloyenz.stfr.client.render.monitor;

import static fun.aloyenz.stfr.client.render.monitor.StfrMonitorGraphics.*;

import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.resources.I18n;
import net.minecraft.nbt.*;

import fun.aloyenz.stfr.logic.monitor.StfrMonitorDisplay;

final class StfrMixtureReactionPanel {

    private StfrMixtureReactionPanel() {
    }

    static void render(FontRenderer font, NBTTagCompound data) {
        title(font, StfrMonitorDisplay.REACTION, CYAN);
        NBTTagCompound curve = data.getCompoundTag("reactionCurve");
        double maxT = curve.getDouble("maximumTemperature"), maxP = curve.getDouble("displayMaximumPower");
        if (maxP <= 0)
            maxP = curve.getDouble("maximumPower");
        double temperature = data.getDouble("temperature"), peak = curve.getDouble("peakTemperature");
        for (int i = 0; i <= 4; i++) {
            line(8, 20 + 11 * i, 140, 20 + 11 * i, DIM);
            line(8 + 33 * i, 20, 8 + 33 * i, 64, DIM);
        }
        NBTTagList samples = curve.getTagList("samples", 6);
        if (maxP > 0 && maxT > 0) {
            for (int i = 1; i < samples.tagCount(); i++)
                line(8 + 132D * (i - 1) / (samples.tagCount() - 1), 64 - 44 * samples.getDoubleAt(i - 1) / maxP,
                        8 + 132D * i / (samples.tagCount() - 1), 64 - 44 * samples.getDoubleAt(i) / maxP, CYAN);
            double px = 8 + 132 * peak / maxT;
            line(px, 18, px, 66, AMBER);
            double x = 8 + 132 * Math.min(1, temperature / maxT),
                    y = 64 - 44 * Math.min(1, curve.getDouble("currentPower") / maxP);
            line(x, 20, x, 64, TEXT);
            rect(x - 2, y - 2, x + 2, y + 2, TEXT);
        }
        text(font, "0", 8, 68, DIM, 20);
        text(font, compact(maxT) + " °kC", 65, 68, TEXT, 78);
        text(font, "T " + compact(temperature), 150, 20, TEXT, 65);
        text(font, I18n.format("gui.hbmstfr.monitor.peak") + " " + (maxP > 0 ? compact(peak) : "—"), 150, 32, AMBER,
                65);
        text(font, "P " + compact(curve.getDouble("currentPower")) + " U/t", 150, 44, CYAN, 65);
        String status = curve.getString("range");
        if (status.isEmpty())
            status = "no_peak";
        if (status.equals("stable") && Math.abs(temperature - peak) <= peak * .03)
            status = "peak";
        text(font, I18n.format("gui.hbmstfr.monitor.reaction." + status), 150, 56,
                status.equals("peak") || status.equals("stable") ? GREEN : AMBER, 65);
        text(font, "BASE " + compact(curve.getDouble("constantPower")), 150, 68, DIM, 65);
    }
}
