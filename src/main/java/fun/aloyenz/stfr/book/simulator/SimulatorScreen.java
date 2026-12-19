package fun.aloyenz.stfr.book.simulator;

import static fun.aloyenz.stfr.book.simulator.SimulatorPanel.Page;
import static fun.aloyenz.stfr.book.simulator.SimulatorPanel.Widget;
import static fun.aloyenz.stfr.reactor.simulation.BookSimulation.Phase.ACCIDENT;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.LongConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiTextField;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.SoundEvent;
import org.apache.logging.log4j.LogManager;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import fun.aloyenz.stfr.Tags;
import fun.aloyenz.stfr.book.lesson.ReactorIllustration;
import fun.aloyenz.stfr.reactor.composite.CompositeCatalog.Substance;
import fun.aloyenz.stfr.reactor.simulation.BookSimulation;
import fun.aloyenz.stfr.reactor.simulation.BookTimeline;
import fun.aloyenz.stfr.sound.STFRSounds;

public final class SimulatorScreen extends SimulatorWidgets {

    private final SimulatorPreviews previews = new SimulatorPreviews(this);
    final SimulatorPhysicsChapter physicsChapter = new SimulatorPhysicsChapter(this);
    final SimulatorShieldChapter shield = new SimulatorShieldChapter(this);
    final SimulatorBalanceChapter balance = new SimulatorBalanceChapter(this);
    final SimulatorExperimentChapter experiments = new SimulatorExperimentChapter(this);
    final SimulatorNavigation navigation = new SimulatorNavigation(this);
    final SimulatorFuelPanel fuelPanel = new SimulatorFuelPanel(this);
    final SimulatorPracticum practice = new SimulatorPracticum(this);
    final SimulatorFiles filesPanel = new SimulatorFiles(this);
    final SimulatorControls controls = new SimulatorControls(this);
    final SimulatorCharts charts = new SimulatorCharts(this);
    final SimulatorPanelEditor editor = new SimulatorPanelEditor(this);

    Minecraft client() {
        return mc;
    }

    FontRenderer font() {
        return fontRenderer;
    }

    public boolean shot(int index) {
        return previews.shot(index);
    }

    static final int[] COLORS = {CYAN, GOLD, 0xff85baff, RED, 0xffd49aff, 0xff9edd77};
    static final double[] SPEED = {.1, .5, 1, 2, 5, 10, 50, 100};
    static final String[] SIDE = {"D", "U", "N", "S", "W", "E"};
    static final int FACTORY = 11;
    SimulatorPanel panel;
    BookTimeline sim;
    BookSimulation s;
    Map<String, Double> values;
    ReactorIllustration scene;
    Path root;
    boolean ru, edit;
    private boolean preview;
    public void enablePreview() {
        preview = true;
    }

    boolean isPreview() {
        return preview;
    }
    boolean previewTip;

    final SimulatorCamera camera = new SimulatorCamera();
    int side = 2, drawer, offset, qty = 100000, noticeTicks, alarmTicks, clock;
    double fraction;
    String notice = "", tip = "", search = "";
    Substance dragging, detail;
    Widget selected;
    GuiTextField field;
    private Consumer<String> submit;
    private String prompt;
    void hold(Runnable action) {
        input.hold(action);
    }

    String tr(String a, String b) {
        return ru ? a : b;
    }

    String[] words(String a, String b) {
        return tr(a, b).split("\\|");
    }

    private String[] titles() {
        return words(
                "Пуск и остановка|Регуляторы|Ядро|Удержание|Стабилизаторы|Корпус|Охлаждение|Состав "
                        + "плазмы|Энергия|Графики|Журнал",
                "Start and " + "stop|Regulators|Core|Containment|Stabilizers|Casing|Cooling|Plasma|Energy|Graphs|Log");
    }

    String phase() {
        return words("Отключён|Блокировка люков|Рубильники|Запуск|В работе|Остановка|Произошла авария",
                "Offline|Locking hatches|Breakers|Starting|Online|Stopping|An accident occurred")[s.phase.ordinal()];
    }

    int count() {
        return FACTORY + panel.pages.size();
    }

    Page page() {
        return panel.pages.get(panel.page - FACTORY);
    }

    String title(int index) {
        return index < FACTORY ? titles()[index] : panel.pages.get(index - FACTORY).title;
    }

    void go(int index) {
        panel.screen = 2;
        panel.page = Math.floorMod(index, count());
        selected = null;
        edit = false;
        drawer = offset = 0;
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }

