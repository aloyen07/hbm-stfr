package fun.aloyenz.stfr.book.simulator;

import static fun.aloyenz.stfr.book.simulator.SimulatorScreen.*;
import static fun.aloyenz.stfr.reactor.simulation.BookSimulation.Phase.ACCIDENT;

import java.util.function.IntConsumer;
import java.util.function.IntFunction;

import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;

import fun.aloyenz.stfr.Tags;

final class SimulatorNavigation {

    private final SimulatorScreen screen;

    SimulatorNavigation(SimulatorScreen screen) {
        this.screen = screen;
    }

    void backCover() {
        binding(true);
        screen.client().getTextureManager().bindTexture(new ResourceLocation(Tags.MODID, "books/second/fox.png"));
        Gui.drawModalRectWithCustomSizedTexture(160, 23, 0, 0, 144, 120, 144, 120);
        screen.mid(screen.tr("published_by"), 140, 158, 184, CYAN);
        screen.text("HeyCraftGPTMakeSomeThingsWithoutMistakes", 138, 172, 188, INK, 1, true);
        screen.mid(screen.tr("fox_drawn_with_a_mouse"), 140, 190, 184, CYAN);
        screen.mid(screen.tr("the_mouse_survived"), 140, 201, 184, CYAN);
        screen.button("<", 144, 220, 22, false, () -> screen.panel.screen = 11);
        screen.button(screen.tr("contents"), 171, 220, 100, false, () -> {
            screen.panel.screen = 1;
            screen.offset = 0;
        });
        screen.button(screen.tr("cover"), 276, 220, 44, false, () -> screen.panel.screen = 0);
    }

    private void binding(boolean back) {
        GlStateManager.enableBlend();
        screen.client().getTextureManager().bindTexture(new ResourceLocation(Tags.MODID, "books/first/cover.png"));
        GlStateManager.pushMatrix();
        GlStateManager.translate(232, 0, 0);

        coverLayer(back, .39f, .56f, .56f);
        // Brighten the foil while keeping dark areas of the cloth dark.
        GlStateManager.blendFunc(GL11.GL_SRC_COLOR, GL11.GL_ONE);
        coverLayer(back, .51f, .82f, 1f);
        coverLayer(back, 0f, 0f, 1f);
        GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GlStateManager.color(1, 1, 1, 1);
        GlStateManager.popMatrix();
    }

    private void coverLayer(boolean back, float r, float g, float b) {
        GlStateManager.color(r, g, b, 1);
        if (!back) {
            Gui.drawModalRectWithCustomSizedTexture(-112, 0, 0, 0, 224, 262, 224, 262);
            return;
        }
        // Repeat plain cloth in place of the front emblem, keeping one foil rule.
        Gui.drawModalRectWithCustomSizedTexture(-112, 0, -224, 0, 224, 58, -224, 262);
        for (int y = 58; y < 150; y += 23)
            Gui.drawModalRectWithCustomSizedTexture(-112, y, -224, 25, 224, 23, -224, 262);
        Gui.drawModalRectWithCustomSizedTexture(-112, 150, -224, 166, 224, 36, -224, 262);
        Gui.drawModalRectWithCustomSizedTexture(-112, 186, -224, 24, 224, 18, -224, 262);
        Gui.drawModalRectWithCustomSizedTexture(-112, 204, -224, 204, 224, 58, -224, 262);
    }

    void secondCover() {
        binding(false);
        screen.text("§lSTFR", 150, 33, 164, INK, 2.6f, true);
        screen.text(screen.tr("reactor_physics"), 149, 178, 166, INK, 1.25f, true);
        screen.text(screen.tr("edition_ii") + "    /    0038", 146, 192, 172, CYAN, .85f, true);
        boolean hot = screen.over(189, 217, 86, 19);
        screen.box(189, 217, 86, 19, hot ? INK : CYAN);
        screen.box(190, 218, 84, 17, hot ? LINE : 0xff24525b);
        screen.mid(screen.tr("open") + "  >", 189, 222, 86, INK);
        screen.hit(189, 217, 86, 19, () -> screen.panel.screen = 1);
    }

