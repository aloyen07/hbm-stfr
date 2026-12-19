package fun.aloyenz.stfr.crafting;

import static com.hbm.inventory.OreDictManager.*;
import static com.hbm.items.ItemEnums.EnumCircuitType.*;
import static fun.aloyenz.stfr.block.STFRBlocks.*;
import static fun.aloyenz.stfr.crafting.StfrCrafting.*;
import static fun.aloyenz.stfr.item.STFRItems.*;

import com.hbm.blocks.ModBlocks;
import com.hbm.items.ModItems;
import net.minecraft.init.Items;
import net.minecraft.item.ItemStack;

final class StfrDeviceRecipes {

    private StfrDeviceRecipes() {
    }

    static void register() {
        assembly(new ItemStack(DATA_CABLE, 8), 10, 1000, ore(MINGRADE.wireDense(), 8), part(ModItems.plate_polymer, 8),
                circuit(BASIC, 4));
        assembly(new ItemStack(COVERED_LOGIC_CABLE, 8), 20, 2000, part(DATA_CABLE, 8), part(ModItems.plate_polymer, 16),
                ore(STEEL.plate(), 8), ore(RUBBER.ingot(), 8));
        assembly(new ItemStack(RADIATION_SHIELDED_LOGIC_CABLE, 8), 30, 4000, part(COVERED_LOGIC_CABLE, 8),
                ore(PB.plateCast(), 16), ore(STEEL.plate(), 8), ore(RUBBER.ingot(), 8));
        assembly(MAINFRAME, 60, 4000, ore(TCALLOY.plateCast(), 8), ore(ANY_HARDPLASTIC.ingot(), 8), circuit(BISMOID, 4),
                circuit(ADVANCED, 2), circuit(CONTROLLER, 1), circuit(CAPACITOR_BOARD, 2), ore(GOLD.wireDense(), 8),
                ore(BSCCO.wireDense(), 4), circuit(ATOMIC_CLOCK, 1));
        assembly(LOGIC_TRANSMITTER, 10, 1000, ore(STEEL.plate(), 4), circuit(BASIC, 4), circuit(ANALOG, 2),
                ore(MINGRADE.wireFine(), 4), part(DATA_CABLE, 2));
        assembly(LOGIC_RECEIVER, 10, 1000, ore(STEEL.plate(), 4), circuit(BASIC, 4), circuit(ANALOG, 2),
                ore(GOLD.wireFine(), 4), part(DATA_CABLE, 2));
        assembly(LOGIC_MONITOR, 30, 2000, ore(AL.plate(), 4), part(ModBlocks.glass_quartz, 2),
                part(ModItems.plate_polymer, 4), part(ModItems.powder_polymer, 4), ore(GOLD.wireFine(), 8),
                circuit(SILICON, 1), circuit(CHIP_BISMOID, 1), circuit(ADVANCED, 1), part(Items.REDSTONE, 2),
                part(Items.GLOWSTONE_DUST, 2));
        assembly(LOGIC_BREAKER, 10, 1000, ore(STEEL.plate(), 4), ore(MINGRADE.wireDense(), 4), circuit(BASIC, 1),
                circuit(CAPACITOR_BOARD, 1), ore(RUBBER.ingot(), 4));
        assembly(STFR_ALARM, 10, 1000, ore(STEEL.plate(), 4), circuit(BASIC, 1), part(ModItems.coil_copper, 2),
                part(ModItems.plate_polymer, 4));
        assembly(PRIVILEGES, 30, 2000, ore(TCALLOY.plateCast(), 4), circuit(BISMOID, 2), circuit(ADVANCED, 1),
                circuit(CONTROLLER, 1), part(ModItems.plate_polymer, 4), ore(GOLD.wireFine(), 4), part(DATA_CABLE, 2));
        assembly(KEY_CARD, 15, 1000, circuit(ADVANCED, 1), part(ModItems.plate_polymer, 2), ore(GOLD.wireFine(), 2),
                circuit(SILICON, 1));
        assembly(DETONATOR_CONNECTOR, 60, 8000, ore(TCALLOY.plateCast(), 8), ore(BSCCO.wireDense(), 4),
                circuit(BISMOID, 2), circuit(ADVANCED, 2), circuit(CONTROLLER_QUANTUM, 1), circuit(ATOMIC_CLOCK, 1),
                part(DATA_CABLE, 2));
        ion(assembly(DETONATOR, 120, 16000, ore(TCALLOY.plateCast(), 4), ore(ANY_HARDPLASTIC.ingot(), 8),
                circuit(CONTROLLER_QUANTUM, 2), circuit(CHIP_QUANTUM, 2), circuit(ADVANCED, 2),
                circuit(ATOMIC_CLOCK, 2), ore(GOLD.wireFine(), 8), circuit(CAPACITOR_BOARD, 2),
                part(ModItems.plate_polymer, 4)), 1000);
        assembly(AUTOPILOT_1, 120, 8000, part(MAINFRAME, 4), circuit(ADVANCED, 16), circuit(ANALOG, 8),
                circuit(ATOMIC_CLOCK, 8), part(ModItems.plate_polymer, 16), ore(TCALLOY.plateWelded(), 4),
                ore(GOLD.wireDense(), 16));
        assembly(AUTOPILOT_2, 180, 16000, part(AUTOPILOT_1, 1), circuit(BISMOID, 16), circuit(ADVANCED, 16),
                ore(BSCCO.wireDense(), 16), circuit(ATOMIC_CLOCK, 4), circuit(CONTROLLER, 8),
                ore(TCALLOY.plateWelded(), 4));
        ion(assembly(AUTOPILOT_3, 240, 32000, part(AUTOPILOT_2, 1), circuit(QUANTUM, 8), circuit(CHIP_QUANTUM, 8),
                ore(BSCCO.wireDense(), 32), circuit(CONTROLLER_QUANTUM, 8), ore(TCALLOY.plateWelded(), 4),
                ore(GOLD.wireDense(), 16)), 4000);
        ion(assembly(DESTABILIZER, 300, 64000, part(AUTOPILOT_3, 1), part(ModItems.laser_crystal_digamma, 1),
                ore(TCALLOY.plateWelded(), 8), ore(BSCCO.wireDense(), 64), circuit(CONTROLLER_QUANTUM, 8),
                circuit(QUANTUM, 16), part(ModItems.powder_euphemium, 16), circuit(CAPACITOR_BOARD, 16)), 4000);
        assembly(NETWORK_LOAD_ANALYZER, 20, 1000, ore(STEEL.plate(), 4), circuit(ANALOG, 2), circuit(BASIC, 2),
                part(ModBlocks.glass_quartz, 2), ore(CU.wireFine(), 4));
        assembly(REACTOR_ANALYSIS_WAND, 20, 1000, ore(TCALLOY.ingot(), 4), circuit(ANALOG, 2), circuit(ADVANCED, 2),
                part(ModBlocks.glass_quartz, 2));
        assembly(SIGNAL_MODIFIER, 20, 1000, ore(STEEL.plate(), 4), circuit(ANALOG, 1), circuit(CONTROLLER, 1),
                ore(GOLD.wireFine(), 4));
        assembly(MONITOR_PRESET_WAND, 20, 1000, part(ModItems.plate_polymer, 4), circuit(ADVANCED, 1),
                circuit(CONTROLLER, 1), part(ModBlocks.glass_quartz, 2));
    }
}