    @Override
    public void initGui() {
        Keyboard.enableRepeatEvents(true);
        scale = Math.min(width / 508f, height / 280f);
        left = (width - 464 * scale) / 2;
        top = (height - 262 * scale) / 2;
        ru = mc.getLanguageManager().getCurrentLanguage().getLanguageCode().startsWith("ru");
        if (panel != null)
            return;
        root = mc.gameDir.toPath().resolve("stfr-simulator");
        panel = new SimulatorPanel();
        sim = BookTimeline.fresh();
        scene = new ReactorIllustration();
        if (preview)
            return;
        try {
            if (Files.exists(root.resolve("panel.gz")))
                panel = Objects.requireNonNull(BookTimeline.read(root.resolve("panel.gz"), SimulatorPanel.class));
            if (Files.exists(root.resolve("auto.gz")))
                sim = BookTimeline.load(root.resolve("auto.gz"));
        } catch (Exception e) {
            failure(e);
        }
    }

    void failure(Exception e) {
        LogManager.getLogger("STFR").error("Local simulator file", e);
        message(tr("Ошибка файла симулятора", "Simulator file error"));
    }

    @Override
    public void onGuiClosed() {
        silence();
        Keyboard.enableRepeatEvents(false);
        if (preview || sim == null)
            return;
        sim.paused = true;
        try {
            BookTimeline.write(root.resolve("auto.gz"), sim);
            BookTimeline.write(root.resolve("panel.gz"), panel);
        } catch (Exception e) {
            failure(e);
        }
    }

    void message(String text) {
        notice = text;
        noticeTicks = 70;
    }
    private boolean accidentSignalled;
    private final List<PositionedSoundRecord> playing = new ArrayList<>();
    private void playAlarm(SoundEvent sound, float pitch) {
        playing.removeIf(record -> !mc.getSoundHandler().isSoundPlaying(record));
        PositionedSoundRecord record = PositionedSoundRecord.getMasterRecord(sound, Math.max(.5f, pitch));
        playing.add(record);
        mc.getSoundHandler().playSound(record);
    }

    void silence() {
        for (var record : playing)
            mc.getSoundHandler().stopSound(record);
        playing.clear();
    }

    void toggle() {
        if (sim.paused)
            practice.guarded(null, sim::play);
        else
            sim.paused = true;
    }

    @Override
    public void updateScreen() {
        if (field != null)
            field.updateCursorCounter();
        if (noticeTicks > 0)
            noticeTicks--;
        if (!sim.paused) {
            fraction += SPEED[panel.speed];
            while (fraction >= 1) {
                input.tick();
                if (sim.paused)
                    break;
                practice.advance();
                fraction--;
                if (sim.paused) {
                    fraction = 0;
                    break;
                }
            }
        }
        s = sim.state;
        if (!panel.mute && !sim.paused)
            s.alarms(++alarmTicks, this::playAlarm);
        if (!panel.mute && s.phase == ACCIDENT && !accidentSignalled)
            playAlarm(STFRSounds.ALARM_BEEP_2, 1f);
        accidentSignalled = s.phase == ACCIDENT;
        clock++;
    }

    static String num(double n) {
        if (!Double.isFinite(n))
            return "—";
        if (n == (long) n && Math.abs(n) < 1000000000)
            return Long.toString((long) n);
        return String.format(Locale.ROOT, Math.abs(n) >= 1000000 || Math.abs(n) < .01 ? "%.3g" : "%.2f", n);
    }

    void input(String name, String value, Consumer<String> done) {
        field = new GuiTextField(0, fontRenderer, 128, 121, 208, 16);
        field.setMaxStringLength(160);
        field.setText(value);
        field.setFocused(true);
        field.setSelectionPos(0);
        prompt = name;
        submit = done;
    }

    void number(String name, long n, long max, LongConsumer done) {
        number(name, n, 0, max, done);
    }

