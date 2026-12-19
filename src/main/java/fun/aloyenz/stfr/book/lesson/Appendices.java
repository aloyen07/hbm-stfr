package fun.aloyenz.stfr.book.lesson;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

import com.hbm.inventory.fluid.Fluids;
import fun.aloyenz.funbook.BookScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.ISound;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.resources.I18n;
import net.minecraft.init.SoundEvents;
import net.minecraft.util.ChatAllowedCharacters;
import net.minecraft.util.SoundEvent;
import org.lwjgl.input.Keyboard;

import fun.aloyenz.stfr.StfrConfig;
import fun.aloyenz.stfr.block.logic.BlockLogicDevice.Kind;
import fun.aloyenz.stfr.logic.StfrLogicNetwork;
import fun.aloyenz.stfr.logic.signal.StfrSignal;
import fun.aloyenz.stfr.reactor.composite.CompositeCatalog;
import fun.aloyenz.stfr.reactor.composite.CompositeCatalog.Reaction;
import fun.aloyenz.stfr.reactor.composite.CompositeCatalog.Substance;
import fun.aloyenz.stfr.reactor.composite.CompositeReactionEngine;
import fun.aloyenz.stfr.reactor.composite.CompositeRegistry;
import fun.aloyenz.stfr.reactor.fuel.StfrCapsuleFluids;
import fun.aloyenz.stfr.reactor.simulation.StfrCoolingConfig;
import fun.aloyenz.stfr.sound.STFRSounds;
import fun.aloyenz.stfr.sound.StfrSceneSounds;

public final class Appendices implements BookScreen.Spread {

    enum Tab {

        COOLANTS,
        FUELS,
        REACTIONS,
        LIMITS,
        VARIABLES,
        SIGNALS,
        SLOTS,
        WARNINGS,
        STATES,
        SOUNDS
    }
    private static final int INK = 0x193949;
    private final BookScreen book;
    private Tab tab;
    private int offset;
    private String origin, query = "";
    private boolean focus;
    private final List<String[]> rows = new ArrayList<>(), matches = new ArrayList<>();
    private int[] columns;
    private String[] headings;
    private ISound playing;
    private record Sample(SoundEvent sound, float pitch) {

    }
    private final Sample[] samples = {new Sample(STFRSounds.ALARM_BEEP, .81f), new Sample(STFRSounds.ALARM_BEEP_2, 1),
            new Sample(STFRSounds.NOTE_GUITAR, .5f), new Sample(SoundEvents.BLOCK_NOTE_HARP, 2),
            new Sample(STFRSounds.NOTE_GUITAR, 2), new Sample(STFRSounds.ALARM, 1), new Sample(STFRSounds.ALARM_3, .9f),
            new Sample(SoundEvents.BLOCK_NOTE_PLING, 2), new Sample(STFRSounds.NOTE_BIT, 2),
            new Sample(STFRSounds.ALARM_3, 2), new Sample(STFRSounds.ALARM_2, 1.3f),
            new Sample(STFRSounds.ALARM_BEEP, .61f), new Sample(SoundEvents.BLOCK_NOTE_PLING, 1.8f),
            new Sample(STFRSounds.TENSION, .7f), new Sample(StfrSceneSounds.get("alarms.amogus"), 1)};

    Appendices(BookScreen book) {
        this.book = book;
        book.interactive("appendices", this);
        link("displays", Tab.VARIABLES);
        link("signals", Tab.SIGNALS);
        link("capacity", Tab.SLOTS);
        link("plasma", Tab.LIMITS);
        link("incidents", Tab.WARNINGS);
        link("launch", Tab.STATES);
        link("stability", Tab.SOUNDS);
    }

    private void link(String page, Tab target) {
        book.shortcut(page, () -> book.button(tr("tab" + target.ordinal()) + "  >", 115, 232, 100, 14, true,
                () -> visit(page, target)));
    }

    private void stop() {
        var handler = Minecraft.getMinecraft().getSoundHandler();
        if (playing != null && handler.isSoundPlaying(playing))
            handler.stopSound(playing);
        playing = null;
    }

