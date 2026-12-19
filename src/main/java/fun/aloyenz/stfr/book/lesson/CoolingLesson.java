package fun.aloyenz.stfr.book.lesson;

import static fun.aloyenz.stfr.block.STFRBlocks.*;

import com.hbm.blocks.ModBlocks;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.items.ModItems;
import fun.aloyenz.funbook.BookScreen;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.MathHelper;

import fun.aloyenz.stfr.reactor.simulation.StfrCoolingConfig;

final class CoolingLesson extends PanelLesson {

    enum Section {

        cooling(2),
        primary(3),
        secondary(3),
        selection(2),
        pumps(3),
        icing(3),
        replacement(3),
        recovery(4);
        final int count;
        Section(int count) {
            this.count = count;
        }
    }

    enum Chapter {

        cooling(Section.cooling),
        circuits(Section.primary, Section.secondary),
        coolants(Section.selection, Section.pumps, Section.icing, Section.replacement),
        recovery(Section.recovery);

        final int count;
        final Section[] sections;
        Chapter(Section... sections) {
            this.sections = sections;
            int total = 0;
            for (Section section : sections)
                total += section.count;
            count = total;
        }

        Section section(int stage) {
            for (Section section : sections) {
                if (stage < section.count)
                    return section;
                stage -= section.count;
            }
            throw new IndexOutOfBoundsException();
        }

        int offset(Section target) {
            int start = 0;
            for (Section section : sections) {
                if (section == target)
                    return start;
                start += section.count;
            }
            throw new IllegalArgumentException();
        }
    }

    private final Chapter chapter;
    private final CoolingScene plant;
    private final ReactorIllustration reactor;
    private final Appendices table;
    private final ItemStack identifier = new ItemStack(ModItems.fluid_identifier_multi);
    private final ItemStack duct = new ItemStack(ModBlocks.fluid_duct_neo);
    private int row;

    CoolingLesson(BookScreen book, Chapter chapter, CoolingScene plant, ReactorIllustration reactor, Appendices table) {
        super(book, chapter.count);
        this.chapter = chapter;
        this.plant = plant;
        this.reactor = reactor;
        this.table = table;
    }

    public int duration(int stage) {
        return 240;
    }

    private float passability(int step, float time) {
        // Example uses the standard sodium profile, 2400 ticks to freeze and 600 to thaw.
        if (step == 0)
            return 1 - MathHelper.clamp((time - 40) / 120, 0, 1);
        return step == 1 ? 0 : MathHelper.clamp((time - 26) / 120, 0, 1);
    }

    private void caption(String key, int color) {
        box(41, 166, 156, 14, 0x0b2330);
        label(book.tr(key), 119, 169, color);
    }

