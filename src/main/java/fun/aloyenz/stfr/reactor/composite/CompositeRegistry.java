package fun.aloyenz.stfr.reactor.composite;

import java.util.HashSet;
import java.util.Set;

import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;

import fun.aloyenz.stfr.reactor.composite.CompositeCatalog.Substance;

/** One catalog for all composite reactors; publication happens only after validation. */
public final class CompositeRegistry {

    private static volatile CompositeCatalog active = CompositeDefaults.create();
    private CompositeRegistry() {
    }

    public static CompositeCatalog current() {
        return active;
    }

    public static void installResolved(CompositeCatalog catalog) {
        Set<Fluid> bindings = new HashSet<>();
        for (Substance s : catalog.substances.values())
            if (s.fluid != null && !s.fluid.isEmpty()) {
                if (s.exportable && Fluids.fromName(s.fluid) == Fluids.NONE)
                    throw new IllegalArgumentException("substances.json: export requires an HBM fluid: " + s.fluid);
                Fluid fluid = fluid(s);
                if (fluid == null)
                    throw new IllegalArgumentException("substances.json: " + s.id + ": unknown fluid " + s.fluid);
                if (!bindings.add(fluid))
                    throw new IllegalArgumentException("substances.json: ambiguous fluid alias " + s.fluid);
            }
        install(catalog);
    }

    public static void install(CompositeCatalog catalog) {
        active = catalog;
        CompositeOutputs.resetWarnings();
    }

    public static Fluid fluid(Substance substance) {
        if (substance.fluid == null || substance.fluid.isEmpty())
            return null;
        FluidType type = Fluids.fromName(substance.fluid);
        return type != Fluids.NONE ? type.getFF() : FluidRegistry.getFluid(substance.fluid);
    }

    public static String substance(Fluid fluid) {
        if (fluid == null)
            return null;
        for (Substance substance : active.substances.values())
            if (fluid(substance) == fluid)
                return substance.id;
        return null;
    }
}
