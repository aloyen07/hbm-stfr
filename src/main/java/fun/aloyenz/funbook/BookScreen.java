package fun.aloyenz.funbook;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.IntConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.*;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.RenderItem;
import net.minecraft.client.renderer.texture.ITextureObject;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.fml.relauncher.FMLLaunchHandler;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

public final class BookScreen extends GuiScreen {

    final BookPages pages = new BookPages(this);
    final LessonPlayback playback = new LessonPlayback(this);
    final ConstructionPages construction = new ConstructionPages(this);

    Minecraft client() {
        return mc;
    }

    FontRenderer font() {
        return fontRenderer;
    }

    RenderItem items() {
        return itemRender;
    }

    static final int INK = 0x343535, NAVY = 0x234354, RED = 0x974625, GOLD = 0xf3d99b;
    private static final int W = 464, H = 262;
    final BookData book;
    final Construction guide;
    ItemStack tooltip;
    final StructureView model;
    final ReadingState state;
    private final Map<String, Spread> interactive = new HashMap<>();
    public interface Spread extends Runnable {

        default boolean key(char c, int key) {
            return false;
        }

        default void leave() {
        }
    }
    public void interactive(String id, Spread spread) {
        interactive.put(id, spread);
        registerSpread(id, spread);
    }

    private void leaveSpread() {
        Spread spread = interactive.get(state.page);
        if (spread != null)
            spread.leave();
    }
    final List<Hit> hits = new ArrayList<>();
    float scale, left, top;
    private int mx, my, lastX, lastY, drag = -1;
    IntConsumer sliderDrag;

    public void slider(int x, int y, int width, int value, IntConsumer change) {
        int thumb = x + Math.round(value * width / 100f);
        drawRect(x, y - 2, x + width, y + 2, 0xffb8a578);
        drawRect(x, y - 2, thumb, y + 2, 0xff247782);
        drawRect(thumb - 3, y - 5, thumb + 3, y + 5, 0xff173547);
        drawRect(thumb - 1, y - 3, thumb + 1, y + 3, 0xffffdf98);
        hits.add(new Hit(x - 4, y - 7, width + 9, 15, () -> {
            playback.autoplay = false;
            playback.paused = false;
            sliderDrag = px -> change.accept(MathHelper.clamp(Math.round((px - x) * 100f / width), 0, 100));
            sliderDrag.accept(mx);
        }));
    }

    boolean debug, playing;
    public void enableDebug() {
        debug = FMLLaunchHandler.isDeobfuscatedEnvironment();
    }
    private long middleClick;
    private int ticks;
    private final Map<String, Runnable> spreads = new HashMap<>();
    public void registerSpread(String page, Runnable draw) {
        spreads.put(page, draw);
    }
    private String returnSpread;
    private final Map<String, Runnable> shortcuts = new HashMap<>();
    public void shortcut(String page, Runnable draw) {
        shortcuts.put(page, draw);
    }

    public void followLesson(String page, int step) {
        String source = state.page;
        openLesson(page, step);
        if (on(page))
            returnSpread = source;
    }

    public void openLesson(String page, int step) {
        if (!lessons.containsKey(page) && !page.equals("network"))
            return;
        if (on(page)) {
            playback.lesson().leaving(playback.stage(), 0);
            playback.lesson().stop();
        }
        if (page.equals("network"))
            state.networkStep = MathHelper.clamp(step, 0, network.stages() - 1);
        else
            state.lessonSteps.put(page, MathHelper.clamp(step, 0, lessons.get(page).stages() - 1));
        open(page);
        playback.elapsed = playback.playbackTicks = 0;
    }

    public void goTo(String page) {
        if (book.pages.contains(page))
            open(page);
    }

    boolean focusContents;
    public void focusContents() {
        focusContents = true;
    }

    public BookScreen(BookData book, StructureView model, ReadingState state, Construction guide) {
        this.guide = guide;
        this.book = book;
        this.model = model;
        this.state = state;
        if (!on("backCover") && !book.pages.contains(state.page))
            state.page = "cover";
        state.layer = MathHelper.clamp(state.layer, 1, model.size);
    }

    @Override
    public void initGui() {
        scale = Math.min(width / (W + 44f), height / (H + 18f));
        left = (width - W * scale) / 2;
        top = (height - H * scale) / 2;
    }

