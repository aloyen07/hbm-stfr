package fun.aloyenz.stfr.reactor.structure;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Collections;

import net.minecraft.init.Bootstrap;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import org.junit.jupiter.api.Test;

import fun.aloyenz.stfr.reactor.composite.CompositeCatalog;
import fun.aloyenz.stfr.reactor.composite.CompositeRegistry;

class StfrStartupFuelTest {

    @Test
    void heliumAndCustomInertFluidsCanReachTheIgnitionAttempt() {
        Bootstrap.register();
        CompositeCatalog previous = CompositeRegistry.current();
        try {
            ResourceLocation texture = new ResourceLocation("minecraft", "blocks/water_still");
            String name = "stfr_startup_inert_test";
            FluidRegistry.registerFluid(new Fluid(name, texture, texture));
            Fluid fluid = FluidRegistry.getFluid(name);
            for (String id : new String[]{"helium4", "custom_inert"}) {
                CompositeCatalog.Substance substance = new CompositeCatalog.Substance();
                substance.id = id;
                substance.symbol = "X";
                substance.fluid = name;
                CompositeRegistry.install(new CompositeCatalog(new CompositeCatalog.Settings(),
                        Collections.singletonList(substance), Collections.emptyList(), Collections.emptyMap()));
                assertTrue(StfrReactorChecks.acceptsStartupFluid(new FluidStack(fluid, 1000)));
                assertFalse(StfrReactorChecks.acceptsStartupFluid(new FluidStack(fluid, 0)));
            }
        } finally {
            CompositeRegistry.install(previous);
        }
    }

    @Test
    void emptyAndUnconfiguredFluidsStillCannotProvideFuel() {
        Bootstrap.register();
        assertFalse(StfrReactorChecks.acceptsStartupFluid(null));
        ResourceLocation texture = new ResourceLocation("minecraft", "blocks/water_still");
        FluidRegistry.registerFluid(new Fluid("stfr_startup_unknown_test", texture, texture));
        Fluid unknown = FluidRegistry.getFluid("stfr_startup_unknown_test");
        assertFalse(StfrReactorChecks.acceptsStartupFluid(new FluidStack(unknown, 1000)));
    }
}