    private void bookmark(boolean leftSide, int number, boolean active, String name, Runnable jump) {
        int x = leftSide ? -17 : 461, y = 12 + (leftSide ? number : number - 1) * 18;
        boolean hot = screen.over(x, y, 20, 16);
        screen.box(x, y, 20, 16, hot ? INK : active ? CYAN : LINE);
        screen.box(x + 1, y + 1, 18, 14, active ? 0xff24525b : hot ? LINE : PAPER);
        screen.mid(number == 0 ? "=" : number < 10 ? "0" + number : "" + number, x, y + 4, 20, active ? CYAN : INK);
        if (hot && screen.field == null)
            screen.tip = name;
        screen.hit(x, y, 20, 16, jump);
    }

    void bookmarks() {
        int chapter = screen.panel.screen - 1;
        for (int i = 0; i <= 10; i++) {
            int id = i;
            bookmark(true, id, chapter == id, id == 0 ? screen.tr("contents") : chapterName(id), () -> {
                if (chapter == id)
                    return;
                screen.openDrawer(0);
                screen.edit = false;
                screen.selected = null;
                if (id == 1)
                    screen.go(screen.panel.page);
                else if (id == 2)
                    screen.openMath();
                else
                    screen.panel.screen = id + 1;
            });
        }
        switch (chapter) {
            case 1 -> pageTabs(FACTORY, screen.panel.page, screen::title, screen::go);
            case 2 -> {
                var names = mathHeadings();
                pageTabs(names.length, screen.panel.mathPage, i -> names[i], i -> screen.panel.mathPage = i);
            }
            case 3, 4 -> pageTabs(4, screen.physicsChapter.lesson().page,
                    i -> screen.physicsChapter.lesson().spread(screen.lessons, i).title(),
                    i -> screen.physicsChapter.turnPhysics(i - screen.physicsChapter.lesson().page));
            case 5 ->
                pageTabs(5, screen.panel.shieldPage, i -> screen.shield.containment.text(i, screen.lessons).title(),
                        i -> screen.shield.turnShield(i - screen.panel.shieldPage));
            case 6, 7 -> {
                var lab = screen.balance.balanceLab();
                pageTabs(lab.count(), lab.index(), i -> lab.text(screen.lessons, i).title(),
                        i -> screen.balance.turnBalance(i - lab.index()));
            }
            case 8, 9 -> {
                int base = chapter == 8 ? 0 : 5;
                pageTabs(chapter == 8 ? 5 : 4, screen.experiments.experiment().page - base,
                        i -> ExperimentLesson.text(screen.lessons, base + i).title(),
                        i -> screen.experiments.experiment().turn(base + i));
            }
        }
    }

    private void pageTabs(int count, int current, IntFunction<String> name, IntConsumer jump) {
        for (int i = 0; i < count; i++) {
            int page = i;
            bookmark(false, i + 1, i == current, name.apply(i), () -> {
                if (page != current || screen.drawer != 0)
                    jump.accept(page);
            });
        }
    }

    String[] mathHeadings() {
        return screen.words("list.capsule_to_core_heat_capacity", 4);
    }

    private String chapterName(int n) {
        return switch (n) {
            case 1 -> screen.tr("simulator");
            case 2 -> screen.tr("core_mathematics");
            case 3 -> screen.tr("fusion_reaction");
            case 4 -> screen.tr("core_rotation");
            case 5 -> screen.tr("plasma_confinement");
            case 6 -> screen.tr("thermal_balance");
            case 7 -> screen.tr("energy_balance");
            case 8 -> screen.tr("fuel_mixture_physics");
            case 10 -> screen.tr("practicum");
            case 9 -> screen.tr("dynamic_stability");
            default -> throw new IllegalArgumentException();
        };
    }

