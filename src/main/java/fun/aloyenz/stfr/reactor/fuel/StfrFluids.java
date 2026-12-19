package fun.aloyenz.stfr.reactor.fuel;

import com.hbm.blocks.fluid.FluidNTM;
import com.hbm.handler.pollution.PollutionHandler.PollutionType;
import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.trait.FT_Corrosive;
import com.hbm.inventory.fluid.trait.FT_Polluting;
import com.hbm.inventory.fluid.trait.FT_VentRadiation;
import com.hbm.render.misc.EnumSymbol;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.FluidRegistry;

/** HBM-compatible liquid product exported by the common turbine circuit. */
public final class StfrFluids {

    public static FluidType YARONITE;
    public static FluidType LIQUID_NITROGEN;
    public static FluidType LITHIUM6;
    public static FluidType BORON11;

    public static FluidType BALEFIRE_FUEL, SCHRABIDIUM_FUEL, BALEFIRE_RESIDUE, SCHRAB_RESIDUE;

    private StfrFluids() {
    }

    public static String migrateFuel(String name) {
        return switch (name) {
            case "BALEFIRE" -> "STFR_BALEFIRE_FUEL";
            case "SCHRABIDIC" -> "STFR_SCHRABIDIUM_FUEL";
            default -> name;
        };
    }

    public static boolean outputOnly(String name) {
        return "STFR_BALEFIRE_RESIDUE".equals(name) || "STFR_SCHRAB_RESIDUE".equals(name);
    }

    private static FluidType exotic(String name, int color) {
        FluidType type = new FluidType(name, color, 5, 0, 3, EnumSymbol.RADIATION) {

            @Override
            public ResourceLocation getTexture() {
                return new ResourceLocation("hbm", "textures/gui/fluids/hydrogen.png");
            }

            @Override
            public int getTint() {
                return color;
            }
        }.addTraits(Fluids.LIQUID, new FT_Corrosive(75), new FT_VentRadiation(1F),
                new FT_Polluting().release(PollutionType.POISON, 1F));
        Fluids.metaOrder.add(type);
        // Capsule handlers require a FluidStack. HBM's setupForgeFluidCompat also creates a bucket.
        FluidRegistry.registerFluid(
                new FluidNTM(type.getFFName(), new ResourceLocation("hbm", "blocks/forgefluid/fluid_default_still"),
                        new ResourceLocation("hbm", "blocks/forgefluid/fluid_default_flowing"), 0xFF000000 | color,
                        type).setTemperature(type.temperature + 273));
        return type;
    }

    /** Space is optional; resolve its registered fluid without loading any Space classes. */
    public static FluidType spaceNitrogen() {
        FluidType type = Fluids.fromName("NITROGEN");
        return type == Fluids.NONE ? null : type;
    }

    public static boolean isLiquidNitrogen(FluidType type) {
        return type != null && (type == LIQUID_NITROGEN || type == spaceNitrogen());
    }

    private static FluidType isotope(String name, int color) {
        FluidType type = new FluidType(name, color, 0, 0, 0, EnumSymbol.NONE) {

            @Override
            public ResourceLocation getTexture() {
                return new ResourceLocation("hbm", "textures/gui/fluids/hydrogen.png");
            }
        }.addTraits(Fluids.GASEOUS);
        Fluids.metaOrder.add(type);
        Fluids.setupForgeFluidCompat(type, new ResourceLocation("hbm", "blocks/forgefluid/fluid_default_still"),
                new ResourceLocation("hbm", "blocks/forgefluid/fluid_default_flowing"), 0xFF000000 | color);
        return type;
    }

    public static void init() {
        if (YARONITE != null)
            return;
        LITHIUM6 = isotope("STFR_LITHIUM6", 0xD9A8A0);
        BORON11 = isotope("STFR_BORON11", 0xA5B599);
        YARONITE = new FluidType("STFR_YARONITE", 0x8B1028, 4, 0, 2, EnumSymbol.RADIATION) {

            @Override
            public ResourceLocation getTexture() {
                return new ResourceLocation("hbmstfr", "textures/gui/fluids/stfr_yaronite.png");
            }

            @Override
            public int getTint() {
                return 0xFFFFFF;
            }
        }.addTraits(Fluids.LIQUID, new FT_Corrosive(60), new FT_VentRadiation(0.1F));
        Fluids.metaOrder.add(YARONITE);
        Fluids.setupForgeFluidCompat(YARONITE, new ResourceLocation("hbmstfr", "blocks/forgefluid/yaronite_still"),
                new ResourceLocation("hbmstfr", "blocks/forgefluid/yaronite_flowing"), 0xFFFFFFFF);
        LIQUID_NITROGEN = new FluidType("STFR_LIQUID_NITROGEN", 0x74D9EF, 2, 0, 0, EnumSymbol.CROYGENIC) {

            @Override
            public ResourceLocation getTexture() {
                return new ResourceLocation("hbm", "textures/gui/fluids/cryogel.png");
            }
        }.setTemp(-196).addTraits(Fluids.LIQUID);
        Fluids.metaOrder.add(LIQUID_NITROGEN);
        Fluids.setupForgeFluidCompat(LIQUID_NITROGEN,
                new ResourceLocation("hbm", "blocks/forgefluid/fluid_default_still"),
                new ResourceLocation("hbm", "blocks/forgefluid/fluid_default_flowing"), 0xFF74D9EF);
        BALEFIRE_FUEL = exotic("STFR_BALEFIRE_FUEL", 0x40E43F);
        SCHRABIDIUM_FUEL = exotic("STFR_SCHRABIDIUM_FUEL", 0x22CCCC);
        BALEFIRE_RESIDUE = exotic("STFR_BALEFIRE_RESIDUE", 0x618559);
        SCHRAB_RESIDUE = exotic("STFR_SCHRAB_RESIDUE", 0x487575);
    }
}
