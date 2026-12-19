package fun.aloyenz.stfr.reactor.cooling;

import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.trait.FT_Heatable;

public final class HbmSteamRecipe {

    private HbmSteamRecipe() {
    }

    /** Uses HBM's own WATER heating recipe, so addon updates cannot desync the coolant loop. */
    public static SteamRecipe resolve() {
        if (Fluids.WATER == null || !Fluids.WATER.hasTrait(FT_Heatable.class))
            return null;
        FT_Heatable.HeatingStep step = Fluids.WATER.getTrait(FT_Heatable.class).getFirstStep();
        if (step == null || step.typeProduced != Fluids.STEAM || step.amountReq <= 0 || step.amountProduced <= 0)
            return null;
        return new SteamRecipe(step.amountReq, step.amountProduced);
    }

}
