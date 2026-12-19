package fun.aloyenz.stfr.reactor.control;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import fun.aloyenz.stfr.reactor.composite.CompositeCatalog.Substance;
import fun.aloyenz.stfr.reactor.composite.CompositeRegistry;
import fun.aloyenz.stfr.reactor.simulation.StfrCoreSimulation;
import fun.aloyenz.stfr.reactor.simulation.StfrCoreSimulation.Fuel;

/** Read-only view of actual inventories. One mu equals one existing plasma unit. */
public final class StfrCoreComposition {

    public static final int PAGE_SIZE = 4;
    private StfrCoreComposition() {
    }

    public enum Component {

        DEUTERIUM(Fuel.DEUTERIUM, "D", 0x4488FF),
        TRITIUM(Fuel.TRITIUM, "T", 0xC489FF),
        HELIUM3(Fuel.HELIUM3, "He3", 0xFFBB65),
        HYDROGEN(Fuel.HYDROGEN, "H", 0x67DCEC),
        LITHIUM6(Fuel.LITHIUM6, "Li6", 0xD9A8A0),
        BORON11(Fuel.BORON11, "B11", 0xA5B599),
        ANTIMATTER(Fuel.ANTIMATTER, "AM", 0xDA7CFF),
        SCHRABIDIUM(Fuel.SCHRABIDIUM, "S", 0x229999),
        BALEFIRE(Fuel.BALEFIRE, "BF", 0x40E43F),
        ANTISCHRABIDIUM(Fuel.ANTISCHRABIDIUM, "AS", 0xFF455B),
        HELIUM4(null, "He4", 0x82E4AC),
        POLONIUM(null, "Po", 0xC489FF),
        YARONITE(null, "Ya", 0xFFBB65);

        public final Fuel fuel;
        public final String symbol;
        public final int color;
        Component(Fuel fuel, String symbol, int color) {
            this.fuel = fuel;
            this.symbol = symbol;
            this.color = color;
        }

        public String translationKey() {
            return "gui.hbmstfr.monitor.component." + name().toLowerCase(Locale.ROOT);
        }
    }

    public static final class Entry {

        public final Component component;
        public final String id, symbol, translationKey, name;
        public final int color;
        public final double amount;
        public Entry(Component component, double amount) {
            this(component.name().toLowerCase(Locale.ROOT), component.symbol, component.translationKey(),
                    component.name(), component.color, amount);
        }

        public Entry(String id, String symbol, String key, String name, int color, double amount) {
            Component known;
            try {
                known = Component.valueOf(id.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ex) {
                known = null;
            }
            this.component = known;
            this.id = id;
            this.symbol = symbol;
            this.translationKey = key;
            this.name = name;
            this.color = color;
            this.amount = amount;
        }
    }

    public static List<Entry> entries(StfrCoreSimulation core, double poloniumMb, double yaroniteMb) {
        Map<String, Double> quantities = new LinkedHashMap<>(core.contents(false));
        if (poloniumMb > 0)
            quantities.merge("polonium", poloniumMb * StfrCoreSimulation.PLASMA_UNITS_PER_MB, Double::sum);
        if (yaroniteMb > 0)
            quantities.merge("yaronite", yaroniteMb * StfrCoreSimulation.PLASMA_UNITS_PER_MB, Double::sum);
        List<Entry> entries = new ArrayList<>();
        for (Map.Entry<String, Double> quantity : quantities.entrySet()) {
            double amount = quantity.getValue();
            if (!Double.isFinite(amount) || amount <= 0)
                continue;
            Substance v = CompositeRegistry.current().substances.get(quantity.getKey());
            entries.add(new Entry(quantity.getKey(), v == null ? "?" : v.symbol,
                    v == null ? "" : v.translationKey == null ? "" : v.translationKey,
                    v == null ? quantity.getKey() : v.name == null ? v.id : v.name, v == null ? 0x607785 : v.color,
                    amount));
        }
        entries.sort(
                Comparator.comparingDouble((Entry entry) -> entry.amount).reversed().thenComparing(entry -> entry.id));
        return entries;
    }

    public static int pages(int count) {
        return Math.max(1, (count + PAGE_SIZE - 1) / PAGE_SIZE);
    }

    public static int page(int page, int count) {
        return Math.floorMod(page, pages(count));
    }

    public static NBTTagCompound snapshot(List<Entry> entries, int requestedPage) {
        NBTTagCompound tag = new NBTTagCompound();
        NBTTagList list = new NBTTagList();
        double total = 0;
        for (Entry entry : entries) {
            NBTTagCompound value = new NBTTagCompound();
            value.setString("component", entry.id.toUpperCase(Locale.ROOT));
            value.setString("id", entry.id);
            value.setString("symbol", entry.symbol);
            value.setString("translationKey", entry.translationKey);
            value.setString("name", entry.name);
            value.setInteger("color", entry.color);
            value.setDouble("amount", entry.amount);
            list.appendTag(value);
            total += entry.amount;
        }
        tag.setTag("entries", list);
        tag.setDouble("total", total);
        tag.setInteger("page", page(requestedPage, entries.size()));
        tag.setInteger("pages", pages(entries.size()));
        return tag;
    }
}