    void number(String name, long n, long min, long max, LongConsumer done) {
        input(name + "   " + min + " … " + max, "" + n, t -> {
            long v = Long.parseLong(t);
            if (v < min || v > max)
                throw new IllegalArgumentException();
            done.accept(v);
        });
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partial) {
        drawDefaultBackground();
        mx = (int) ((mouseX - left) / scale);
        my = (int) ((mouseY - top) / scale);
        input.clearHits();
        tip = "";
        practice.hoveredCriterion = null;
        if (previewTip) {
            mx = panel.noteX + 70;
            my = panel.noteY + 34;
        }
        s = sim.state;
        values = s.values();
        panel.expand(values);
        GlStateManager.pushMatrix();
        GlStateManager.translate(left, top, 0);
        GlStateManager.scale(scale, scale, 1);
        GlStateManager.disableLighting();
        GlStateManager.disableDepth();
        if (panel.screen == 0) {
            navigation.secondCover();
        } else if (panel.screen == 12) {
            navigation.backCover();
        } else {
            image("first/spread", 0, 464, .19f, .26f, .34f);
            box(17, 14, 204, 234, PAPER);
            box(242, 14, 204, 234, PAPER);
            if (panel.screen == 1)
                navigation.contents();
            else if (panel.screen == 11)
                practice.draw();
            else if (panel.screen == 6)
                shield.draw();
            else if (panel.screen == 9 || panel.screen == 10)
                experiments.draw();
            else if (panel.screen == 7 || panel.screen == 8)
                balance.draw();
            else if (panel.screen == 4 || panel.screen == 5)
                physicsChapter.draw();
            else if (panel.screen == 3) {
                if (math == null)
                    openMath();
                math.draw();
            } else {
                fuelPanel.model();
                button("<", 248, 20, 16, false, () -> go(panel.page - 1));
                button(">", 424, 20, 16, false, () -> go(panel.page + 1));
                mid("§l" + title(panel.page), 266, 22, 156, INK);
                box(248, 37, 192, 1, LINE);
                if (drawer != 0)
                    sheet();
                else {
                    if (panel.page < FACTORY)
                        controls.factory();
                    else
                        editor.custom();
                    button(tr("Оглавление", "Contents"), 248, 229, 61, false, () -> {
                        panel.screen = 1;
                        offset = 0;
                    });
                    button(tr("Панели", "Panels"), 312, 229, 50, false, () -> {
                        openDrawer(6);
                        offset = panel.page / 11 * 11;
                    });
                    button(panel.page < FACTORY
                            ? tr("+ Страница", "+ Page")
                            : edit ? tr("Готово", "Done") : tr("Изменить", "Edit"), 365, 229, 75, edit, () -> {
                                if (panel.page < FACTORY)
                                    editor.addPage(new Page(tr("Мой пульт", "My panel")));
                                else {
                                    edit = !edit;
                                    selected = null;
                                }
                            });
                }
            }
            navigation.bookmarks();
            if (sim.attempt != null && panel.screen == 2)
                practice.checklist();
        }
        if (dragging != null) {
            box(mx - 14, my - 15, 28, 12, DARK);
            mid(dragging.symbol, mx - 14, my - 13, 28, dragging.color | 0xff000000);
        }
        if (field != null) {
            box(0, 0, 464, 262, 0x99000000);
            box(120, 98, 224, 64, PAPER);
            label(prompt, 128, 106, 208, CYAN);
            field.drawTextBox();
            button("Esc", 128, 143, 50, false, () -> field = null);
            button("Enter", 286, 143, 50, true, this::accept);
        }
        if (practice.dialog != null)
            practice.drawDialog();
        if (practice.hoveredCriterion != null && field == null && practice.dialog == null && dragging == null)
            practice.criterionTip(practice.hoveredCriterion);
        else if (noticeTicks > 0 || !tip.isEmpty()) {
            box(78, 248, 308, 13, DARK);
            mid(noticeTicks > 0 ? notice : tip, 80, 250, 304, GOLD);
        }
        GlStateManager.enableDepth();
        GlStateManager.popMatrix();
    }
    SimulatorMathChapter math;

    void openMath() {
        panel.screen = 3;
        offset = drawer = 0;
        if (math == null)
            math = new SimulatorMathChapter(this);
    }

    void formula(String name, int y) {
        mc.getTextureManager().bindTexture(new ResourceLocation(Tags.MODID, "books/math/" + name + ".png"));
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GlStateManager.color(1, 1, 1, 1);
        GlStateManager.alphaFunc(GL11.GL_GREATER, .01f);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        drawModalRectWithCustomSizedTexture(23, y, 0, 0, 192, 36, 192, 36);
        GlStateManager.alphaFunc(GL11.GL_GREATER, .1f);
    }

    void openDrawer(int n) {
        drawer = n;
        offset = 0;
        search = "";
        detail = null;
    }

    boolean editable() {
        if (s.phase != ACCIDENT)
            return true;
        message(phase());
        return false;
    }

