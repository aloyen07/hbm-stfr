package fun.aloyenz.stfr.book;

import java.io.File;
import java.io.IOException;
import java.util.Arrays;

import javax.imageio.ImageIO;

import fun.aloyenz.funbook.BookData;
import fun.aloyenz.funbook.BookScreen;
import fun.aloyenz.funbook.Construction;
import fun.aloyenz.funbook.ReadingState;
import fun.aloyenz.funbook.StructureView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.resources.Language;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.ScreenShotHelper;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameType;
import net.minecraft.world.WorldSettings;
import net.minecraft.world.WorldType;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.FMLLaunchHandler;
import net.minecraftforge.fml.relauncher.Side;

import fun.aloyenz.stfr.Tags;
import fun.aloyenz.stfr.block.STFRBlocks;
import fun.aloyenz.stfr.book.lesson.OperatorLessons;
import fun.aloyenz.stfr.book.lesson.Troubleshooting;
import fun.aloyenz.stfr.book.simulator.SimulatorScreen;
import fun.aloyenz.stfr.structure.StfrStructureTemplate;

@Mod.EventBusSubscriber(modid = Tags.MODID, value = Side.CLIENT)
public final class OperatorBook {

    private static BookData data(String lang) {
        return new BookData(new ResourceLocation(Tags.MODID, "books/first"), lang);
    }

    private static BookScreen create(String lang, ReadingState state, String shot) {
        StructureView view = new StructureView(StfrStructureTemplate.SIZE);
        for (StfrStructureTemplate.Cell cell : StfrStructureTemplate.cells())
            view.put(cell.localPos, cell.expected);
        Construction guide = new ConstructionGuide().guide;
        BookScreen screen = OperatorLessons.create(data(lang), state, view, guide, shot);
        screen.interactive("conclusion", new Conclusion(screen));
        if ("conclusion_1_resume".equals(shot)) {
            state.visited.addAll(Arrays.asList("intro/0", "materials/0", "structure/0", "analyzer/0"));
        }
        if ("conclusion_0_stamp".equals(shot)) {
            for (String id : screen.chapters())
                for (int n = 0; n < screen.stageCount(id); n++)
                    state.visited.add(id + "/" + n);
        }
        return screen;
    }

    private static ReadingState reading;
    private static EntityPlayer owner;

