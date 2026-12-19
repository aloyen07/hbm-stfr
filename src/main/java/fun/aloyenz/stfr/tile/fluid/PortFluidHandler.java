package fun.aloyenz.stfr.tile.fluid;

import java.util.ArrayList;

import com.hbm.inventory.fluid.Fluids;
import com.hbm.inventory.fluid.tank.FluidTankNTM;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.FluidTankProperties;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;

final class PortFluidHandler implements IFluidHandler {

    private final TileEntityMultiFluidPort port;

    PortFluidHandler(TileEntityMultiFluidPort port) {
        this.port = port;
    }

    private static boolean matches(FluidTankNTM tank, FluidStack fluid) {
        return tank != null && tank.getTankType().getFF() == fluid.getFluid();
    }

    @Override
    public IFluidTankProperties[] getTankProperties() {
        if (port.isolated())
            return new IFluidTankProperties[0];
        var all = new ArrayList<IFluidTankProperties>();
        all.add(property(port.water(), true, false));
        all.add(property(port.lube(), true, false));
        all.add(property(port.steam(), false, port.steamOutputAllowed()));
        for (FluidTankNTM tank : port.productTanks()) {
            all.add(new FluidTankProperties(new FluidStack(tank.getTankType().getFF(), tank.getFill()),
                    tank.getFill() + port.productsSpace(), false, true));
        }
        all.add(property(port.yaronite(), false, true));
        if (port.secondaryCold() != null) {
            all.add(property(port.secondaryCold(), port.secondaryInput() != null, false));
            all.add(property(port.secondaryHot(), false, true));
        }
        return all.toArray(new IFluidTankProperties[0]);
    }

    @Override
    public int fill(FluidStack fluid, boolean doFill) {
        if (port.isolated() || fluid == null || fluid.amount <= 0)
            return 0;
        FluidTankNTM tank = fluid.getFluid() == Fluids.WATER.getFF()
                ? port.water()
                : fluid.getFluid() == Fluids.LUBRICANT.getFF()
                        ? port.lube()
                        : matches(port.secondaryInput(), fluid) ? port.secondaryInput() : null;
        if (tank == null)
            return 0;
        int amount = Math.min(fluid.amount, tank.getMaxFill() - tank.getFill());
        if (doFill && amount > 0) {
            tank.setFill(tank.getFill() + amount);
            port.dirty();
        }
        return amount;
    }

    @Override
    public FluidStack drain(FluidStack fluid, boolean doDrain) {
        if (port.isolated() || fluid == null || fluid.amount <= 0)
            return null;
        for (FluidTankNTM tank : port.getSendingTanks())
            if (matches(tank, fluid) && tank.getFill() > 0)
                return drainTank(tank, fluid.amount, doDrain);
        return null;
    }

    @Override
    public FluidStack drain(int amount, boolean doDrain) {
        for (FluidTankNTM tank : port.getSendingTanks())
            if (tank.getFill() > 0)
                return drainTank(tank, amount, doDrain);
        return null;
    }

    private static IFluidTankProperties property(FluidTankNTM tank, boolean fill, boolean drain) {
        if (tank == null)
            return new FluidTankProperties(null, 0, false, false);
        return new FluidTankProperties(new FluidStack(tank.getTankType().getFF(), tank.getFill()), tank.getMaxFill(),
                fill, drain);
    }

    private FluidStack drainTank(FluidTankNTM tank, int requested, boolean doDrain) {
        if (tank == port.steam() && !port.steamOutputAllowed())
            return null;
        if (tank == null || requested <= 0 || tank.getFill() <= 0)
            return null;
        int amount = Math.min(requested, tank.getFill());
        if (doDrain) {
            tank.setFill(tank.getFill() - amount);
            port.dirty();
        }
        return new FluidStack(tank.getTankType().getFF(), amount);
    }
}
