package fun.aloyenz.stfr.reactor.simulation;

import java.util.*;
import java.util.function.Function;

import fun.aloyenz.stfr.reactor.composite.CompositeRegistry;

/** One capacity shared by typed product volumes, including fractional venting. */
public class ProductInventory {

    public static final int CAPACITY = 600_000;
    public static int alarmLevel(int amount) {
        return amount >= CAPACITY ? 2 : amount >= CAPACITY * 9 / 10 ? 1 : 0;
    }
    final Map<String, Component> components = new LinkedHashMap<>();
    final Component helium;
    private int ticks;
    interface Volume {

        int getFill();

        void setFill(int amount);

        int color();
    }

    final Function<String, Volume> create;

    static final class Component {

        final Volume volume;
        String symbol;
        double pending;
        int previous, accepted, input, output;

        Component(Volume tank, String symbol) {
            this.volume = tank;
            this.symbol = symbol;
        }

        int insert(int requested, int room) {
            int moved = Math.min(Math.max(0, requested), room);
            if (moved > 0) {
                volume.setFill(volume.getFill() + moved);
                accepted += moved;
            }
            return moved;
        }

        void settle(int room) {
            pending -= insert((int) pending, room);
        }

        // Native HBM pipes debit the tank directly. Account for both directions even at constant fill.
        void sample() {
            input = accepted;
            output = Math.max(0, previous + accepted - volume.getFill());
            previous = volume.getFill();
            accepted = 0;
        }
    }

    ProductInventory(Volume heliumTank, Function<String, Volume> create) {
        this.create = create;
        helium = new Component(heliumTank, "He4");
        reset();
    }

    int revision;
    final void reset() {
        components.clear();
        components.put("HELIUM4", helium);
        for (var s : CompositeRegistry.current().substances.values())
            if (s.exportable)
                component(s.fluid).symbol = s.symbol;
        revision++;
        ticks = 0;
    }

    private Component component(String name) {
        return components.computeIfAbsent(name, key -> {
            revision++;
            Volume volume = create.apply(key);
            if (volume == null)
                throw new IllegalArgumentException("Unknown STFR product " + name);
            return new Component(volume, key);
        });
    }

    public int amount() {
        int total = 0;
        for (Component c : components.values())
            total += c.volume.getFill();
        return total;
    }

    public int room() {
        return Math.max(0, CAPACITY - amount());
    }

    int insertHelium(int amount) {
        return helium.insert(amount, room());
    }

    void vent(String name, double mb) {
        if (!(mb > 0) || !Double.isFinite(mb))
            return;
        Component c = component(name);
        c.pending += mb;
        if (c.pending >= 1)
            c.settle(room());
    }

    public void tick() {
        boolean sample = ++ticks == 20;
        for (Component c : components.values()) {
            if (c.pending >= 1)
                c.settle(room());
            if (sample)
                c.sample();
        }
        if (sample)
            ticks = 0;
    }

}