    private void play(Sample sample) {
        stop();
        playing = PositionedSoundRecord.getRecord(sample.sound, sample.pitch, .35f);
        Minecraft.getMinecraft().getSoundHandler().playSound(playing);
    }

    public void leave() {
        stop();
        origin = null;
        tab = null;
        focus = false;
    }

    void visit(String page) {
        visit(page, Tab.COOLANTS);
    }

    void visit(String page, Tab next) {
        book.goTo("appendices");
        origin = page;
        select(next);
    }

    int resultCount() {
        return matches.size();
    }

    private int size() {
        return tab == Tab.WARNINGS ? 4 : 7;
    }

    void previewLastPage() {
        offset = Math.max(0, matches.size() - 1) / size() * size();
    }

    private void filter(String text) {
        query = text;
        offset = 0;
        matches.clear();
        String needle = normalize(text.trim());
        for (String[] row : rows)
            if (normalize(String.join(" ", row)).contains(needle))
                matches.add(row);
    }

    static String normalize(String s) {
        return s.toLowerCase(Locale.ROOT).replace('ё', 'е');
    }

    public boolean key(char c, int key) {
        if (tab == null)
            return false;
        if (key == Keyboard.KEY_ESCAPE) {
            if (focus)
                focus = false;
            else
                select(null);
        } else if (key == Keyboard.KEY_RETURN)
            focus = !focus;
        else if (key == Keyboard.KEY_RIGHT || key == Keyboard.KEY_NEXT) {
            if (offset + size() < matches.size())
                offset += size();
        } else if (key == Keyboard.KEY_LEFT || key == Keyboard.KEY_PRIOR)
            offset = Math.max(0, offset - size());
        else if (key == Keyboard.KEY_BACK)
            filter(query.substring(0, Math.max(0, query.length() - 1)));
        else if (GuiScreen.isKeyComboCtrlV(key)) {
            String pasted = query + ChatAllowedCharacters.filterAllowedCharacters(GuiScreen.getClipboardString());
            filter(pasted.substring(0, Math.min(64, pasted.length())));
        } else if (ChatAllowedCharacters.isAllowedCharacter(c)) {
            focus = true;
            if (query.length() < 64)
                filter(query + c);
        } else
            return false;
        return true;
    }

    private static String value(double n) {
        return n == (long) n ? Long.toString((long) n) : Double.toString(n);
    }

    public static String name(Substance s) {
        if (s.translationKey != null && I18n.hasKey(s.translationKey))
            return I18n.format(s.translationKey);
        return s.name == null || s.name.isEmpty() ? s.id : s.name;
    }

    static List<Reaction> activeReactions(CompositeCatalog catalog) {
        List<Reaction> rows = new ArrayList<>();
        for (Reaction r : catalog.reactions)
            if (r.enabled)
                rows.add(r);
        rows.sort(Comparator
                .comparingInt(r -> "legacy_terf_dd".equals(r.model) ? 0 : "annihilation".equals(r.policy) ? 2 : 1));
        return rows;
    }

    // Full electrode coverage, before tick caps, rounding or subsequent neutron absorption.
    static double directHE(CompositeCatalog catalog, Reaction reaction) {
        var d = reaction.energy.distribution;
        return CompositeReactionEngine.energyPerExtent(reaction) * (d.core + d.caseHeat)
                * catalog.settings.electricalEfficiency * catalog.settings.hePerEnergyUnit;
    }

