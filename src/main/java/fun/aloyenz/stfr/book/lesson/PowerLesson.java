package fun.aloyenz.stfr.book.lesson;

import java.util.Locale;

import com.hbm.blocks.ModBlocks;
import fun.aloyenz.funbook.BookScreen;
import net.minecraft.item.ItemStack;

import fun.aloyenz.stfr.reactor.composite.CompositeRegistry;

final class PowerLesson extends OperationLesson {

    private final CoolingScene plant;
    private final long direct = OperationModel.direct(CompositeRegistry.current());

    PowerLesson(BookScreen book, ReactorIllustration reactor, CoolingScene plant) {
        super(book, 7, reactor);
        this.plant = plant;
        stage(0, port, monitor);
        stage(1, port, new ItemStack(ModBlocks.red_cable), monitor);
        stage(2, new ItemStack(ModBlocks.machine_industrial_turbine), new ItemStack(ModBlocks.machine_tower_small));
    }

    private void caption(String text, int color) {
        box(39, 159, 160, 19, 0x0a202e);
        label(text, 119, 164, color);
    }

    private void curve(float time) {
        example(50, 80, 0);
        demonstrate(0, 92, time);
        int amount = settings[1];
        double temp = 11.5 + settings[0] * .4;
        box(38, 65, 162, 83, 0x102936);
        for (int i = 0; i <= 4; i++)
            box(41, 67 + 19 * i, 156, 1, 0x284958);
        for (int i = 0; i <= 154; i++) {
            double fraction = OperationModel.peakFraction(11.5 + 40 * i / 154d);
            box(42 + i, 143 - (int) (fraction * 74), 2, 2, 0x547481);
            box(42 + i, 143 - (int) (fraction * 74 * amount / 100), 2, 2, BLUE);
        }
        int x = 42 + Math.round(154 * settings[0] / 100f);
        int power = (int) Math.round(OperationModel.peakFraction(temp) * amount);
        box(x, 67, 1, 78, GOLD);
        box(x - 2, 141 - Math.round(74 * power / 100f), 5, 5, WHITE);
        label("D-D   " + power + "%", 129, 46, BLUE);
        label(String.format(Locale.ROOT, "%,d kC", Math.round(temp * 1_000_000)).replace(',', ' '), 119, 164, GOLD);
    }

    @Override
    int sliderValue(int row, int value) {
        if (row == 2) {
            int heat = OperationModel.heat(settings[0], settings[1]);
            if (Math.abs(heat - value) <= 3)
                return heat;
        }
        return super.sliderValue(row, value);
    }

    private void balance(int step, float time) {
        if (step == 4)
            example(80, 25, 60);
        else
            example(80, 25, 35);
        demonstrate(step == 4 ? 1 : 2, 60, time);
        int heat = OperationModel.heat(settings[0], settings[1]);
        int cooling = settings[2], delta = heat - cooling;
        bar("opHeat", 57, heat, GOLD, heat + "%");
        bar("opCooling", 82, cooling, BLUE, cooling + "%");
        box(38, 107, 163, 46, 0x102936);
        box(38, 129, 163, 1, 0x466474);
        for (int i = 0; i < 160; i++) {
            int y = 129 - Math.max(-20, Math.min(20, Math.round(i * delta / 200f)));
            box(39 + i, y, 2, 2, delta > 0 ? RED : delta < 0 ? BLUE : GREEN);
        }
        status(delta > 0, delta > 0 ? "opRising" : delta < 0 ? "opFalling" : "opEqual");
    }

    public void draw(int step, float time) {
        switch (step) {
            case 0 -> {
                reactor.draw(ReactorLesson.Step.TRANSFER, time);
                caption(book.tr("opTransfer"), GOLD);
            }
            case 1 -> {
                reactor.shutdown(0, time, null);
                caption("D-D    " + direct + " HE/t", GREEN);
            }
            case 2 -> {
                plant.mode(false, false, false, false, 6);
                plant.draw(6, time, true, 1, 1, 5, 1, 26, 13, 29, -27);
                caption("10 000 mB/t   →   20 000 HE/t", BLUE);
            }
            case 3 -> curve(time);
            case 4, 5 -> balance(step, time);
            case 6 -> {
                float p = ease((time - 20) / 100);
                int heat = 40 + Math.round(20 * p);
                int cooling = 40 + Math.round(20 * ease(time / 100));
                bar("opHeat", 62, heat, GOLD, heat + "%");
                bar("opCooling", 95, cooling, BLUE, cooling + "%");
                bar("opCase", 128, 80, BLUE, (820 - Math.round(12 * (1 - p) * p)) + " °C");
                status(false, heat == cooling ? "opEqual" : "opFalling");
            }
        }
    }

    public void overlay(int step, float time) {
        if (step == 3)
            sliders("opTemp", "opD");
        else if (step == 4 || step == 5)
            sliders("opD", "opSuppress", "opCooling");
        else if (step == 6)
            note("opEdition", 158, 0x754226);
        else
            super.overlay(step, time);
    }
}