    public void draw(int stage, float time) {
        Section section = chapter.section(stage);
        int step = stage - chapter.offset(section);
        float p = ReactorIllustration.change(time);
        boolean offline = section == Section.icing || section == Section.replacement;
        int highlight = 0;
        if (section == Section.recovery)
            highlight = step == 3 ? 1 + (int) (time % 240 * 7 / 240) : 5 + step;
        plant.mode(offline, section == Section.replacement && step == 1 && time < 140, section == Section.pumps,
                section == Section.icing && step == 0, highlight);
        switch (section) {
            case cooling -> reactor.draw(step == 0 ? ReactorLesson.Step.HEAT : ReactorLesson.Step.TRANSFER, time);
            case primary -> {
                if (step == 0)
                    plant.draw(1, time, true, 1, 1, -17, 1, 1, 13, 28, 16);
                if (step == 1)
                    plant.draw(2, time, true, 1, 1, 0, 1, 17, 13, 31, -69);
                if (step == 2)
                    plant.draw(2, time, false, 1, 1, -6, 1, 7, 4.4f, 41, 28);
                caption(step == 0 ? "coolWater" : step == 1 ? "coolSteam" : "primary", step == 0 ? BLUE : GOLD);
            }
            case secondary -> {
                if (step == 0)
                    plant.draw(2, time, false, 1, 1, -3, 1, 4, 3.8f, 38, 19);
                if (step == 1)
                    plant.draw(3, time, true, 1, 1, 4, 16, 0, 11, 29, -18);
                if (step == 2)
                    plant.draw(4, time, true, 1, 1, 17, 1, 1, 13, 28, -16);
                caption(step == 0 ? "secondary" : step == 1 ? "coolCold" : "coolHot", step == 2 ? RED : GREEN);
            }
            case selection -> {
                var rows = StfrCoolingConfig.catalog();
                if (rows.isEmpty()) {
                    label(book.tr("coolEmpty"), 119, 110, WHITE);
                    return;
                }
                var c = rows.get(0);
                label(Fluids.fromName(c.fluid()).getLocalizedName(), 119, 62, GOLD);
                plant.compareTanks();
                box(74, 108, 90, 5, 0x627b87);
                for (int i = 0; i < 4; i++) {
                    int x = 75 + (int) ((time * .9 + i * 21) % 84);
                    box(x, 108, 5, 5, x < 119 ? GREEN : RED);
                }
                device(port, 119, 110, 33);
                label(step == 0 ? c.heat() + " / mB" : c.freeze() + " °C   /   " + c.full() + " °C", 119, 144, WHITE);
                caption("coolExample", BLUE);
            }
            case pumps -> {
                if (step == 2)
                    plant.draw(4, time, false, 1, .5f + .5f * p, 4, 16, 0, 10, 32, -24);
                else {
                    build.reset();
                    build.controls(false, false, true, time % 24 < 6 && time % 240 < 120);
                    if (step == 0)
                        build.topButton(time % 24 < 6 && time % 240 > 120);
                    if (step == 1) {
                        build.place(4, 1, 0, LOGIC_RECEIVER);
                        build.place(3, 1, 0, DATA_CABLE);
                    }
                    build.place(1, 0, 0, DATA_CABLE);
                    build.place(2, 0, 0, MAINFRAME);
                    build.place(3, 0, 0, DATA_CABLE);
                    build.place(4, 0, 0, LOGIC_RECEIVER);
                    build.focus(2, 0, 0);
                    build.draw(119, 108, 26, 22, 14);
                    if (step == 0)
                        device(modifier, 66, 74, 24);
                    else {
                        box(140, 59, 62, 29, 0x101e28);
                        book.fit(book.tr("coolFlow") + " " + percent(.7f * (.5f + .5f * p)), 144, 63, 54, GREEN);
                        book.fit(book.tr("coolOpen") + " 70%", 144, 76, 54, BLUE);
                    }
                    label(book.tr("txName"), 67, 137, GOLD);
                    label("Mainframe", 130, 151, WHITE);
                }
                caption(step == 0 ? "coolSet" : step == 1 ? "coolFlow" : "coolPower", GREEN);
            }
            case icing -> {
                plant.draw(4, time, false, passability(step, time), step == 0 ? Math.max(0, 1 - time / 40) : 0, 4, 16,
                        0, 11, 30, -23);
                if (step == 2)
                    switchLabel("secondary_heating", 52);
                caption(step == 2 ? "coolPowerOn" : "coolSodium", step == 2 ? GOLD : BLUE);
            }
            case replacement -> {
                if (step == 2) {
                    plant.draw(4, time, false, 1, 0, 14, 0, 0, 16, 20, -25);
                    float t = ease(time / 60);
                    book.sprite(identifier, 174 - 55 * t, 64 + 47 * t, 25, 0, false);
                    caption("coolId", GOLD);
                } else {
                    plant.draw(4, time, false, 1, 0, 17, 1, 1, 12, 30, -16);
                    if (step == 1) {
                        switchLabel("secondary_heating", 51);
                        switchLabel("secondary_drain", 64);
                    }
                    caption(step == 0 ? "coolHot" : "coolDrain", GOLD);
                }
            }
            case recovery -> {
                if (step == 0)
                    plant.draw(5, time, true, 1, 1, 19, 2, 21, 10, 31, -34);
                if (step == 1)
                    plant.draw(6, time, true, 1, 1, 5, 1, 26, 13, 29, -27);
                if (step == 2)
                    plant.draw(7, time, true, 1, 1, -10, 6, 26, 5.1f, 22, -42);
                if (step == 3)
                    plant.draw(7, time, false, 1, 1, 0, 0, 11, 2.54f, 47, -10);
                caption(new String[]{"coolHeater", "coolTurbine", "coolTower", "coolBoth"}[step], GOLD);
            }
        }
    }

    private void switchLabel(String signal, int y) {
        box(57, y, 143, 12, 0x112833);
        book.fit("[+] " + I18n.format("signal.hbmstfr." + signal), 61, y + 2, 135, GREEN);
    }

    private void reading(String key, String value, int color) {
        int y = 155 + row++ * 17;
        book.fit(book.tr(key), 256, y, 102, 0xbad4dd);
        book.fit(value, 361, y, 73, color);
    }