    private static String energy(double n) {
        if (n != 0 && Math.abs(n) < .001)
            return String.format(Locale.ROOT, "%.3g", n);
        return BigDecimal.valueOf(n).setScale(3, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    private String names(CompositeCatalog catalog, Map<String, Double> components) {
        List<String> list = new ArrayList<>();
        components.forEach((id, amount) -> list
                .add((amount == 1 ? "" : value(amount) + " × ") + name(catalog.substances.get(id))));
        return list.isEmpty() ? "—" : String.join(", ", list);
    }

    private void add(String... row) {
        rows.add(row);
    }

    private String tr(String key) {
        return book.tr(key);
    }

    private String[] fields(String key) {
        return tr(key).split("\\|", -1);
    }

    void select(Tab next) {
        stop();
        tab = next;
        focus = false;
        rows.clear();
        if (tab == null)
            return;
        headings = fields("headers" + tab.ordinal());
        columns = switch (tab) {
            case COOLANTS -> new int[]{23, 121, 167, 248, 312, 375, 440};
            case FUELS -> new int[]{23, 124, 160, 248, 335, 377, 440};
            case REACTIONS -> new int[]{23, 157, 248, 376, 440};
            case LIMITS -> new int[]{23, 120, 248, 342, 440};
            case VARIABLES, SIGNALS -> new int[]{23, 248, 374, 440};
            case SOUNDS -> new int[]{23, 248, 392, 440};
            default -> new int[]{23, 248, 440};
        };
        var catalog = CompositeRegistry.current();
        switch (tab) {
            case COOLANTS -> {
                for (var c : StfrCoolingConfig.catalog())
                    add(Fluids.fromName(c.fluid()).getLocalizedName(), value(c.heat()), value(c.limit()),
                            value(c.freeze()), value(c.full()), value(c.pump()));
            }
            case FUELS -> {
                for (var type : StfrCapsuleFluids.fuelsAndWater()) {
                    var s = catalog.substances.get(CompositeRegistry.substance(type.getFF()));
                    if (s == null)
                        continue;
                    boolean magnetic = StfrCapsuleFluids.isAntimatter(type);
                    add(name(s), s.symbol, String.format(Locale.ROOT, "%.2f", s.muPerMb),
                            tr(magnetic ? "fuelMag" : "fuelStd"), magnetic ? "0" : type == Fluids.WATER ? "1*" : "5",
                            tr(s.exportable ? "fuelYes" : "fuelNo"));
                }
            }
            case REACTIONS -> {
                for (var r : activeReactions(catalog)) {
                    String inputs = names(catalog, r.reactants);
                    if ("legacy_terf_dd".equals(r.model))
                        inputs = "D-D   ·   " + inputs;
                    add(inputs, energy(CompositeReactionEngine.energyPerExtent(r)),
                            r.products.isEmpty() && "annihilation".equals(r.policy)
                                    ? tr("fuelAnnihilation")
                                    : names(catalog, r.products),
                            energy(directHE(catalog, r)));
                }
            }
            case LIMITS -> {
                for (String line : tr("limitRows").split("\n"))
                    add(line.split("\\|"));
            }
            case VARIABLES -> {
                for (String line : tr("monitorRows").split("\n"))
                    add(line.split("\\|"));
                catalog.outputs.forEach((id, out) -> add(switch (id) {
                    case "DEUTERIUM", "NEUTRONS", "DT_POWER" -> tr("out" + id);
                    default -> tr("variableOutput");
                }, "$OUT_[" + id + "]", out.format.equals("percent") ? "%" : out.unit));
            }
            case SIGNALS -> {
                for (Kind kind : new Kind[]{Kind.TRANSMITTER, Kind.RECEIVER})
                    for (StfrSignal signal : StfrSignal.choicesFor(kind)) {
                        if (signal == StfrSignal.NONE || signal.name().startsWith("DIGAMMA_"))
                            continue;
                        add(I18n.format(signal.translationKey()), signal.name(),
                                tr(kind == Kind.RECEIVER
                                        ? "receive"
                                        : signal.heldControl() || signal == StfrSignal.KEY ? "hold" : "pulse"));
                    }
            }
            case SLOTS -> {
                add("Mainframe", "+" + StfrConfig.mainframeSlots);
                add(tr("slotPort"), "" + StfrConfig.portSlots);
                for (Kind kind : Kind.values())
                    if (kind != Kind.MAINFRAME && kind != Kind.DESTABILIZER)
                        add(tr("device" + kind), "" + StfrLogicNetwork.slotCost(kind));
            }
            case WARNINGS -> {
                for (String line : tr("warningRows").split("\n")) {
                    String[] pair = line.split("\\|");
                    add(I18n.format("message.hbmstfr.reactor." + pair[0]), pair[1]);
                }
            }
            case STATES -> {
                for (String line : tr("stateRows").split("\n")) {
                    String[] pair = line.split("\\|");
                    add(I18n.format("gui.hbmstfr.monitor.state." + pair[0]), pair[1]);
                }
            }
            case SOUNDS -> {
                for (int i = 0; i < samples.length; i++)
                    add(fields("sound" + i));
            }
        }
        filter("");
    }

    private void row(int y, int index, String[] cells) {
        boolean header = index < 0;
        int h = header ? 16 : 120 / size() - 1;
        for (int i = 0; i < cells.length; i++) {
            int x = columns[i], end = columns[i + 1] == 248 ? 215 : columns[i + 1];
            Gui.drawRect(x, y, end - 1, y + h, header ? 0xff234354 : index % 2 == 0 ? 0xffdad4b8 : 0xffeee3c8);
            int color = header
                    ? 0xffedb1
                    : tab == Tab.LIMITS && i > 0 ? new int[]{0, 0x176449, 0x95530e, 0xaa2727}[i] : INK;
            if (!header && tab == Tab.WARNINGS) {
                var lines = Minecraft.getMinecraft().fontRenderer.listFormattedStringToWidth(cells[i], 220);
                float scale = Math.min(.84f, 2.65f / lines.size());
                for (int n = 0; n < lines.size(); n++)
                    book.text(lines.get(n), x + 3, y + 2 + Math.round(10 * n * scale), color, scale, false);
            } else
                book.fit(cells[i], x + 3, y + 4, end - x - 6, color);
        }
        if (!header && tab == Tab.SOUNDS) {
            Sample sample = samples[rows.indexOf(cells)];
            book.button(tr("listen"), 392, y, 48, h, false, () -> play(sample));
        }
    }

    public void run() {
        if (tab == null) {
            for (Tab item : Tab.values()) {
                int i = item.ordinal(), x = i < 5 ? 23 : 248, y = 41 + i % 5 * 36;
                book.numbered(Integer.toString(i + 1), tr("tab" + i), x, y, 192, 19, true, () -> select(item));
                book.fit(tr("tabHint" + i), x + 2, y + 21, 188, INK);
            }
            return;
        }
        int id = tab.ordinal();
        book.button("<  " + tr("tab" + id), 23, 34, 192, 16, true, () -> select(null));
        book.button((query.isEmpty() && !focus ? tr("search") : query) + (focus ? "_" : ""), 248, 34, 170, 16, focus,
                () -> focus = true);
        book.button("x", 420, 34, 20, 16, false, () -> filter(""));
        row(55, -1, headings);
        for (int i = offset; i < Math.min(offset + size(), matches.size()); i++)
            row(72 + 120 / size() * (i - offset), i, matches.get(i));
        if (matches.isEmpty())
            book.fit(tr("noRows"), 23, 80, 192, INK);
        String hint = switch (tab) {
            case COOLANTS -> "coolHint";
            case FUELS -> "fuelHint";
            case REACTIONS -> "reactionHint";
            default -> null;
        };
        book.fit(tab == Tab.LIMITS ? tr("limitHint") : hint == null ? tr("tabHint" + id) : tr(hint), 23, 194, 192, INK);
        book.fit(hint == null ? tr("searchHelp") : tr(hint + "2"), 248, 194, 192, INK);
        if (origin != null)
            book.button(tr("coolBack"), 23, 207, 154, 15, true, () -> book.goTo(origin));
        else
            book.button(tr("appendices"), 23, 207, 154, 15, true, () -> select(null));
        if (offset > 0)
            book.button("<", 248, 207, 26, 15, false, () -> offset -= size());
        book.text((offset / size() + 1) + " / " + Math.max(1, (matches.size() + size() - 1) / size()), 344, 211, INK, 1,
                true);
        if (offset + size() < matches.size())
            book.button(">", 414, 207, 26, 15, false, () -> offset += size());
    }
}
