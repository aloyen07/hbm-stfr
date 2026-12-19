package fun.aloyenz.stfr.book.lesson;

import static fun.aloyenz.stfr.block.STFRBlocks.*;

import java.util.Locale;

import com.hbm.blocks.ModBlocks;
import com.hbm.items.ModItems;
import fun.aloyenz.funbook.BookScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.SoundEvent;
import org.lwjgl.opengl.GL11;

import fun.aloyenz.stfr.item.STFRItems;
import fun.aloyenz.stfr.reactor.composite.CompositeRegistry;
import fun.aloyenz.stfr.reactor.fuel.StfrFuelInputs;
import fun.aloyenz.stfr.reactor.simulation.StfrFuelFeed;
import fun.aloyenz.stfr.sound.STFRSounds;

final class FuelLesson extends PanelLesson {

    static final int DEUTERIUM = 0x559aff, HELIUM = 0x82e4ac;
    private final StfrFuelInputs inputs = new StfrFuelInputs();
    private static final EnumFacing[] FACES = {EnumFacing.NORTH, EnumFacing.EAST, EnumFacing.SOUTH, EnumFacing.WEST,
            EnumFacing.UP, EnumFacing.DOWN};
    private static final String[] CODES = {"N", "E", "S", "W", "U", "D"};
    private int selected;
    private final FuelScene rig = new FuelScene();
    private final Appendices tables;
    private final ReactorIllustration reactor;
    private final ItemStack normal = new ItemStack(STFRItems.FUEL_CAPSULE);
    private final ItemStack magnetic = new ItemStack(STFRItems.MAGNETIC_FUEL_CAPSULE);
    private final ItemStack filler = new ItemStack(CAPSULE_FILLER);
    private final ItemStack magFiller = new ItemStack(MAGNETIC_CAPSULE_FILLER);
    private final ItemStack id = new ItemStack(ModItems.fluid_identifier_multi);
    private final ItemStack tank = new ItemStack(ModBlocks.machine_fluidtank);
    private final ItemStack compressor = new ItemStack(ModBlocks.machine_compressor);
    private static final String[] COMMON = {"deuterium", "tritium", "helium3"};

    FuelLesson(BookScreen book, ReactorIllustration reactor, Appendices tables) {
        super(book, 9);
        inputs.supported(63);
        inputs.setAll(35);
        this.reactor = reactor;
        this.tables = tables;
        stage(1, normal, magnetic, magFiller);
        stage(2, filler, new ItemStack(FUEL_SLOT), id);
        stage(4, normal, new ItemStack(FUEL_SLOT));
        stage(8, port, new ItemStack(ModBlocks.fluid_duct_neo), tank);
    }

    public int duration(int step) {
        return 240;
    }

    private void play(SoundEvent event, float volume, float pitch) {
        Minecraft.getMinecraft().getSoundHandler().playSound(new PositionedSoundRecord(event.getSoundName(),
                SoundCategory.BLOCKS, volume, pitch, false, 0, ISound.AttenuationType.NONE, 0, 0, 0));
    }

    public void tick(int stage, int elapsed) {
        if (Minecraft.getMinecraft().player == null)
            return;
        if (stage == 2 && elapsed == 42 || stage == 4 && elapsed == 10)
            play(STFRSounds.SLIDE_IN, 1, 1);
        if (stage == 4 && elapsed == 60)
            play(STFRSounds.CLACK_IN, 1, 1);
        if (stage != 3)
            return;
        switch (elapsed) {
            case 18 -> {
                play(SoundEvents.BLOCK_LEVER_CLICK, .3f, .6f);
                play(STFRSounds.CLACK_IN, 1, 1);
                play(STFRSounds.CAPSULE_FILLER, .7f, 2);
            }
            case 143 -> play(SoundEvents.BLOCK_LEVER_CLICK, .3f, .5f);
            case 158 -> play(STFRSounds.CLACK_OUT, 1, 1);
            case 173 -> play(STFRSounds.SLIDE_OUT, 1, 1);
        }
    }

    private void caption(String key) {
        box(32, 165, 174, 15, 0x0b2330);
        book.fit(book.tr(key), 38, 169, 162, GOLD);
    }

