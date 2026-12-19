package fun.aloyenz.stfr.item.fuel;

import static org.junit.jupiter.api.Assertions.*;

import java.lang.reflect.Method;

import com.hbm.inventory.fluid.FluidType;
import com.hbm.inventory.fluid.Fluids;
import com.hbm.render.misc.EnumSymbol;
import net.minecraft.init.Bootstrap;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandlerItem;
import org.junit.jupiter.api.Test;

final class StfrMagneticCapsuleTest {

    @Test
    void capacityGradeAndContentsSurviveReload() throws Exception {
        Bootstrap.register();
        ItemStack magnetic = new ItemStack(new ItemMagneticFuelCapsule());
        ItemStack ordinary = new ItemStack(new ItemFuelCapsule());
        assertEquals(16_000, ItemFuelCapsule.getCapacity(magnetic));
        assertEquals(100_000, ItemFuelCapsule.getCapacity(ordinary));
        assertTrue(ItemFuelCapsule.isMagnetic(magnetic));
        assertFalse(ItemFuelCapsule.isMagnetic(ordinary));
        IFluidHandlerItem handler = (IFluidHandlerItem) magnetic.getItem().initCapabilities(magnetic, null);
        Method fill = handler.getClass().getDeclaredMethod("fillFromMachine", FluidStack.class);
        fill.setAccessible(true);
        assertEquals(0, handler.fill(new FluidStack(FluidRegistry.WATER, 1000), true));
        assertEquals(16_000, fill.invoke(handler, new FluidStack(FluidRegistry.WATER, 100_000)));
        assertEquals(5, ItemFuelCapsule.getFillGrade(magnetic));
        assertEquals(0, fill.invoke(handler, new FluidStack(FluidRegistry.WATER, 1)));
        ItemStack restored = magnetic.copy();
        IFluidHandlerItem loaded = (IFluidHandlerItem) restored.getItem().initCapabilities(restored, null);
        assertEquals(16_000, loaded.getTankProperties()[0].getContents().amount);
        assertEquals(1000, loaded.drain(1000, true).amount);
        assertEquals(15_000, loaded.getTankProperties()[0].getContents().amount);
    }

    @Test
    void onlyMagneticCapsuleAcceptsEitherAntimatterFluid() throws Exception {
        Bootstrap.register();
        FluidType oldAmat = Fluids.AMAT, oldAschrab = Fluids.ASCHRAB;
        try {
            Fluids.AMAT = new FluidType("TEST_STFR_CAPSULE_AMAT", 0, 0, 0, 0, EnumSymbol.ANTIMATTER);
            Fluids.ASCHRAB = new FluidType("TEST_STFR_CAPSULE_ASCHRAB", 0, 0, 0, 0, EnumSymbol.ANTIMATTER);
            for (FluidType type : new FluidType[]{Fluids.AMAT, Fluids.ASCHRAB}) {
                ResourceLocation texture = new ResourceLocation("minecraft", "blocks/water_still");
                FluidRegistry.registerFluid(new Fluid(type.getFFName(), texture, texture));
                Fluid fluid = type.getFF();
                assertNotNull(fluid);
                for (ItemFuelCapsule item : new ItemFuelCapsule[]{new ItemFuelCapsule(),
                        new ItemMagneticFuelCapsule()}) {
                    ItemStack stack = new ItemStack(item);
                    IFluidHandlerItem handler = (IFluidHandlerItem) item.initCapabilities(stack, null);
                    Method fill = handler.getClass().getDeclaredMethod("fillFromMachine", FluidStack.class);
                    fill.setAccessible(true);
                    assertEquals(ItemFuelCapsule.isMagnetic(stack) ? 1000 : 0,
                            fill.invoke(handler, new FluidStack(fluid, 1000)));
                }
            }
        } finally {
            Fluids.AMAT = oldAmat;
            Fluids.ASCHRAB = oldAschrab;
        }
    }

}