    void contents() {
        screen.mid(screen.tr("stfr_edition_ii"), 23, 23, 192, CYAN);
        screen.box(23, 36, 192, 1, LINE);
        screen.label(screen.tr("lusing_this_volume"), 27, 48, 184, INK);
        screen.lines(screen.tr("start_the_reactor_in_the_simulator_panels"), 27, 65, 183, 5, DIM);
        screen.lines(screen.tr("choose_take_core_snapshot_in_chapters_2"), 27, 121, 183, 6, INK);
        screen.box(23, 188, 192, 1, LINE);
        screen.label(screen.tr("reactor"), 27, 198, 66, DIM);
        screen.mid(screen.phase(), 94, 198, 116, screen.s.phase == ACCIDENT ? RED : CYAN);
        screen.mid((screen.sim.paused ? screen.tr("paused") : screen.tr("running")) + "   /   "
                + num(screen.sim.cursor / 20D) + " " + screen.tr("s"), 23, 212, 192, DIM);
        screen.button(screen.tr("cover"), 23, 229, 70, false, () -> screen.panel.screen = 0);
        screen.button(screen.sim.paused ? screen.tr("resume") : screen.tr("pause"), 97, 229, 118, !screen.sim.paused,
                screen::toggle);

        screen.mid(screen.tr("lcontents"), 248, 23, 192, GOLD);
        screen.box(248, 36, 192, 1, LINE);
        chapter(1, chapterName(1), screen.tr("start_control_and_shutdown"), () -> screen.go(screen.panel.page));
        chapter(2, chapterName(2), screen.tr("composition_pressure_and_heat"), screen::openMath);
        chapter(3, chapterName(3), screen.tr("rate_consumption_and_energy"), () -> screen.panel.screen = 4);
        chapter(4, chapterName(4), screen.tr("drive_and_drag"), () -> screen.panel.screen = 5);
        chapter(5, chapterName(5), screen.tr("shield_stress_and_integrity"), () -> screen.panel.screen = 6);
        chapter(6, chapterName(6), screen.tr("transfer_and_cooling"), () -> screen.panel.screen = 7);
        chapter(7, chapterName(7), screen.tr("generation_costs_and_efficiency"), () -> screen.panel.screen = 8);
        chapter(8, chapterName(8), screen.tr("ratios_and_comparison"), () -> screen.panel.screen = 9);
        chapter(9, chapterName(9), screen.tr("feedback_and_oscillation"), () -> screen.panel.screen = 10);
        chapter(10, chapterName(10), screen.tr("operator_assessment"), () -> screen.panel.screen = 11);
    }

    private void chapter(int number, String name, String summary, Runnable open) {
        int y = 38 + 21 * (number - 1);
        boolean hot = screen.over(248, y, 192, 20);
        screen.box(248, y, 192, 20, hot ? LINE : DARK);
        screen.box(248, y, 2, 20, hot ? GOLD : CYAN);
        screen.label(number < 10 ? "0" + number : "10", 256, y + 2, 18, CYAN);
        screen.label("§l" + name, 277, y + 2, 145, INK);
        screen.mid(">", 422, y + 2, 13, hot ? GOLD : INK);
        screen.label(summary, 277, y + 11, 155, DIM);
        screen.hit(248, y, 192, 20, open);
    }

    void panelIndex() {
        screen.label(screen.tr("simulator_panels"), 251, 44, 164, CYAN);
        for (int i = screen.offset; i < Math.min(screen.count(), screen.offset + 11); i++) {
            int n = i;
            screen.button((i + 1) + "    " + screen.title(i), 250, 59 + 15 * (i - screen.offset), 188,
                    i == screen.panel.page, () -> screen.go(n));
        }
        if (screen.count() > 11)
            pager(screen.count(), 11, 226);
        screen.button(screen.tr("help"), 292, 226, 104, false, () -> screen.openDrawer(7));
    }

    void simulatorHelp() {
        String[] help = screen.words("list.drag_to_rotate_scroll_to_zoom_cut_space_pauses_time_pick_a_point_on", 4);
        screen.label(screen.tr("controls"), 251, 44, 164, CYAN);
        for (int i = 0; i < 4; i++)
            screen.lines(help[i], 252, 59 + 41 * i, 184, 4, INK);
        screen.button(screen.tr("back_to_panels"), 250, 226, 188, false, () -> screen.openDrawer(6));
    }

    void pager(int total, int size, int y) {
        screen.button("<", 248, y, 26, false, () -> screen.offset = Math.max(0, screen.offset - size));
        if (screen.drawer != 6)
            screen.mid((screen.offset / size + 1) + " / " + Math.max(1, (total + size - 1) / size), 277, y + 2, 134,
                    DIM);
        screen.button(">", 414, y, 26, false, () -> {
            if (screen.offset + size < total)
                screen.offset += size;
        });
    }
}
