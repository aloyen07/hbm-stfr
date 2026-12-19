package fun.aloyenz.stfr.book.lesson;

import static fun.aloyenz.stfr.block.STFRBlocks.*;

import fun.aloyenz.funbook.BookScreen;
import net.minecraft.block.Block;
import net.minecraft.item.ItemStack;

import fun.aloyenz.stfr.StfrConfig;

final class CapacityLesson extends PanelLesson {

    private final int[] counts;
    private final int[] limits;
    private final ItemStack[] devices = {frame, tx, rx, port};
    private final int[][] examples;
    private static final Block[] MACHINES = {MAINFRAME, LOGIC_TRANSMITTER, LOGIC_RECEIVER, MULTI_FLUID_PORT};

    CapacityLesson(BookScreen book) {
        super(book, 8);
        int slots = StfrConfig.mainframeSlots;
        int cost = StfrConfig.signalDeviceSlots;
        int frames = framesFor(2 * cost);
        int receivers = cost == 0 ? 3 : frames * slots / cost - 1;
        int expanded = framesFor((receivers + 2) * cost);
        int full = framesFor((receivers + 2) * cost + 6 * StfrConfig.portSlots);
        limits = new int[]{Math.max(64, framesFor(128 * cost + 6 * StfrConfig.portSlots)), 64, 64, 6};
        counts = new int[]{framesFor(3 * cost + 6 * StfrConfig.portSlots), 1, 2, 6};
        examples = new int[][]{{1, 0, 0, 0}, {frames, 1, 0, 0}, {frames, 1, receivers, 0},
                {frames, 1, receivers + 1, 0}, {expanded, 1, receivers + 1, 0}, {expanded, 1, receivers + 1, 6},
                {full, 1, receivers + 1, 6}, counts};
        stage(0, frame);
        stage(1, frame, cable, tx);
        stage(2, tx, rx);
        stage(3, rx, frame);
        stage(4, frame, rx);
        stage(5, frame, cable, port);
        stage(6, frame, meter);
        targets(6, new Hit(30, 63, 85));
        stage(7, frame, tx, rx, port);
    }

    private int framesFor(int demand) {
        int slots = StfrConfig.mainframeSlots;
        return Math.max(1, (demand + slots - 1) / slots);
    }

    private int supply(int[] n) {
        return n[0] * StfrConfig.mainframeSlots;
    }

    private int demand(int[] n) {
        return (n[1] + n[2]) * StfrConfig.signalDeviceSlots + n[3] * StfrConfig.portSlots;
    }

    public void draw(int step, float time) {
        int[] n = examples[step];
        int[] previous = step == 0 ? new int[4] : examples[step - 1];
        float f = step == 7 ? 1 : ease(time / 26);
        float supplyNow = supply(previous) * (1 - f) + supply(n) * f;
        float demandNow = demand(previous) * (1 - f) + demand(n) * f;
        int capacity = Math.round(supplyNow);
        int required = Math.round(demandNow);
        int scaleLimit = Math.max(Math.max(supply(previous), demand(previous)), Math.max(supply(n), demand(n)));
        int max = Math.max(1, step == 7 ? Math.max(capacity, required) : scaleLimit);
        int available = Math.round(164f * supplyNow / max);
        int used = Math.round(164f * demandNow / max);
        if (step == 7) {
            for (int i = 0; i < 4; i++) {
                int row = i, y = 54 + i * 19;
                device(devices[i], 45, y + 8, 18);
                book.fit(book.tr("count" + i), 60, y + 4, 73, WHITE);
                book.button("-", 140, y, 16, 16, false, () -> counts[row] = Math.max(0, counts[row] - 1));
                label("" + counts[i], 171, y + 4, GOLD);
                book.button("+", 186, y, 16, 16, true, () -> counts[row] = Math.min(limits[row], counts[row] + 1));
            }
        } else {
            int columns = step < 2 ? step + 1 : step < 5 ? 3 : 4;
            build.reset();
            float span = 3 * (columns - 1);
            float unit = Math.min(30, 166 / (span + 1.5f));
            if (columns > 1) {
                int end = (int) span;
                if (step == 1 || step == 2 || step == 5)
                    end -= 3 - Math.round(3 * f);
                for (int x = 0; x <= end; x++)
                    build.place(x, 0, -1, DATA_CABLE);
            }
            for (int i = 0; i < columns; i++) {
                if (n[i] == 0)
                    continue;
                if (previous[i] > 0 || f > .75f)
                    build.place(i * 3, 0, 0, MACHINES[i]);
            }
            build.focus(span / 2, 0, columns == 1 ? 0 : -.5f);
            build.draw(119, 80, unit, 29, 11);
            for (int i = 0; i < columns; i++) {
                if (n[i] == 0)
                    continue;
                int x = Math.round(119 + (i * 3 - span / 2) * unit * .98f);
                label("×" + n[i], x, 118, i > 0 && required > capacity ? RED : WHITE);
            }
            if (step == 0)
                label("+" + StfrConfig.mainframeSlots, 164, 79, BLUE);
            if (step == 6 && time >= 30)
                label(n[0] * StfrConfig.mainframePowerPerTick + " HE/t", 155, 46, GREEN);
        }

        book.text(book.tr("slotSupply") + "   " + capacity, 37, 133, BLUE, .9f, false);
        box(37, 144, 164, 5, 0x102634);
        box(37, 144, available, 5, BLUE);
        book.text(book.tr("slotDemand") + "   " + required, 37, 155, required > capacity ? RED : GOLD, .9f, false);
        box(37, 166, 164, 5, 0x102634);
        box(37, 166, Math.min(available, used), 5, GOLD);
        if (used > available)
            box(37 + available, 166, used - available, 5, RED);
    }
}
