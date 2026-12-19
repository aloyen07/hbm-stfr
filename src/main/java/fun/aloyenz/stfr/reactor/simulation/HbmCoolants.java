package fun.aloyenz.stfr.reactor.simulation;

import java.util.*;

import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.trait.FT_Heatable;

import fun.aloyenz.stfr.reactor.fuel.StfrFluids;
import fun.aloyenz.stfr.reactor.simulation.StfrCoolingConfig.Profile;

final class HbmCoolants {

    private HbmCoolants() {
    }
    static final class Binding {

        FluidType cold, hot;
    }
    static void resolve(StfrCoolingConfig cfg) {
        Set<FluidType> bound = new HashSet<>();
        Collections.addAll(bound, Fluids.WATER, Fluids.STEAM, Fluids.LUBRICANT, Fluids.HELIUM4, StfrFluids.YARONITE);
        for (Profile p : cfg.secondary) {
            if (!p.enabled)
                continue;
            FluidType cold = Fluids.fromName(p.fluid);
            FT_Heatable.HeatingStep step = cold != Fluids.NONE && cold.hasTrait(FT_Heatable.class)
                    ? cold.getTrait(FT_Heatable.class).getFirstStep()
                    : null;
            if (step == null || step.amountReq != 1 || step.amountProduced != 1 || step.typeProduced == null
                    || step.typeProduced == Fluids.NONE || cold.getFF() == null || step.typeProduced.getFF() == null
                    || p.fullPowerTemperature <= cold.temperature || !bound.add(cold) || !bound.add(step.typeProduced))
                throw new IllegalArgumentException(
                        "coolants.json: expected distinct HBM 1:1 heating recipe for " + p.fluid);
            p.bind(cold, step.typeProduced);
        }
    }

}