    private static ReadingState state() {
        Minecraft mc = Minecraft.getMinecraft();
        if (owner != mc.player) {
            owner = mc.player;
            reading = ReadingState.load("stfr");
        }
        return reading;
    }

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (owner != null && Minecraft.getMinecraft().player == null) {
            reading = null;
            owner = null;
        }
    }

    private static String language() {
        return Minecraft.getMinecraft().getLanguageManager().getCurrentLanguage().getLanguageCode().startsWith("ru")
                ? "ru"
                : "en";
    }

    public static BookScreen open() {
        return create(language(), state(), null);
    }

    private static final String OUTPUT = System.getProperty("funbook.capture");
    private static final String[] SHOTS = {"cover", "flyleaf", "contents", "introduction", "structure",
            "structure_slice", "structure_rotated", "debug_layout", "back_cover", "conclusion", "materials",
            "materials_end", "welding", "riveting", "block", "analyzer", "overview", "error", "corrected", "flight",
            "mainframe", "power", "connection", "lost", "branches", "backup", "glass", "falling", "sealed", "capacity0",
            "capacity1", "capacity2", "capacity3", "capacity4", "capacity5", "capacity6", "capacity7", "signals0",
            "signals1", "signals2", "signals3", "signals4", "signals5", "signals6", "displays0", "displays1",
            "displays2", "displays3", "displays4", "displays5", "displays6", "displays7", "core_panel", "rack_back",
            "lamp_off", "button_pressed", "mounting", "inside_0", "inside_1", "inside_2", "inside_3", "plasma_0",
            "plasma_1", "plasma_2", "plasma_3", "plasma_4", "rotors_0", "rotors_1", "rotors_2", "rotors_3",
            "regulation_0", "regulation_1", "regulation_2", "regulation_3", "regulation_4", "regulation_5", "casing_0",
            "casing_1", "casing_2", "casing_3", "casing_4", "inside_0_cut", "inside_1_cloud", "cooling_0", "cooling_1",
            "circuits_0", "circuits_1", "circuits_2", "circuits_3", "circuits_4", "circuits_5", "coolants_0",
            "coolants_1", "coolants_2", "coolants_3", "coolants_4", "coolants_5", "coolants_6", "coolants_7",
            "coolants_8", "coolants_9", "coolants_10", "recovery_0", "recovery_1", "recovery_2", "recovery_3",
            "appendices_0", "fuel_0", "fuel_1", "fuel_2", "fuel_3", "fuel_4", "fuel_5", "fuel_6", "fuel_7", "fuel_8",
            "appendices_1", "appendices_2", "appendices_1_last", "appendices_2_last", "launch_0", "launch_1",
            "launch_2", "launch_3", "launch_4", "launch_5", "launch_6", "launch_7", "launch_8", "launch_9",
            "launch_4_lock", "launch_5_auto", "shutdown_0", "shutdown_1", "shutdown_2", "shutdown_3", "shutdown_4",
            "shutdown_5", "shutdown_6", "shutdown_1_low", "shutdown_4_wall", "shutdown_0_up", "shutdown_2_press",
            "stability_0", "stability_1", "stability_2", "stability_3", "stability_4", "stability_5", "stability_6",
            "stability_7", "stability_8", "stability_9", "stability_10", "stability_11", "stability_12",
            "stability_12_readings", "stability_13", "stability_13_manual", "stability_13_locked", "output_0",
            "output_1", "output_2", "output_3", "output_4", "output_5", "output_6", "stability_4_adjust",
            "output_5_balance", "output_3_cold", "stability_7_stop", "service_0", "service_1", "service_2", "service_3",
            "service_4", "service_5", "service_4_fixed", "refuel_0", "refuel_1", "refuel_2", "refuel_3", "refuel_4",
            "refuel_5", "refuel_2_empty", "refuel_2_auto", "incidents_0", "incidents_1", "incidents_2", "incidents_3",
            "incidents_4", "incidents_5", "incidents_6", "incidents_7", "incidents_0_ok", "incidents_4_full",
            "incidents_7_lost", "faults_0", "faults_1", "faults_2", "faults_3", "faults_4", "faults_5", "faults_6",
            "faults_7", "faults_8", "conclusion_0_stamp", "appendices_10", "appendices_3", "appendices_4",
            "appendices_4_last", "appendices_5", "appendices_5_last", "appendices_6", "appendices_7",
            "appendices_7_last", "appendices_8", "appendices_9", "appendices_9_last", "appendices_4_search",
            "conclusion_1_resume", "appendices_3_detail_last"};
    private static boolean checkingReturn, checkingCourse;
    private static int frame, index, originalScale;
    private static boolean checkingTable;
    private static BookScreen preview;
    private static ReadingState previewState;
    private static Language originalLanguage;

    private static void previewLanguage(Minecraft mc, Language language) {
        mc.getLanguageManager().setCurrentLanguage(language);
        mc.getLanguageManager().onResourceManagerReload(mc.getResourceManager());
        mc.fontRenderer.setUnicodeFlag(mc.isUnicode());
    }

    private static SimulatorScreen simulator;
    private static boolean startingWorld;
    private static final String SIM_OUTPUT = System.getProperty("funbook.simulator");
    @SubscribeEvent
    public static void captureSimulator(TickEvent.RenderTickEvent event) throws IOException {
        if (SIM_OUTPUT == null || event.phase != TickEvent.Phase.END || !FMLLaunchHandler.isDeobfuscatedEnvironment())
            return;
        Minecraft mc = Minecraft.getMinecraft();
        if (simulator == null && Boolean.getBoolean("funbook.testWorld")) {
            if (!startingWorld) {
                if (!(mc.currentScreen instanceof GuiMainMenu))
                    return;
                startingWorld = true;
                var settings = new WorldSettings(42L, GameType.CREATIVE, false, false, WorldType.FLAT);
                mc.launchIntegratedServer("stfr-preview-" + System.currentTimeMillis(), "STFR preview", settings);
                return;
            }
            if (mc.player == null || mc.player.ticksExisted < 40 || mc.currentScreen != null)
                return;
        } else if (simulator == null && !(mc.currentScreen instanceof GuiMainMenu))
            return;
        if (++frame < 5)
            return;
        frame = 0;
        if (simulator == null) {
            originalLanguage = mc.getLanguageManager().getCurrentLanguage();
            originalScale = mc.gameSettings.guiScale;
            previewLanguage(mc, mc.getLanguageManager().getLanguage("ru_ru"));
            mc.gameSettings.guiScale = startingWorld ? 2 : 1;
            simulator = new SimulatorScreen();
            simulator.enablePreview();
            mc.displayGuiScreen(simulator);
            return;
        }
        File file = new File(SIM_OUTPUT, index + ".png");
        file.getParentFile().mkdirs();
        ImageIO.write(ScreenShotHelper.createScreenshot(mc.displayWidth, mc.displayHeight, mc.getFramebuffer()), "png",
                file);
        if (!simulator.shot(++index)) {
            mc.gameSettings.guiScale = originalScale;
            previewLanguage(mc, originalLanguage);
            mc.shutdown();
        }
    }

    @SubscribeEvent
    public static void capture(TickEvent.RenderTickEvent event) throws IOException {
        if (OUTPUT == null || event.phase != TickEvent.Phase.END || !FMLLaunchHandler.isDeobfuscatedEnvironment())
            return;
        Minecraft mc = Minecraft.getMinecraft();
        if (preview == null && !(mc.currentScreen instanceof GuiMainMenu))
            return;
        if (preview != null && frame == 1) {
            String shot = SHOTS[index % SHOTS.length];
            if (shot.equals("appendices_9"))
                preview.previewClick(418, 80);
            if (shot.startsWith("faults_"))
                preview.previewClick(105, 62 + 19 * Integer.parseInt(shot.split("_")[1]));
            if (shot.equals("refuel_2_empty") || shot.equals("refuel_2_auto")) {
                preview.previewClick(120, 213);
                int ticks = 185;
                if (shot.endsWith("empty")) {
                    preview.previewClick(119, 110);
                    preview.previewClick(322, 186);
                    ticks = 35;
                }
                for (int t = 0; t < ticks; t++)
                    preview.updateScreen();
                preview.previewLessonFrame(ticks);
                if (previewState.lessonSteps.get("refuel") != 2)
                    throw new IllegalStateException("Exchange skipped");
            }
            if (shot.equals("refuel_5")) {
                preview.previewClick(364, 175);
                for (int t = 0; t < 100; t++)
                    preview.updateScreen();
                preview.previewLessonFrame(105);
            }
            if (shot.equals("stability_4_adjust"))
                preview.previewClick(371, 125);
            if (shot.equals("stability_13_manual")) {
                preview.previewClick(322, 145);
                if (previewState.lessonSteps.get("stability") != 13)
                    throw new IllegalStateException("Manual control skipped");
            }
            if (shot.equals("output_5_balance"))
                preview.previewClick(378, 175);
            if (shot.equals("output_3_cold"))
                preview.previewClick(335, 150);
            if (shot.equals("shutdown_2_press")) {
                preview.previewClick(86, 81);
                preview.previewClick(66, 121);
                if (previewState.lessonSteps.get("shutdown") != 2)
                    throw new IllegalStateException("Shutdown controls advanced the lesson");
            }
            if (shot.equals("launch_4_lock")) {
                preview.previewClick(86, 81);
                preview.previewClick(66, 121);
                preview.previewClick(118, 213);
                for (int tick = 0; tick < 25; tick++)
                    preview.updateScreen();
                preview.previewLessonFrame(130);
                if (previewState.lessonSteps.get("launch") != 4)
                    throw new IllegalStateException("KEY or SSTB advanced the lesson");
            }
            if (shot.startsWith("launch_5")) {
                preview.previewClick(183, 143);
                preview.previewClick(55, 79);
                if (previewState.lessonSteps.get("launch") != 5)
                    throw new IllegalStateException("Breaker click advanced the lesson");
                if (shot.endsWith("_auto")) {
                    preview.previewClick(198, 213);
                    for (int tick = 0; tick < 14; tick++)
                        preview.updateScreen();
                    preview.previewLessonFrame(14);
                    if (previewState.lessonSteps.get("launch") != 6)
                        throw new IllegalStateException("Missing confirmation after breakers");
                }
            }
            if (shot.equals("launch_6")) {
                preview.previewClick(66, 121);
                if (previewState.lessonSteps.get("launch") != 6)
                    throw new IllegalStateException("Confirmation click advanced the lesson");
            }
        }
        if (preview != null && SHOTS[index % SHOTS.length].equals("fuel_6")) {
            if (frame == 1)
                preview.previewClick(184, 77);
            if (frame == 2)
                preview.previewClick(411, 181);
            if (frame == 4 && previewState.lessonSteps.get("fuel") != 6)
                throw new IllegalStateException("Fuel controls advanced the lesson");
        }
        if (++frame < 5)
            return;
        frame = 0;
        if (preview == null) {
            originalScale = mc.gameSettings.guiScale;
            originalLanguage = mc.getLanguageManager().getCurrentLanguage();
        } else {
            int shot = index % SHOTS.length;
            String path = (index < SHOTS.length ? "ru/" : "en/") + String.format("%02d_", shot + 1) + SHOTS[shot]
                    + ".png";
            File file = new File(OUTPUT, path);
            file.getParentFile().mkdirs();
            if (checkingCourse) {
                checkingCourse = false;
                if (!previewState.visited.contains("analyzer/1")
                        || !"conclusion".equals(preview.previewClick(210, 238)))
                    throw new IllegalStateException("Course progress or return link missing");
            } else if (checkingReturn) {
                checkingReturn = false;
                if (!"faults".equals(preview.previewClick(175, 238)))
                    throw new IllegalStateException("Missing return link on " + path);
            } else if (checkingTable) {
                checkingTable = false;
                String[] source = SHOTS[shot].split("_");
                if (!source[0].equals(preview.previewClick(75, 213))
                        || previewState.lessonSteps.get(source[0]) != Integer.parseInt(source[1]))
                    throw new IllegalStateException("Table did not return to lesson on " + path);
            } else {
                ImageIO.write(ScreenShotHelper.createScreenshot(mc.displayWidth, mc.displayHeight, mc.getFramebuffer()),
                        "png", file);
                if (SHOTS[shot].equals("conclusion_1_resume")) {
                    if (!"analyzer".equals(preview.previewClick(325, 87)) || previewState.sceneStep != 1)
                        throw new IllegalStateException("Wrong missing step");
                    checkingCourse = true;
                    return;
                }
                if (SHOTS[shot].equals("incidents_0")) {
                    if (!"appendices".equals(preview.previewClick(175, 239)))
                        throw new IllegalStateException("No warning shortcut");
                    checkingTable = true;
                    return;
                }
                if (SHOTS[shot].startsWith("faults_")) {
                    int n = Integer.parseInt(SHOTS[shot].split("_")[1]);
                    Troubleshooting.Topic target = Troubleshooting.topic(n);
                    String page = preview.previewClick(323, 211);
                    int step = page.equals("network")
                            ? previewState.networkStep
                            : previewState.lessonSteps.getOrDefault(page, -1);
                    if (!target.page().equals(page) || step != target.step())
                        throw new IllegalStateException("Wrong repair link on " + path);
                    checkingReturn = true;
                    return;
                }
                if (SHOTS[shot].equals("coolants_1") || SHOTS[shot].equals("fuel_0") || SHOTS[shot].equals("fuel_7")) {
                    if (!"appendices".equals(preview.previewClick(321, 206)))
                        throw new IllegalStateException("Missing appendix link on " + path);
                    checkingTable = true;
                    return;
                }
            }
            if (shot == 8 && !"appendices".equals(preview.previewClick(155, 226)))
                throw new IllegalStateException("Back cover return");
            if (SHOTS[shot].equals("appendices_10") && !"backCover".equals(preview.previewClick(425, 238)))
                throw new IllegalStateException("Back cover link");
            if (shot == 1 && !"intro".equals(preview.previewClick(-7, 37)))
                throw new IllegalStateException("Left bookmark");
            if (shot == 2 && !"appendices".equals(preview.previewClick(470, 224)))
                throw new IllegalStateException("Right bookmark");
            if (SHOTS[shot].equals("launch_0") && !"shutdown".equals(preview.previewClick(325, 180)))
                throw new IllegalStateException("Missing shutdown link");
            if (SHOTS[shot].equals("shutdown_6") && !"launch".equals(preview.previewClick(325, 183)))
                throw new IllegalStateException("Missing startup link");
            if (SHOTS[shot].equals("shutdown_3")) {
                preview.previewClick(86, 81);
                if (previewState.lessonSteps.get("shutdown") != 2)
                    throw new IllegalStateException("Cannot cancel shutdown");
            }
            if (SHOTS[shot].equals("stability_5") && Construction.recipes != null) {
                preview.previewClick(408, 174);
                if (mc.currentScreen == preview)
                    throw new IllegalStateException("Missing autopilot recipe");
                mc.displayGuiScreen(preview);
            }
            if (SHOTS[shot].equals("output_5_balance")) {
                preview.previewClick(280, 210);
                if (previewState.lessonSteps.get("output") != 5)
                    throw new IllegalStateException("Reset advanced the lesson");
            }
            if (shot == 10 && !"analyzer".equals(preview.previewClick(42, 113)))
                throw new IllegalStateException("Missing analyzer link on " + path);
            if ((shot == 15 || shot == 16) && Construction.recipes != null) {
                preview.previewClick(shot == 15 ? 296 : 392, 174);
                if (mc.currentScreen == preview)
                    throw new IllegalStateException("Missing lesson recipe on " + path);
                mc.displayGuiScreen(preview);
            }
            if (shot >= 20 && shot <= 22 && Construction.recipes != null) {
                preview.previewClick(280 + 64 * (shot - 20), 174);
                if (mc.currentScreen == preview)
                    throw new IllegalStateException("Missing network recipe on " + path);
                mc.displayGuiScreen(preview);
            }
            if (shot == 36) {
                preview.previewClick(193, 62);
                if (previewState.lessonSteps.get("capacity") != 7)
                    throw new IllegalStateException("Capacity control changed page");
                preview.previewClick(147, 62);
                preview.previewClick(120, 108);
                if (previewState.lessonSteps.get("capacity") != 0)
                    throw new IllegalStateException("Capacity lesson did not wrap");
            }
            if (Construction.recipes != null && (shot == 35 || shot == 39 || shot == 47 || shot == 48)) {
                preview.previewClick(shot == 48 ? 344 : 392, 174);
                if (mc.currentScreen == preview)
                    throw new IllegalStateException("Missing panel recipe on " + path);
                mc.displayGuiScreen(preview);
            }
            if (++index == SHOTS.length * 2) {
                mc.gameSettings.guiScale = originalScale;
                previewLanguage(mc, originalLanguage);
                mc.shutdown();
                return;
            }
        }
        int i = index % SHOTS.length;
        if (i == 0)
            previewLanguage(mc, mc.getLanguageManager().getLanguage(index == 0 ? "ru_ru" : "en_us"));
        ReadingState s = new ReadingState();
        previewState = s;
        s.page = i == 0 ? "cover" : i <= 2 ? "contents" : i == 3 ? "intro" : i == 9 ? "conclusion" : "structure";
        if (i == 10 || i == 11) {
            s.page = "materials";
            s.materialsPage = i == 10 ? 0 : 999;
        }
        if (i >= 57) {
            String shot = SHOTS[i];
            s.page = shot.substring(0, shot.indexOf('_'));
            s.lessonSteps.put(s.page, Integer.parseInt(shot.split("_")[1]));
        } else if (i >= 29) {
            s.page = i < 37 ? "capacity" : i < 44 ? "signals" : "displays";
            int step = i - (i < 37 ? 29 : i < 44 ? 37 : 44);
            switch (i) {
                case 52 :
                    step = 6;
                    break;
                case 53 :
                    step = 0;
                    break;
                case 54 :
                    s.page = "signals";
                    step = 6;
                    break;
                case 55 :
                    s.page = "signals";
                    step = 3;
                    break;
                case 56 :
                    step = 1;
                    break;
            }
            s.lessonSteps.put(s.page, step);
        } else if (i >= 20) {
            s.page = "network";
            s.networkStep = i == 27 ? 3 : i == 28 ? 6 : i - 20;
        } else if (i >= 15) {
            s.page = "analyzer";
            s.sceneStep = Math.min(3, i - 15);
        } else if (i >= 12) {
            String id = i == 12 ? "bscco_coil_stairs_welded" : i == 13 ? "combine_steel_revited_welded" : "fuel_slot";
            s.selected = StfrStructureTemplate.cells().stream()
                    .filter(c -> c.expected.getBlock().getRegistryName().getPath().equals(id)).findFirst()
                    .get().localPos.toLong();
            s.group = true;
        }
        if (i == 5) {
            s.mode = 2;
            s.layer = 15;
            s.pitch = 90;
            s.yaw = 0;
        }
        if (i == 6) {
            s.yaw = 68;
            s.pitch = 43;
            s.zoom = 1.25f;
        }
        if (i == 8)
            s.page = "backCover";
        mc.gameSettings.guiScale = index < SHOTS.length ? 1 : 2;
        preview = create(index < SHOTS.length ? "ru" : "en", s, SHOTS[i]);
        mc.displayGuiScreen(preview);
        if (SHOTS[i].endsWith("_detail_last"))
            preview.previewTableDetail();
        if (i == 15)
            preview.previewLessonFrame(85);
        if (i >= 57) {
            int tick = switch (SHOTS[i]) {
                case "incidents_0_ok", "incidents_4_full", "incidents_7_lost" -> 210;
                case "service_4" -> 68;
                case "service_4_fixed" -> 160;
                case "refuel_2_empty", "refuel_2_auto" -> 0;
                case "stability_7_stop" -> 205;
                case "stability_0" -> 165;
                case "shutdown_0" -> 83;
                case "shutdown_0_up" -> 126;
                case "shutdown_1_low" -> 16;
                case "shutdown_4_wall" -> 71;
                case "shutdown_5" -> 58;
                case "launch_7", "launch_9", "stability_10" -> 155;
                case "stability_12" -> 45;
                case "stability_12_readings" -> 65;
                case "stability_13_locked" -> 195;
                case "inside_1" -> 146;
                case "inside_1_cloud" -> 85;
                case "inside_0_cut" -> 30;
                case "plasma_1" -> 50;
                default -> 105;
            };
            preview.previewLessonFrame(tick);
        } else if (i >= 52) {
            int[] ticks = {155, 39, 115, 34, 46};
            preview.previewLessonFrame(ticks[i - 52]);
        } else if (i >= 29)
            preview.previewLessonFrame(i == 43 ? 75 : i == 47 ? 165 : i == 39 ? 135 : 95);
        else if (i >= 20)
            preview.previewLessonFrame(i == 27 ? 41 : i == 28 ? 76 : 95);
        if (i == 19)
            preview.previewLessonFrame(11);
        if (i == 2)
            preview.focusContents();
        if (i == 7)
            preview.enableDebug();
        if (i == 5) {
            // Directly overhead, slice 15. Center is empty, outer port is at X=28.
            BlockPos port = new BlockPos(28, 14, 14);
            if (!port.equals(preview.pickBlock(96 + 14 * 140f / 29, 75)) || preview.pickBlock(96, 75) != null)
                throw new IllegalStateException("Incorrect picking in central slice");
        }
        if (i == 13 && Construction.recipes != null) {
            // Exercise the optional JEI output focus without a live world.
            Construction.recipes.accept(new ItemStack(STFRBlocks.COMBINE_STEEL_RIVETED_WELDED));
            if (mc.currentScreen == preview)
                throw new IllegalStateException("Missing JEI processing recipe");
            mc.displayGuiScreen(preview);
        }
    }
}
