package fun.aloyenz.stfr.reactor.composite;

import java.util.*;

import net.minecraft.nbt.NBTTagCompound;

/** Unknown IDs survive catalog changes, including fractional inventories and neutron energy. */
public final class CompositeInventory {

    public static final double MIN_CORE_AMOUNT = 1D;
    private final Map<String, Double> core = new LinkedHashMap<>(), casing = new LinkedHashMap<>();
    public final Map<String, Double> reactionExtents = new LinkedHashMap<>(), reactionPower = new LinkedHashMap<>();
    public final Map<String, Double> reactionEnergy = new LinkedHashMap<>();
    public final Map<String, Double> consumption = new LinkedHashMap<>();
    public double neutronEnergy;
    public Map<String, Double> amounts(boolean inCase) {
        return Collections.unmodifiableMap(inCase ? casing : core);
    }

    public double amount(String id, boolean inCase) {
        return (inCase ? casing : core).getOrDefault(id, 0D);
    }

    public void set(String id, boolean inCase, double value) {
        if (id == null || id.isEmpty() || !Double.isFinite(value) || value < 0)
            throw new IllegalArgumentException("Invalid inventory " + id);
        Map<String, Double> target = inCase ? casing : core;
        if (value == 0)
            target.remove(id);
        else
            target.put(id, value);
    }

    public void add(String id, boolean inCase, double value) {
        set(id, inCase, amount(id, inCase) + value);
    }

    public double total(boolean inCase) {
        return (inCase ? casing : core).values().stream().mapToDouble(Double::doubleValue).sum();
    }

    public void discardTraceCoreAmounts() {
        core.values().removeIf(amount -> amount < MIN_CORE_AMOUNT);
        if (!core.containsKey("neutron"))
            neutronEnergy = 0;
    }

    public void clear() {
        core.clear();
        casing.clear();
        neutronEnergy = 0;
        resetRates();
    }

    public void resetRates() {
        reactionExtents.clear();
        reactionPower.clear();
        reactionEnergy.clear();
        consumption.clear();
    }

    public void purge(double fraction) {
        core.replaceAll((id, amount) -> amount * (1 - fraction));
        neutronEnergy *= 1 - fraction;
    }

    public CompositeInventory copy() {
        CompositeInventory copy = new CompositeInventory();
        copy.core.putAll(core);
        copy.casing.putAll(casing);
        copy.neutronEnergy = neutronEnergy;
        return copy;
    }

    public NBTTagCompound write() {
        return Storage.write(this);
    }

    private static final class Storage {

        static NBTTagCompound write(CompositeInventory inv) {
            NBTTagCompound tag = new NBTTagCompound();
            for (boolean inCase : new boolean[]{false, true}) {
                NBTTagCompound amounts = new NBTTagCompound();
                for (Map.Entry<String, Double> entry : inv.amounts(inCase).entrySet())
                    amounts.setDouble(entry.getKey(), entry.getValue());
                tag.setTag(inCase ? "case" : "core", amounts);
            }
            tag.setDouble("neutronEnergy", inv.neutronEnergy);
            return tag;
        }
    }
    public void read(NBTTagCompound tag) {
        clear();
        for (boolean inCase : new boolean[]{false, true}) {
            NBTTagCompound values = tag.getCompoundTag(inCase ? "case" : "core");
            for (String id : values.getKeySet()) {
                double amount = values.getDouble(id);
                if (Double.isFinite(amount) && amount > 0)
                    set(id, inCase, amount);
            }
        }
        double energy = tag.getDouble("neutronEnergy");
        neutronEnergy = Double.isFinite(energy) && amount("neutron", false) > 0 ? Math.max(0, energy) : 0;
    }
}