    private String percent(float f) {
        return Math.round(f * 100) + "%";
    }

    public void overlay(int stage, float time) {
        Section section = chapter.section(stage);
        int step = stage - chapter.offset(section);
        float p = ReactorIllustration.change(time), t = ease((time - 20) / 120);
        box(248, 146, 192, 70, 0x796f54);
        box(249, 147, 190, 68, 0x112833);
        row = 0;
        switch (section) {
            case cooling -> {
                reading("coolIn", "90 MW", GOLD);
                reading("coolOut", step == 0 ? "0 MW" : Math.round(90 * t) + " MW", BLUE);
                reading("coolWall", Math.round(620 + (step == 0 ? 180 * t : 180 + 90 * t * (2 - t))) + " °C",
                        step == 0 ? RED : GREEN);
            }
            case primary -> {
                reading("coolWater",
                        (step == 0
                                ? Math.round(3000000 * t)
                                : 3000000 - 21 * Math.min(120, Math.max(0, (int) time - 20))) + " mB",
                        BLUE);
                reading("coolSteam", (step > 0 ? "2100" : "0") + " mB/t", GOLD);
                reading("coolWall", step == 0 ? "85 °C" : "106 °C", WHITE);
            }
            case secondary -> {
                reading("coolCold", Math.round(step == 0 ? 0 : step == 1 ? 200000 * t : 200000 - 20000 * t) + " mB",
                        GREEN);
                reading("coolHot", Math.round(step == 2 ? 20000 * t : 0) + " mB", RED);
                reading("coolFlow", step == 2 ? percent(t) : "0%", BLUE);
            }
            case selection -> {
                var rows = StfrCoolingConfig.catalog();
                if (!rows.isEmpty()) {
                    var c = rows.get(0);
                    if (step == 0) {
                        reading("coolHeat", c.heat() + " / mB", GREEN);
                        reading("coolLimit", c.limit() + " / t", GOLD);
                        reading("coolVolume", c.limit() / c.heat() + " mB/t", BLUE);
                    } else {
                        reading("coolFreezePoint", c.freeze() + " °C", BLUE);
                        reading("coolFull", c.full() + " °C", GOLD);
                        reading("coolPower", c.pump() + " HE/t", GREEN);
                    }
                }
                book.button(book.tr("coolTable") + "  >", 253, 201, 182, 13, true, () -> table.visit(chapter.name()));
            }
            case pumps -> {
                float speed = step == 0
                        ? .50f + .01f * Math.min(5, (int) Math.min(time % 240, 240 - time % 240) / 24)
                        : .5f + .5f * p;
                reading("coolSet", percent(speed), GOLD);
                reading("coolFlow", percent(step == 1 ? .7f * speed : speed), GREEN);
                reading("coolOpen", step == 1 ? "70%" : "100%", BLUE);
                if (step == 2)
                    reading("coolPower", percent(speed * speed), WHITE);
            }
            case icing -> {
                reading("coolOpen", percent(passability(step, time)), BLUE);
                reading("coolPowerOn", book.tr(step == 2 ? "coolOn" : "coolOff"), GOLD);
                reading("coolFlow", step == 0 ? percent(Math.max(0, 1 - time / 40)) : "0%", WHITE);
                reading("coolTime", step == 1 ? "—" : step == 0 ? "× 20" : "× 5", BLUE);
            }
            case replacement -> {
                float left = step == 0 ? 1 : step == 1 ? 1 - t : 0;
                reading("coolCold", Math.round(12000 * left) + " mB", GREEN);
                reading("coolHot", Math.round(8000 * left) + " mB", GOLD);
                reading("coolOpen", "100%", BLUE);
                reading("coolDrain", book.tr(step == 1 ? "coolOn" : "coolOff"), WHITE);
            }
            case recovery -> {
                ItemStack[] machines = {new ItemStack(ModBlocks.heater_heatex), new ItemStack(ModBlocks.machine_boiler),
                        new ItemStack(ModBlocks.machine_industrial_turbine),
                        new ItemStack(ModBlocks.machine_tower_small)};
                for (int i = 0; i < machines.length; i++) {
                    int x = 265 + i % 2 * 95, y = 165 + i / 2 * 32;
                    book.sprite(machines[i], x, y, 25, 0, true);
                    book.fit(book.tr("coolPart" + i), x + 15, y - 4, 61, WHITE);
                }
            }
        }
        if (section == Section.primary || section == Section.secondary)
            book.sprite(duct, 415, 198, 20, 0, true);
    }
}