    private void sheet() {
        box(246, 39, 196, 205, 0xff243848);
        button("×", 420, 42, 18, false, () -> openDrawer(0));
        if (drawer == 1)
            fuelPanel.fuels();
        if (drawer == 2)
            fuelPanel.circuits();
        if (drawer == 3)
            filesPanel.draw();
        if (drawer == 4)
            editor.configure();
        if (drawer == 5)
            editor.dictionary();
        if (drawer == 6)
            navigation.panelIndex();
        if (drawer == 7)
            navigation.simulatorHelp();
    }

    enum Dialog {

        START,
        WARNING,
        RESULT
    }

    private void accept() {
        try {
            String value = field.getText();
            field = null;
            submit.accept(value);
        } catch (IllegalArgumentException ex) {
            message(tr("Проверьте значение", "Check the value"));
        }
    }

    @Override
    protected void keyTyped(char c, int key) throws IOException {
        if (field != null) {
            if (key == Keyboard.KEY_ESCAPE)
                field = null;
            else if (key == Keyboard.KEY_RETURN || key == Keyboard.KEY_NUMPADENTER)
                accept();
            else
                field.textboxKeyTyped(c, key);
            return;
        }
        if (practice.dialog != null) {
            if (key == Keyboard.KEY_ESCAPE)
                practice.dismiss();
            return;
        }
        if (drawer != 0 && key == Keyboard.KEY_ESCAPE) {
            openDrawer(0);
            return;
        }
        if (panel.screen == 9 || panel.screen == 10) {
            if (key == Keyboard.KEY_LEFT || key == Keyboard.KEY_RIGHT) {
                experiments.turnExperiment(key == Keyboard.KEY_LEFT ? -1 : 1);
                return;
            }
            if (key == Keyboard.KEY_SPACE) {
                toggle();
                return;
            }
        }
        if (panel.screen == 7 || panel.screen == 8) {
            if (key == Keyboard.KEY_LEFT || key == Keyboard.KEY_RIGHT) {
                balance.turnBalance(key == Keyboard.KEY_LEFT ? -1 : 1);
                return;
            }
            if (key == Keyboard.KEY_SPACE) {
                toggle();
                return;
            }
        }
        if (panel.screen == 6) {
            if (key == Keyboard.KEY_LEFT || key == Keyboard.KEY_RIGHT) {
                shield.turnShield(key == Keyboard.KEY_LEFT ? -1 : 1);
                return;
            }
            if (key == Keyboard.KEY_SPACE) {
                toggle();
                return;
            }
        }
        if (panel.screen == 4 || panel.screen == 5) {
            if (key == Keyboard.KEY_LEFT || key == Keyboard.KEY_RIGHT) {
                physicsChapter.turnPhysics(key == Keyboard.KEY_LEFT ? -1 : 1);
                return;
            }
            if (key == Keyboard.KEY_SPACE) {
                toggle();
                return;
            }
        }
        if (panel.screen == 3) {
            if (key == Keyboard.KEY_LEFT || key == Keyboard.KEY_RIGHT) {
                math.turn(key == Keyboard.KEY_LEFT ? -1 : 1);
                return;
            }
            if (key == Keyboard.KEY_SPACE) {
                toggle();
                return;
            }
        }
        if (panel.screen == 2) {
            if (key == Keyboard.KEY_SPACE) {
                toggle();
                return;
            }
            if (key == Keyboard.KEY_LEFT || key == Keyboard.KEY_RIGHT) {
                go(panel.page + (key == Keyboard.KEY_LEFT ? -1 : 1));
                return;
            }
            if (key == Keyboard.KEY_F) {
                openDrawer(drawer == 1 ? 0 : 1);
                return;
            }
        }
        super.keyTyped(c, key);
    }

    private void mouse(int x, int y) {
        mx = (int) ((x - left) / scale);
        my = (int) ((y - top) / scale);
    }

    @Override
    protected void mouseClicked(int x, int y, int button) throws IOException {
        mouse(x, y);
        click = button;
        if (field != null) {
            if (over(128, 143, 50, 13))
                field = null;
            else if (over(286, 143, 50, 13))
                accept();
            else
                field.mouseClicked(mx, my, button);
            return;
        }
        input.click(mx, my);
    }

    @Override
    protected void mouseClickMove(int x, int y, int button, long elapsed) {
        mouse(x, y);
        input.move();
    }

    @Override
    protected void mouseReleased(int x, int y, int button) {
        mouse(x, y);
        input.finish();
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Integer.signum(Mouse.getEventDWheel());
        if (wheel != 0 && practice.dialog == null && field == null && panel.screen == 2 && over(23, 38, 192, 135))
            camera.scroll(wheel);
    }
}
