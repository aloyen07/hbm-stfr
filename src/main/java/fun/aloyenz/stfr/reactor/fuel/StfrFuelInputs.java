package fun.aloyenz.stfr.reactor.fuel;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;

/** Independent setpoints survive temporary loss of a slot or stabilizer. */
public final class StfrFuelInputs {

    private static final EnumFacing[] ORDER = {EnumFacing.NORTH, EnumFacing.EAST, EnumFacing.SOUTH, EnumFacing.WEST,
            EnumFacing.UP, EnumFacing.DOWN};
    private final int[] levels = new int[6];
    private int selected;
    private int supported = (1 << EnumFacing.NORTH.getIndex()) | (1 << EnumFacing.EAST.getIndex())
            | (1 << EnumFacing.SOUTH.getIndex()) | (1 << EnumFacing.WEST.getIndex());

    public int get(EnumFacing face) {
        return levels[face.getIndex()];
    }

    public void setAll(int value) {
        for (EnumFacing face : ORDER)
            levels[face.getIndex()] = clamp(value);
    }

    public void adjustAll(int delta) {
        for (EnumFacing face : ORDER)
            adjust(face, delta);
    }

    public void adjust(EnumFacing face, int delta) {
        levels[face.getIndex()] = clamp(get(face) + delta);
    }

    public EnumFacing selected() {
        return ORDER[selected];
    }

    public void select(int delta) {
        selected = Math.floorMod(selected + delta, ORDER.length);
    }

    public void supported(int mask) {
        supported = mask & 63;
    }

    public int average() {
        int sum = 0, count = 0;
        for (EnumFacing face : ORDER)
            if ((supported & (1 << face.getIndex())) != 0) {
                sum += get(face);
                count++;
            }
        return count == 0 ? 0 : Math.round((float) sum / count);
    }

    public int minimum() {
        return extreme(false);
    }

    public int maximum() {
        return extreme(true);
    }

    private int extreme(boolean maximum) {
        int value = maximum ? 0 : 100;
        if (supported == 0)
            return 0;
        for (EnumFacing face : ORDER)
            if ((supported & (1 << face.getIndex())) != 0)
                value = maximum ? Math.max(value, get(face)) : Math.min(value, get(face));
        return value;
    }

    public NBTTagCompound write() {
        NBTTagCompound tag = new NBTTagCompound();
        for (EnumFacing face : ORDER)
            tag.setInteger(face.getName(), get(face));
        tag.setInteger("selected", selected);
        return tag;
    }

    public void readReactor(NBTTagCompound tag) {
        setAll(tag.getInteger("fuelInputLevel"));
        if (tag.hasKey("fuelInputs", 10))
            read(tag.getCompoundTag("fuelInputs"));
    }

    public void read(NBTTagCompound tag) {
        for (EnumFacing face : ORDER)
            levels[face.getIndex()] = clamp(tag.getInteger(face.getName()));
        selected = Math.floorMod(tag.getInteger("selected"), ORDER.length);
    }

    private static int clamp(int value) {
        return Math.max(0, Math.min(100, value));
    }
}
