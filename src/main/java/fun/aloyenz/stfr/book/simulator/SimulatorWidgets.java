package fun.aloyenz.stfr.book.simulator;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.opengl.GL11;

import fun.aloyenz.stfr.Tags;

abstract class SimulatorWidgets extends GuiScreen {

    static final int PAPER = 0xff121f2b, INK = 0xffe6eef0, DIM = 0xff92afc0, CYAN = 0xff62e2d4, GOLD = 0xffffc477,
            RED = 0xffff806f, LINE = 0xff30485b, DARK = 0xff091621;
    float scale, left, top;
    int mx, my, click;
    final SimulatorInput input = new SimulatorInput();

    boolean over(int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    void hit(int x, int y, int w, int h, Runnable action) {
        input.hit(x, y, w, h, action);
    }

    void box(int x, int y, int w, int h, int c) {
        drawRect(x, y, x + w, y + h, c);
    }

    void text(String t, int x, int y, int w, int color, float size, boolean center) {
        // Unicode glyphs use a 16 px atlas. Keep their strokes on small windows.
        float pixels = scale * mc.displayHeight / height;
        if (size < 1)
            size = Math.min(1.2f, Math.max(1f, 2f / pixels));
        float z = Math.min(size, w / (float) Math.max(1, fontRenderer.getStringWidth(t)));
        GlStateManager.pushMatrix();
        GlStateManager.translate(x + (center ? (w - fontRenderer.getStringWidth(t) * z) * .5 : 0), y + (8 - z * 8) * .5,
                0);
        GlStateManager.scale(z, z, 1);
        fontRenderer.drawString(t, 0, 0, color);
        GlStateManager.popMatrix();
    }

    void label(String t, int x, int y, int w, int c) {
        text(t, x, y, w, c, .83f, false);
    }

    void mid(String t, int x, int y, int w, int c) {
        text(t, x, y, w, c, .85f, true);
    }

    void button(String t, int x, int y, int w, boolean active, Runnable fn) {
        boolean hot = over(x, y, w, 13);
        box(x, y, w, 13, hot ? 0xff41677a : active ? 0xff24525b : LINE);
        if (active)
            box(x, y + 12, w, 1, CYAN);
        mid(t, x + 2, y + 2, w - 4, active ? CYAN : INK);
        hit(x, y, w, 13, fn);
    }

    void image(String file, int x, int w, float r, float g, float b) {
        mc.getTextureManager().bindTexture(new ResourceLocation(Tags.MODID, "books/" + file + ".png"));
        GlStateManager.enableBlend();
        GlStateManager.color(r, g, b, 1);
        drawModalRectWithCustomSizedTexture(x, 0, 0, 0, w, 262, w, 262);
        GlStateManager.color(1, 1, 1, 1);
    }

    void clip(int x, int y, int w, int h) {
        // OpenGL expects both corners in framebuffer pixels, independent of GUI scale.
        int factor = new ScaledResolution(mc).getScaleFactor();
        int x0 = Math.round((left + x * scale) * factor), x1 = Math.round((left + (x + w) * scale) * factor);
        int y0 = Math.round((top + y * scale) * factor), y1 = Math.round((top + (y + h) * scale) * factor);
        GL11.glEnable(GL11.GL_SCISSOR_TEST);
        GL11.glScissor(x0, mc.displayHeight - y1, x1 - x0, y1 - y0);
    }

    void lines(String t, int x, int y, int w, int rows, int c) {
        for (String line : fontRenderer.listFormattedStringToWidth(t,
                (int) (w / Math.min(1.2f, Math.max(1f, 2f * height / (scale * mc.displayHeight)))))) {
            if (rows-- <= 0)
                break;
            label(line, x, y, w, c);
            y += 10;
        }
    }
}
