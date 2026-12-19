package fun.aloyenz.stfr.crafting;

import static com.hbm.inventory.OreDictManager.*;
import static com.hbm.items.ItemEnums.EnumCircuitType.*;
import static fun.aloyenz.stfr.block.STFRBlocks.*;
import static fun.aloyenz.stfr.crafting.StfrCrafting.*;
import static fun.aloyenz.stfr.item.STFRItems.*;

import com.hbm.blocks.BlockEnums;
import com.hbm.blocks.ModBlocks;
import com.hbm.items.ModItems;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

final class StfrComponentRecipes {

    private StfrComponentRecipes() {
    }

    static void register() {
        assembly(STFR_PLASMA_LENS, 30, 4000, part(ModBlocks.glass_quartz, 4), ore(TCALLOY.plateCast(), 4),
                ore(CU.wireDense(), 4), part(ModItems.laser_crystal_co2, 1), circuit(ANALOG, 1),
                circuit(CAPACITOR_BOARD, 1), part(Items.GLOWSTONE_DUST, 6));
        assembly(STFR_VAPORIZING_LENS, 15, 2000, part(STFR_AUXILIARY_QUARTZ_LENS, 1), part(Items.REDSTONE, 8),
                part(ModItems.laser_crystal_co2, 1));
        assembly(STFR_AUXILIARY_QUARTZ_LENS, 15, 2000, part(ModBlocks.glass_quartz, 4), ore(STEEL.plate(), 4),
                ore(CU.wireDense(), 2), ore(QUARTZ.dust(), 8));
        assembly(new ItemStack(BSCCO_COIL_STAIRS, 2), 10, 1000, coil(1, 0), ore(CU.pipe(), 2),
                part(ModItems.plate_polymer, 2));
        assembly(new ItemStack(BSCCO_STAIRS, 2), 15, 2000, coil(1, 2), ore(CU.pipe(), 2),
                part(ModItems.plate_polymer, 2));
        assembly(new ItemStack(BSCCO_COIL_STAIRS_WELDED, 2), 15, 2000, coil(1, 1), ore(CU.pipe(), 2),
                part(ModItems.plate_polymer, 2));
        assembly(new ItemStack(COMBINE_STEEL_STAIRS, 2), 10, 1000, part(ModBlocks.block_combine_steel, 1));
        assembly(TECHNETIUM_ELECTRODE, 20, 2000, ore(TCALLOY.ingot(), 4), ore(CU.wireDense(), 4),
                ore(STEEL.plateCast(), 2));
        assembly(SCHRABIDATE_ELECTRODE, 30, 4000, ore(SBD.ingot(), 4), ore(GOLD.wireDense(), 4),
                ore(TCALLOY.plateCast(), 2));
        assembly(BSCCO_ELECTRODE_HANDLER, 45, 4000, coil(4, 0), ore(BSCCO.wireDense(), 8), ore(TCALLOY.plateCast(), 4),
                circuit(BISMOID, 1), circuit(CONTROLLER, 1), part(ModItems.motor_desh, 2), circuit(CAPACITOR_BOARD, 1));
        assembly(ELECTRODE_MECHANISM, 60, 4000, ore(TCALLOY.ingot(), 8), ore(CU.wireDense(), 8), circuit(BISMOID, 1),
                circuit(ADVANCED, 1), circuit(CAPACITOR_BOARD, 1), part(ModItems.motor_desh, 2),
                ore(BSCCO.wireDense(), 2));
        assembly(MULTI_FLUID_PORT, 60, 4000, ore(TCALLOY.plateCast(), 16), ore(CU.pipe(), 8), ore(STEEL.pipe(), 8),
                part(ModBlocks.cm_port, 1, BlockEnums.EnumCMMaterials.TCALLOY), ore(BSCCO.wireDense(), 16),
                circuit(BISMOID, 1), part(ModBlocks.cm_engine, 1, BlockEnums.EnumCMEngines.BISMUTH),
                circuit(CAPACITOR_BOARD, 1), ore(RUBBER.ingot(), 8));
        assembly(FUEL_SLOT, 45, 4000, part(ModBlocks.brick_compound, 2), coil(1, 0), ore(TCALLOY.plateCast(), 8),
                ore(W.plateCast(), 4), ore(ANY_HARDPLASTIC.ingot(), 8), circuit(ANALOG, 1),
                part(ModItems.motor_desh, 2));
        assembly(CAPSULE_FILLER, 45, 4000, part(ModBlocks.machine_fluidtank, 1), ore(STEEL.pipe(), 4),
                ore(TCALLOY.plateCast(), 8), ore(ANY_HARDPLASTIC.ingot(), 4), circuit(BISMOID, 1),
                part(ModItems.motor_desh, 2));
        assembly(FUEL_CAPSULE, 45, 2000, ore(DESH.plateCast(), 4), ore(W.plateCast(), 4), ore(TCALLOY.plateCast(), 8),
                ore(PB.plateCast(), 4), ore(RUBBER.ingot(), 8), ore(CU.pipe(), 4), part(ModBlocks.glass_quartz, 2));
        assembly(MAGNETIC_FUEL_CAPSULE, 60, 4000, part(FUEL_CAPSULE, 1), coil(2, 1), ore(TCALLOY.plateCast(), 8),
                ore(W.plateCast(), 4), part(ModItems.battery_sc_americium, 1), circuit(BISMOID, 1));
        assembly(MAGNETIC_CAPSULE_FILLER, 60, 6000, part(CAPSULE_FILLER, 1), coil(2, 1), ore(TCALLOY.plateCast(), 8),
                part(ModItems.battery_sc_americium, 1), circuit(BISMOID, 2));

        assembly(STRUCTURE_ANALYZER, 60, 4000, ore(TCALLOY.plateCast(), 8), ore(ANY_HARDPLASTIC.ingot(), 8),
                circuit(BISMOID, 4), circuit(CONTROLLER, 2), ore(GOLD.wireDense(), 4), part(ModBlocks.glass_quartz, 2));
        assembly(SOLID_INJECTOR, 45, 4000, ore(TCALLOY.plateCast(), 8), ore(PB.plateCast(), 8), ore(STEEL.shell(), 4),
                ore(STEEL.pipe(), 4), part(ModItems.laser_crystal_co2, 1), circuit(BISMOID, 1),
                part(ModItems.motor_desh, 2), circuit(CAPACITOR_BOARD, 1), part(ModBlocks.glass_quartz, 2));
    }
}