    private void common(float time) {
        for (int i = 0; i < COMMON.length; i++) {
            var s = CompositeRegistry.current().substances.get(COMMON[i]);
            if (s == null)
                continue;
            int x = 60 + 59 * i;
            box(x - 26, 69, 52, 75, 0x112c3b);
            box(x - 26, 69, 52, 2, s.color);
            for (int j = 0; j < 8; j++) {
                double a = time * .03 + j * Math.PI / 4;
                box(x + (int) (17 * Math.cos(a)) - 1, 97 + (int) (17 * Math.sin(a)), 3, 3, s.color);
            }
            book.text(s.symbol, x, 93, WHITE, 1.2f, true);
            book.fit(Appendices.name(s), x - 22, 125, 45, WHITE);
        }
        caption("fuelCommon");
    }

    private void pair(int x, boolean mag) {
        box(x - 41, 65, 82, 88, 0x112c3b);
        label(book.tr(mag ? "fuelMag" : "fuelStd"), x, 72, mag ? 0xc489ff : BLUE);
        device(mag ? magFiller : filler, x - 16, 105, 28);
        device(mag ? magnetic : normal, x + 20, 105, 27);
        label(mag ? "16 000 mB" : "100 000 mB", x, 133, WHITE);
    }

    private void pressureLine() {
        box(34, 56, 170, 28, 0x0b2330);
        device(tank, 48, 69, 21);
        box(58, 68, 133, 2, BLUE);
        for (int i = 1; i <= 5; i++) {
            int x = 49 + i * 28;
            book.sprite(compressor, x, 65, 16, 0, true);
            book.text(i + " PU", x, 75, WHITE, .72f, true);
        }
    }

    private void composition(float time) {
        int he = heliumShare(time);
        ring(119, 103, 46, he, HELIUM);
        label("D-D", 119, 99, WHITE);
        label("D  " + (100 - he) + "%", 66, 155, BLUE);
        label("He4  " + he + "%", 162, 155, HELIUM);
    }