    public void previewTableDetail() {
        if (!FMLLaunchHandler.isDeobfuscatedEnvironment())
            return;
        scale = 3.6f / new ScaledResolution(mc).getScaleFactor();
        left = width / 2f - 344 * scale;
        top = height / 2f - 100 * scale;
    }

    public String tr(String key) {
        return book.text(key);
    }

    public String language() {
        return book.language;
    }

    boolean on(String key) {
        return key.equals(state.page);
    }

    void open(String key) {
        leaveSpread();
        returnSpread = null;
        if (!key.equals(state.page)) {
            if (playback.inLesson()) {
                playback.lesson().leaving(playback.stage(), 0);
                playback.lesson().stop();
            }
            playback.elapsed = lessons.containsKey(key) || key.equals("network") && state.networkStep == 0 ? 0 : 100;
        }
        state.page = key;
        focusContents = false;
        playing = false;
        playback.autoplay = false;
        playback.paused = false;
        sliderDrag = null;
        drag = -1;
        state.save();
    }

    private void turn(int delta) {
        if (on("backCover")) {
            if (delta < 0)
                open("appendices");
            return;
        }
        int index = book.pages.indexOf(state.page) + delta;
        if (index == book.pages.size()) {
            open("backCover");
            return;
        }
        if (index >= 0 && index < book.pages.size()) {
            open(book.pages.get(index));
        }
    }

    public void image(String file, int x, int y, int w, int h) {
        mc.getTextureManager().bindTexture(book.asset(file + ".png"));
        GlStateManager.color(1, 1, 1, 1);
        GlStateManager.enableBlend();
        drawModalRectWithCustomSizedTexture(x, y, 0, 0, w, h, w, h);
    }

