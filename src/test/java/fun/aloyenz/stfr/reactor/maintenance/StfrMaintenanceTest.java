package fun.aloyenz.stfr.reactor.maintenance;

import static fun.aloyenz.stfr.reactor.simulation.StfrPhysicsAcceptanceTest.check;
import static fun.aloyenz.stfr.reactor.simulation.StfrPhysicsAcceptanceTest.near;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import org.junit.jupiter.api.Test;

import fun.aloyenz.stfr.structure.StfrBlockRole;

class StfrMaintenanceTest {

    @Test
    void serviceAndRepair() {
        StfrMaintenance.Defect defect = new StfrMaintenance.Defect(BlockPos.ORIGIN, 0);
        Map<BlockPos, StfrBlockRole> serviceRoles = new HashMap<>();
        serviceRoles.put(BlockPos.ORIGIN, StfrBlockRole.EXACT);
        for (EnumFacing face : EnumFacing.VALUES)
            serviceRoles.put(BlockPos.ORIGIN.offset(face), StfrBlockRole.EXACT);
        Function<BlockPos, StfrBlockRole> lookup = pos -> serviceRoles.getOrDefault(pos, StfrBlockRole.UNASSIGNED);
        check(!StfrMaintenance.serviceable(BlockPos.ORIGIN, lookup),
                "Fully enclosed reactor block cannot request maintenance");
        for (EnumFacing face : EnumFacing.VALUES) {
            serviceRoles.put(BlockPos.ORIGIN.offset(face), StfrBlockRole.UNASSIGNED);
            check(StfrMaintenance.serviceable(BlockPos.ORIGIN, lookup),
                    "Each of six unsigned neighbors exposes a serviceable face");
            serviceRoles.put(BlockPos.ORIGIN.offset(face), StfrBlockRole.EXACT);
        }
        serviceRoles.put(BlockPos.ORIGIN, StfrBlockRole.UNASSIGNED);
        check(!StfrMaintenance.serviceable(BlockPos.ORIGIN, lookup),
                "Unassigned world blocks do not become reactor maintenance targets");
        for (int tick = 1; tick <= 6000; tick++) {
            defect.age++;
            check(defect.overdue() == (tick == 6000), "Deadline is exactly 6000 loaded ticks");
        }
        for (int click = 1; click <= 5; click++)
            check(defect.repair() == (click == 5), "Exactly five wrench uses repair a defect");
        near(StfrMaintenance.probability(false), .0001, "Original normal maintenance probability");
        near(StfrMaintenance.probability(true), .002, "Original hardcore probability");
        check(StfrMaintenance.candidates(BlockPos.ORIGIN, 0).size() == 120, "15 case positions in eight octants");
        for (int c = 1; c <= 6; c++)
            check(StfrMaintenance.candidates(BlockPos.ORIGIN, c).size() == 49, "49 candidates per stabilizer");
        StfrMaintenance maintenance = new StfrMaintenance(null);
        NBTTagCompound saved = new NBTTagCompound(), item = new NBTTagCompound();
        NBTTagList list = new NBTTagList();
        item.setLong("pos", new BlockPos(10, 20, 30).toLong());
        item.setInteger("component", 3);
        item.setInteger("age", 5999);
        item.setInteger("repairs", 4);
        item.setInteger("particle", 7);
        list.appendTag(item);
        saved.setTag("defects", list);
        maintenance.read(saved);
        check(maintenance.count() == 1 && maintenance.count(3) == 1, "Pending maintenance survives reload");
        NBTTagCompound roundTrip = maintenance.write().getTagList("defects", 10).getCompoundTagAt(0);
        check(roundTrip.getInteger("age") == 5999 && roundTrip.getInteger("repairs") == 4
                && roundTrip.getInteger("particle") == 7, "Repair progress, particle and deadline preserved");
    }
}