    static void ring(int x, int y, int radius, int share, int tint) {
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, 0);
        GlStateManager.disableTexture2D();
        GlStateManager.disableCull();
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder b = tess.getBuffer();
        b.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        for (int i = 0; i < 100; i++) {
            int color = i < share ? tint : DEUTERIUM;
            double a = i * Math.PI / 50 - Math.PI / 2, next = a + Math.PI / 50;
            vertex(b, a, radius - 12, color);
            vertex(b, a, radius, color);
            vertex(b, next, radius, color);
            vertex(b, next, radius - 12, color);
        }
        tess.draw();
        GlStateManager.enableCull();
        GlStateManager.enableTexture2D();
        GlStateManager.color(1, 1, 1, 1);
        GlStateManager.popMatrix();
    }

    private static void vertex(BufferBuilder b, double angle, int radius, int color) {
        b.pos(radius * Math.cos(angle), radius * Math.sin(angle), 0)
                .color(color >> 16, color >> 8 & 255, color & 255, 255).endVertex();
    }

    private int heliumShare(float time) {
        return Math.round(70 * ReactorIllustration.change(time));
    }

    private void channels(float time) {
        for (int i = 0; i < FACES.length; i++) {
            int level = inputs.get(FACES[i]);
            int x = i % 2 == 0 ? 29 : 165, y = 68 + i / 2 * 35;
            int direction = i % 2 == 0 ? 1 : -1;
            int start = x + (direction > 0 ? 44 : 0);
            int target = 119 - direction * 14;
            int ink = i == selected ? GOLD : BLUE;
            for (int j = 0; j <= 32; j++) {
                float t = j / 32f;
                box(Math.round(start + (target - start) * t), Math.round(y + 9 + (103 - y) * t), 2, 2, 0x477082);
            }
            if (level > 0) {
                int dots = 1 + level / 25;
                for (int j = 0; j < dots; j++) {
                    double t = (time * .025 + j / (double) dots) % 1;
                    box((int) (start + (target - start) * t) - 1, (int) (y + 9 + (103 - y) * t) - 1, 3, 3, ink);
                }
            }
            int channel = i;
            book.button(CODES[i] + "  " + level + "%", x, y, 44, 18, selected == i, () -> selected = channel);
            box(x, y + 19, 44, 2, 0x112833);
            box(x, y + 19, Math.round(44 * level / 100f), 2, ink);
        }
        for (int j = -16; j <= 16; j++) {
            int w = (int) Math.sqrt(256 - j * j);
            box(119 - w, 112 + j, 2 * w + 1, 1, Math.abs(j) > 13 ? BLUE : 0x103041);
        }
        label("D-D", 119, 108, WHITE);
        caption("fuelPick");
    }

    private void controls() {
        EnumFacing face = FACES[selected];
        int value = inputs.get(face);
        book.fit(book.tr("fuelChannel") + " " + CODES[selected] + "   " + value + "%", 255, 157, 114, GOLD);
        book.button(book.tr("fuelReset"), 377, 154, 57, 14, false, () -> inputs.setAll(35));
        int[] changes = {-10, -1, 1, 10};
        for (int i = 0; i < changes.length; i++) {
            int delta = changes[i];
            book.button((delta > 0 ? "+" : "") + delta, 255 + i * 46, 173, 40, 17, false,
                    () -> inputs.adjust(face, delta));
        }
        double total = 0;
        for (EnumFacing f : FACES)
            total += StfrFuelFeed.demand(inputs.get(f));
        book.fit(book.tr("fuelTotal"), 255, 199, 98, WHITE);
        book.fit(String.format(Locale.ROOT, "%.4f mB/t", total), 354, 199, 78, GREEN);
    }

    public void draw(int step, float time) {
        switch (step) {
            case 0 -> common(time);
            case 1 -> {
                pair(74, false);
                pair(164, true);
                caption("fuelMagOnly");
            }
            case 2 -> {
                rig.draw(step, time);
                pressureLine();
                if (time > 74 && time < 144)
                    book.sprite(id, 183 - 37 * ease((time - 74) / 24), 121, 20, 0, false);
                caption(time < 42 ? "fuelFace" : time < 74 ? "fuelInsert" : "fuelChoose");
            }
            case 3 -> {
                rig.draw(step, time);
                box(80, 42, 82, 13, 0x0b2330);
                label("Redstone   " + (FuelScene.powered(time) ? "15" : "0"), 121, 45,
                        FuelScene.powered(time) ? RED : WHITE);
                caption(time < 18
                        ? "fuelSwitch"
                        : time < 118
                                ? "fuelFilling"
                                : time < 143
                                        ? "fuelFull"
                                        : time < 158 ? "fuelOff" : time < 173 ? "fuelUnlock" : "fuelExtract");
            }
            case 4 -> {
                rig.draw(step, time);
                caption(time < 60 ? "fuelInsert" : "fuelLocked");
            }
            case 5 -> reactor.draw(ReactorLesson.Step.FEED, time + 68);
            case 6 -> channels(time);
            case 7 -> composition(time);
            case 8 -> {
                rig.draw(step, time);
                caption("fuelOutlet");
            }
        }
    }

    public void overlay(int step, float time) {
        if (step == 1 || step == 2 || step == 4 || step == 8) {
            super.overlay(step, time);
            return;
        }
        box(248, 150, 192, 66, 0x112833);
        if (step == 6) {
            controls();
            return;
        }
        if (step == 3) {
            int amount = FuelScene.amount(time);
            book.fit(book.tr(FuelScene.locked(time) ? "fuelLocked" : "fuelFree"), 257, 158, 174, GOLD);
            box(257, 177, 174, 8, 0x314852);
            box(257, 177, 174 * amount / 100000, 8, DEUTERIUM);
            label(String.format(Locale.ROOT, "D   %,d / 100 000 mB", amount).replace(',', ' '), 344, 195, WHITE);
            return;
        }
        boolean fuels = step == 0;
        if (step == 7) {
            int he = heliumShare(time);
            book.fit(book.tr("fuelExample"), 256, 157, 174, GOLD);
            box(257, 177, 174, 7, DEUTERIUM);
            box(431 - 174 * he / 100, 177, 174 * he / 100, 7, HELIUM);
        } else {
            book.fit(book.tr(fuels ? "fuelStart" : "fuelDD"), 257, 160, 174, BLUE);
            book.fit(book.tr(fuels ? "fuelNoMix" : "fuelProduct"), 257, 177, 174, WHITE);
        }
        book.button(book.tr(fuels ? "fuelTable" : "reactionTable") + "  >", 253, 195, 182, 16, true,
                () -> tables.visit("fuel", fuels ? Appendices.Tab.FUELS : Appendices.Tab.REACTIONS));
    }
}
