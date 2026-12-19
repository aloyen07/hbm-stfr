package fun.aloyenz.stfr.reactor.fuel;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import net.minecraftforge.fluids.Fluid;

import fun.aloyenz.stfr.reactor.composite.CompositeCatalog.Substance;
import fun.aloyenz.stfr.reactor.composite.CompositeRegistry;
import fun.aloyenz.stfr.reactor.simulation.StfrCoreSimulation.Fuel;

/** Storage catalog only; accepting a capsule does not enable a core reaction. */
public final class StfrCapsuleFluids {

    private StfrCapsuleFluids() {
    }

    public static List<FluidType> fuelsAndWater() {
        List<FluidType> result = new ArrayList<>();
        for (Substance substance : CompositeRegistry.current().substances.values()) {
            if (substance.fluid == null || StfrFluids.outputOnly(substance.fluid))
                continue;
            FluidType type = Fluids.fromName(substance.fluid);
            if (type != Fluids.NONE && !result.contains(type))
                result.add(type);
        }
        return result;
    }

    public static Fuel legacyFuel(Fluid fluid) {
        if (fluid == null)
            return Fuel.NONE;
        FluidType[] types = {Fluids.DEUTERIUM, Fluids.TRITIUM, Fluids.HELIUM3, Fluids.HYDROGEN, StfrFluids.LITHIUM6,
                StfrFluids.BORON11, Fluids.AMAT, StfrFluids.SCHRABIDIUM_FUEL, StfrFluids.BALEFIRE_FUEL, Fluids.ASCHRAB};
        Fuel[] fuels = {Fuel.DEUTERIUM, Fuel.TRITIUM, Fuel.HELIUM3, Fuel.HYDROGEN, Fuel.LITHIUM6, Fuel.BORON11,
                Fuel.ANTIMATTER, Fuel.SCHRABIDIUM, Fuel.BALEFIRE, Fuel.ANTISCHRABIDIUM};
        for (int j = 0; j < types.length; j++)
            if (types[j] != null && types[j].getFF() == fluid)
                return fuels[j];
        return Fuel.NONE;
    }

    public static Fuel fuel(Fluid fluid) {
        String id = CompositeRegistry.substance(fluid);
        try {
            return id == null ? Fuel.NONE : Fuel.valueOf(id.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ignored) {
            return Fuel.NONE;
        }
    }

    public static String symbol(Fluid fluid) {
        String id = CompositeRegistry.substance(fluid);
        return id == null ? fluid == null ? "--" : "?" : CompositeRegistry.current().substances.get(id).symbol;
    }

    public static int color(Fluid fluid) {
        String id = CompositeRegistry.substance(fluid);
        return id == null ? 0x607785 : CompositeRegistry.current().substances.get(id).color;
    }

    public static boolean supported(FluidType type) {
        return type != null && type != Fluids.NONE && !StfrFluids.outputOnly(type.getName())
                && CompositeRegistry.substance(type.getFF()) != null;
    }

    public static boolean isAntimatter(FluidType type) {
        return type != null && (type == Fluids.AMAT || type == Fluids.ASCHRAB || isAntimatter(type.getFF()));
    }

    public static boolean isAntimatter(Fluid fluid) {
        String id = CompositeRegistry.substance(fluid);
        if (id != null && "antimatter".equals(CompositeRegistry.current().substances.get(id).kind))
            return true;
        return fluid != null && (Fluids.AMAT != null && fluid == Fluids.AMAT.getFF()
                || Fluids.ASCHRAB != null && fluid == Fluids.ASCHRAB.getFF());
    }
}