    public void text(String str, int x, int y, int color, float size, boolean centered) {
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, 0);
        GlStateManager.scale(size, size, 1);
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);
        fontRenderer.drawString(str, centered ? -fontRenderer.getStringWidth(str) / 2 : 0, 0, color);
        GlStateManager.popMatrix();
    }

    boolean inside(int x, int y, int w, int h) {
        return mx >= x && my >= y && mx < x + w && my < y + h;
    }
    static final class Hit {

        final int x, y, w, h;
        final Runnable action;
        Hit(int x, int y, int w, int h, Runnable action) {
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
            this.action = action;
        }
    }

    public void button(String label, int x, int y, int w, int h, boolean active, Runnable action) {
        drawButton(null, label, x, y, w, h, active, action);
    }

    public void numbered(String number, String title, int x, int y, int w, int h, boolean active, Runnable action) {
        drawButton(number, title, x, y, w, h, active, action);
    }

    private void drawButton(String number, String label, int x, int y, int w, int h, boolean active, Runnable action) {
        hits.add(new Hit(x, y, w, h, action));
        boolean hover = inside(x, y, w, h);
        int color = hover ? 0xffb65b32 : active ? 0xff284957 : 0xffdfcea7;
        drawRect(x, y, x + w, y + h, 0xff8d7958);
        drawRect(x + 1, y + 1, x + w - 1, y + h - 1, color);
        int ink = hover || active ? 0xfff3d2 : INK;
        int reserve = number == null ? 4 : 14 + fontRenderer.getStringWidth(number);
        int width = fontRenderer.getStringWidth(label);
        float size = Math.min(1, (w - reserve) / (float) Math.max(1, width));
        if (number != null)
            text(number, x + 5, y + (h - 8) / 2, ink, 1, false);
        text(label, number == null ? x + w / 2 : x + w - 5 - Math.round(width * size), y + (h - (int) (size * 8)) / 2,
                ink, size, number == null);
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partial) {
        playback.partialTick = partial;
        drawDefaultBackground();
        // Bilinear magnification bleeds adjacent glyphs from the tightly packed font atlas.
        // Unicode cells have two texels per GUI unit. Below that scale, keep thin strokes.
        boolean downsample = scale * new ScaledResolution(mc).getScaleFactor() < 2f;
        List<ITextureObject> fonts = new ArrayList<>();
        for (String name : new String[]{"unicode_page_00", "unicode_page_04", "unicode_page_20", "ascii"}) {
            ResourceLocation id = new ResourceLocation("textures/font/" + name + ".png");
            mc.getTextureManager().bindTexture(id);
            ITextureObject texture = mc.getTextureManager().getTexture(id);
            texture.setBlurMipmap(downsample, false);
            fonts.add(texture);
        }
        try {
            drawBook(mouseX, mouseY);
        } finally {
            for (ITextureObject font : fonts) {
                GlStateManager.bindTexture(font.getGlTextureId());
                font.restoreLastBlurMipmap();
            }
        }
    }

    public List<String> chapters() {
        return book.pages.subList(2, book.pages.indexOf("conclusion"));
    }

    public int stageCount(String page) {
        Lesson l = page.equals("network") ? network : page.equals("analyzer") ? analyzer : lessons.get(page);
        return l == null ? 1 : l.stages();
    }

    public int missing(String page) {
        for (int i = 0; i < stageCount(page); i++)
            if (!state.visited.contains(page + "/" + i))
                return i;
        return -1;
    }

    public void resumeChapter(String page) {
        int step = missing(page);
        if (step < 0)
            return;
        if (page.equals("analyzer"))
            state.sceneStep = step;
        else if (page.equals("network"))
            state.networkStep = step;
        else if (lessons.containsKey(page))
            state.lessonSteps.put(page, step);
        open(page);
        returnSpread = "conclusion";
    }

    private void drawBook(int mouseX, int mouseY) {
        if (chapters().contains(state.page)
                && state.visited.add(state.page + "/" + (playback.inLesson() ? playback.stage() : 0)))
            state.save();
        hits.clear();
        tooltip = null;
        mx = (int) ((mouseX - left) / scale);
        my = (int) ((mouseY - top) / scale);
        GlStateManager.pushMatrix();
        GlStateManager.translate(left, top, 0);
        GlStateManager.scale(scale, scale, 1);
        GlStateManager.disableDepth();
        if (on("backCover")) {
            image("back_cover", 120, 0, 224, 262);
            text(tr("publisher"), 232, 160, GOLD, 1, true);
            text(tr("colophon1"), 232, 183, GOLD, .9f, true);
            text(tr("colophon2"), 232, 194, GOLD, .9f, true);
            button("<", 144, 218, 22, 16, false, () -> turn(-1));
            button(tr("contents"), 171, 218, 100, 16, false, () -> open("contents"));
            button(tr("cover"), 276, 218, 44, 16, false, () -> open("cover"));
        } else if (on("cover")) {
            image("cover", 120, 0, 224, 262);
            text("§lSTFR", 232, 27, GOLD, 2.6f, true);
            text(tr("title").toUpperCase(Locale.ROOT), 232, 177, GOLD, 1.25f, true);
            text(tr("edition") + "    /    0047", 232, 193, GOLD, .85f, true);
            button(tr("start") + "  >", 189, 217, 86, 19, true, () -> open("contents"));
        } else {
            image("spread", 0, 0, W, H);
            text("§lSTFR   /   " + tr("edition"), 23, 17, NAVY, 1, false);
            text(tr(state.page), 248, 17, NAVY, 1, false);
            List<String> tabs = book.pages.subList(1, book.pages.size());
            int leftCount = (tabs.size() + 1) / 2;
            int pitch = Math.min(17, 240 / leftCount);
            for (int i = 0; i < tabs.size(); i++) {
                String id = tabs.get(i);
                boolean leftSide = i < leftCount;
                int row = leftSide ? i : i - leftCount;
                button(i == 0 ? "=" : pages.number(i), leftSide ? -17 : W - 3, 12 + row * pitch, 20, pitch - 1, on(id),
                        () -> open(id));
            }
            if (on("contents"))
                pages.contents();
            if (on("intro")) {
                pages.article(0, 23);
                pages.article(1, 248);
            }
            if (on("materials"))
                construction.materials();
            if (on("structure"))
                construction.structure();
            if (playback.inLesson())
                playback.demonstration();
            if (spreads.containsKey(state.page))
                spreads.get(state.page).run();
            button("<", 23, 232, 23, 14, true, () -> turn(-1));
            button(tr(on("contents") ? "cover" : "contents"), 51, 232,
                    returnSpread != null || shortcuts.containsKey(state.page) ? 60 : 85, 14, false,
                    () -> open(on("contents") ? "cover" : "contents"));
            if (returnSpread != null) {
                String source = returnSpread;
                button("<  " + tr(source), 115, 232, 100, 14, true, () -> open(source));
            } else if (shortcuts.containsKey(state.page))
                shortcuts.get(state.page).run();
            text(on("contents") ? "" : pages.number(book.pages.indexOf(state.page) - 1), 393, 235, INK, .9f, true);
            button(">", 417, 232, 23, 14, true, () -> turn(1));
        }
        if (debug) {
            for (Hit hit : hits)
                outline(hit.x, hit.y, hit.w, hit.h);
            outline(23, 35, 192, 190);
            outline(248, 35, 192, 190);
            text(mx + ", " + my + "   " + state.page + "  Y=" + state.layer, 242, 235, RED, .85f, false);
        }
        GlStateManager.popMatrix();
        GlStateManager.color(1, 1, 1, 1);
        GlStateManager.enableDepth();
        if (tooltip != null && mc.player != null)
            renderToolTip(tooltip, mouseX, mouseY);
    }

    private void outline(int x, int y, int w, int h) {
        drawRect(x, y, x + w, y + 1, 0xaae73457);
        drawRect(x, y + h - 1, x + w, y + h, 0xaae73457);
        drawRect(x, y, x + 1, y + h, 0xaae73457);
        drawRect(x + w - 1, y, x + w, y + h, 0xaae73457);
    }

    public void fit(String value, int x, int y, int width, int color) {
        text(value, x, y, color, Math.min(1f, width / (float) Math.max(1, fontRenderer.getStringWidth(value))), false);
    }

    public interface Lesson {

        void draw(int step, float time);

        default int duration(int stage) {
            return STAGE_TICKS;
        }

        default ItemStack item(int index) {
            return ItemStack.EMPTY;
        }

        default void overlay(int step, float time) {
        }

        int stages();

        default void tick(int stage, int elapsed) {
        }

        default void stop() {
        }

        default boolean replayFromStart() {
            return false;
        }

        default boolean click(int stage, int x, int y) {
            return false;
        }

        default void leaving(int stage, int direction) {
        }
    }

    Lesson analyzer, network;
    final Map<String, Lesson> lessons = new HashMap<>();

    public void registerLesson(String page, Lesson lesson) {
        lessons.put(page, lesson);
        int saved = state.lessonSteps.getOrDefault(page, 0);
        state.lessonSteps.put(page, MathHelper.clamp(saved, 0, lesson.stages() - 1));
    }

    private static final int STAGE_TICKS = 200;

    public void setLessons(Lesson analyzer, Lesson network) {
        this.analyzer = analyzer;
        this.network = network;
        state.sceneStep = MathHelper.clamp(state.sceneStep, 0, analyzer.stages() - 1);
        state.networkStep = MathHelper.clamp(state.networkStep, 0, network.stages() - 1);
    }

    public String previewClick(int x, int y) {
        if (FMLLaunchHandler.isDeobfuscatedEnvironment())
            mouseClicked(Math.round(left + x * scale), Math.round(top + y * scale), 0);
        return state.page;
    }

    public void previewLessonFrame(int tick) {
        if (FMLLaunchHandler.isDeobfuscatedEnvironment()) {
            playback.elapsed = tick;
            playback.playbackTicks = tick;
            playback.paused = true;
        }
    }

    public boolean isAutoplay() {
        return playback.autoplay;
    }

    public void sprite(ItemStack stack, float x, float y, float size, float angle, boolean recipe) {
        if (size < 1 || stack.isEmpty())
            return;
        if (recipe) {
            int x0 = Math.round(x - size / 2), y0 = Math.round(y - size / 2);
            pages.recipeLink(stack, x0, y0, (int) size);
            if (inside(x0, y0, (int) size, (int) size))
                drawRect(x0, y0, x0 + (int) size, y0 + (int) size, 0x55d6ac67);
        }
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, 0);
        GlStateManager.rotate(angle, 0, 0, 1);
        GlStateManager.scale(size / 16, size / 16, 1);
        GlStateManager.color(1, 1, 1, 1);
        // GUI text and the 3D preview leave depth testing disabled. Baked items and
        // HBM item renderers both need their own back faces hidden.
        GlStateManager.depthMask(true);
        GlStateManager.enableDepth();
        RenderHelper.enableGUIStandardItemLighting();
        itemRender.renderItemAndEffectIntoGUI(stack, -8, -8);
        RenderHelper.disableStandardItemLighting();
        GlStateManager.popMatrix();
        GlStateManager.disableDepth();
        GlStateManager.enableBlend();
    }

    /** Probe the same orthographic ray as a click, in plate-local coordinates. */
    public BlockPos pickBlock(double x, double y) {
        return model.pick(state, x - 96, y - 75, 150);
    }

    @Override
    public void updateScreen() {
        if (playback.inLesson() && !playback.paused) {
            playback.elapsed++;
            playback.lesson().tick(playback.stage(), playback.elapsed);
            if (on("analyzer") && playback.lastStage() && playback.elapsed == 16 && mc.player != null)
                mc.player.playSound(SoundEvents.BLOCK_ANVIL_LAND, .45f, 1);
            if (playback.autoplay && ++playback.playbackTicks >= playback.lesson().duration(playback.stage())) {
                if (playback.lastStage())
                    playback.autoplay = false;
                else {
                    playback.advanceLesson(1);
                    playback.autoplay = true;
                }
            }
        }
        if (playing && ++ticks % 8 == 0) {
            if (state.layer == model.size)
                playing = false;
            else
                construction.step(1);
        }
    }

    @Override
    protected void mouseClicked(int x, int y, int button) {
        mx = lastX = (int) ((x - left) / scale);
        my = lastY = (int) ((y - top) / scale);
        if (button == 0)
            for (int i = hits.size() - 1; i >= 0; i--) {
                Hit h = hits.get(i);
                if (inside(h.x, h.y, h.w, h.h)) {
                    h.action.run();
                    return;
                }
            }
        if (playback.inLesson() && button <= 1 && inside(23, 36, 192, 150)) {
            if (playback.lesson().click(playback.stage(), mx, my))
                return;
            playback.advanceLesson(1);
            return;
        }
        if (on("structure") && inside(248, 36, 192, 150)) {
            if (button == 1) {
                construction.select(pickBlock((x - left) / scale - 248, (y - top) / scale - 36), isShiftKeyDown());
                return;
            }
            drag = button;
            if (button == 2) {
                long time = Minecraft.getSystemTime();
                if (time - middleClick < 300)
                    construction.reset();
                middleClick = time;
            }
        }
    }

    @Override
    protected void mouseReleased(int x, int y, int button) {
        drag = -1;
        sliderDrag = null;
    }

    @Override
    protected void mouseClickMove(int x, int y, int button, long elapsed) {
        int px = (int) ((x - left) / scale), py = (int) ((y - top) / scale);
        if (sliderDrag != null) {
            sliderDrag.accept(px);
            return;
        }
        int dx = px - lastX, dy = py - lastY;
        lastX = px;
        lastY = py;
        if (drag == 0) {
            state.yaw += dx;
            state.pitch = MathHelper.clamp(state.pitch + dy, -90, 90);
        } else if (drag == 2) {
            state.dx += dx;
            state.dy += dy;
        }
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0)
            return;
        if (on("materials") && !guide.materials.isEmpty())
            state.materialsPage = MathHelper.clamp(state.materialsPage + (wheel > 0 ? -1 : 1), 0,
                    (guide.materials.size() - 1) / 6);
        else if (on("structure") && inside(248, 36, 192, 150))
            state.zoom = MathHelper.clamp(state.zoom * (wheel > 0 ? 1.15f : .87f), .4f, 4);
    }

    @Override
    protected void keyTyped(char c, int key) throws IOException {
        Spread spread = interactive.get(state.page);
        if (spread != null && spread.key(c, key))
            return;
        if (key == Keyboard.KEY_F8 && FMLLaunchHandler.isDeobfuscatedEnvironment())
            debug = !debug;
        else if (playback.inLesson()
                && (key == Keyboard.KEY_SPACE || key == Keyboard.KEY_LEFT || key == Keyboard.KEY_RIGHT))
            playback.advanceLesson(key == Keyboard.KEY_LEFT ? -1 : 1);
        else if (on("structure") && key == Keyboard.KEY_SPACE) {
            playing = !playing;
            if (state.mode == 0)
                state.mode = 1;
        } else if (on("structure") && key == Keyboard.KEY_R)
            construction.reset();
        else if (on("structure") && (key == Keyboard.KEY_LEFT || key == Keyboard.KEY_RIGHT))
            construction.step(key == Keyboard.KEY_LEFT ? -1 : 1);
        else if (key == Keyboard.KEY_PRIOR || key == Keyboard.KEY_LEFT)
            turn(-1);
        else if (key == Keyboard.KEY_NEXT || key == Keyboard.KEY_RIGHT || key == Keyboard.KEY_RETURN)
            turn(1);
        else
            super.keyTyped(c, key);
    }

    @Override
    public void onGuiClosed() {
        leaveSpread();
        if (playback.inLesson()) {
            playback.lesson().leaving(playback.stage(), 0);
            playback.lesson().stop();
        }
        state.save();
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
