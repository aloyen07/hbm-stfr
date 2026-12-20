package fun.aloyenz.stfr.reactor;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.item.EntityFallingBlock;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.inventory.IInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.DamageSource;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;

import fun.aloyenz.stfr.entity.EntityStfrDebris;
import fun.aloyenz.stfr.reactor.failure.StfrFailureEffects;
import fun.aloyenz.stfr.reactor.physics.StfrSelfDestructMechanics;
import fun.aloyenz.stfr.reactor.physics.StfrTurbineOverheat;
import fun.aloyenz.stfr.reactor.structure.StfrStructureValidator;
import fun.aloyenz.stfr.structure.StfrBlockRole;
import fun.aloyenz.stfr.structure.StfrRadialSymmetry;
import fun.aloyenz.stfr.structure.StfrStructureTemplate;
import fun.aloyenz.stfr.tile.fluid.TileEntityFuelSlot;
import fun.aloyenz.stfr.tile.reactor.TileEntityElectrodeProxy;
import fun.aloyenz.stfr.tile.reactor.TileEntityRotorPlaceholder;
import fun.aloyenz.stfr.tile.structure.TileEntityStructureAnalyzer;

final class StfrReactorEffects {

    private StfrReactorEffects() {
    }

    static void ejectVaporizingSection(StfrReactor r, World world, EnumFacing side) {
        if (!r.failure.allowsPhysical(world, StfrFailureEffects.STRUCTURE))
            return;
        BlockPos origin = r.center.subtract(StfrStructureTemplate.CENTER);
        TileEntityStructureAnalyzer analyzer = StfrStructureValidator.matchingAnalyzer(world, r.center);
        for (StfrStructureTemplate.Cell cell : StfrStructureTemplate.cells()) {
            StfrBlockRole role = analyzer == null ? cell.defaultRole : analyzer.getRole(cell.localPos);
            if (StfrRadialSymmetry.sourceDirection(cell.localPos) == side
                    && (!role.requiresAir() || r.rotorPositions.contains(cell.localPos.toLong())))
                ejectVaporizingBlock(r, world, origin.add(cell.localPos), side);
        }
    }

    private static void ejectVaporizingBlock(StfrReactor r, World world, BlockPos pos, EnumFacing side) {
        if (!world.isBlockLoaded(pos) || world.isAirBlock(pos))
            return;
        IBlockState state = world.getBlockState(pos);
        TileEntity tile = world.getTileEntity(pos);
        // Moving rotors are stored in unbreakable anchors. Only unwrap this reactor's anchors.
        if (tile instanceof TileEntityRotorPlaceholder rotor) {
            if (!r.center.equals(rotor.center()))
                return;
            state = rotor.original();
            if (state == null)
                state = r.hiddenRotors.get(pos.subtract(r.center.subtract(StfrStructureTemplate.CENTER)).toLong());
        } else if (tile instanceof TileEntityElectrodeProxy electrode) {
            if (!r.center.equals(electrode.center()))
                return;
            state = electrode.original();
        }
        if (state == null || state.getBlock() == Blocks.AIR || tile instanceof TileEntityStructureAnalyzer
                || state.getMaterial().isLiquid() || state.getBlockHardness(world, pos) < 0)
            return;

        NBTTagList inventory = new NBTTagList();
        NBTTagCompound payload = null;
        if (tile instanceof TileEntityFuelSlot slot)
            addDrop(inventory, slot.getCapsule());
        else if (tile instanceof IInventory items) {
            for (int i = 0; i < items.getSizeInventory(); i++)
                addDrop(inventory, items.getStackInSlot(i));
        } else if (tile != null && !(tile instanceof TileEntityRotorPlaceholder)
                && !(tile instanceof TileEntityElectrodeProxy))
            payload = tile.writeToNBT(new NBTTagCompound());

        EntityStfrDebris debris = new EntityStfrDebris(world, pos, state, r.center, pos.getY(), 600, 0);
        debris.dropOnLanding(inventory);
        debris.tileEntityData = payload;
        debris.getEntityData().setUniqueId("stfrOwner", r.id);
        Vec3d outward = new Vec3d(side.getDirectionVec()).scale(.9);
        debris.launch(StfrSelfDestructMechanics.shellVelocity(pos.subtract(r.center), world.rand).add(outward));
        if (!world.spawnEntity(debris))
            return;
        if (tile != null)
            world.removeTileEntity(pos);
        if (!world.setBlockToAir(pos)) {
            debris.setDead();
            if (tile != null)
                world.setTileEntity(pos, tile);
            return;
        }
        long local = pos.subtract(r.center.subtract(StfrStructureTemplate.CENTER)).toLong();
        r.hiddenRotors.remove(local);
        r.aimedElectrodes.remove(local);
    }

    private static void addDrop(NBTTagList drops, ItemStack stack) {
        if (!stack.isEmpty())
            drops.appendTag(stack.writeToNBT(new NBTTagCompound()));
    }

    static void ejectOverheatCasing(StfrReactor r, World world) {
        if (!r.failure.allowsPhysical(world, StfrFailureEffects.STRUCTURE))
            return;
        BlockPos origin = r.center.subtract(StfrStructureTemplate.CENTER);
        for (StfrStructureTemplate.Cell cell : StfrStructureTemplate.cells()) {
            BlockPos pos = origin.add(cell.localPos);
            if (pos.distanceSq(r.center) <= 36 && r.operatingCaseCell(cell))
                ejectOverheatBlock(r, world, pos, false);
        }
    }

    static void tickOverheatSurface(StfrReactor r, World world, double radius, int tick) {
        if (tick % 10 == 0 && r.failure.allowsPhysical(world, StfrFailureEffects.PLAYER_DAMAGE)) {
            Vec3d center = new Vec3d(r.center).add(.5, .5, .5);
            for (EntityPlayer player : world.playerEntities) {
                if (player.isSpectator() || player.capabilities.isCreativeMode)
                    continue;
                double distance = player.getPositionEyes(1).distanceTo(center);
                if (distance <= radius + 1.5)
                    player.attackEntityFrom(DamageSource.MAGIC, 4F);
            }
        }
        if (tick < StfrTurbineOverheat.DEBRIS)
            return;
        double reach = radius + 6;
        if (r.failure.allowsPhysical(world, StfrFailureEffects.SHOCKWAVE))
            attract(r, world, reach, tick);
        if (!r.failure.allowsPhysical(world, StfrFailureEffects.STRUCTURE))
            return;
        // Sample successive portions of the shell, limiting block updates and entity spawns.
        Random random = new Random(r.center.toLong() ^ tick * 0x9E3779B97F4A7C15L);
        int removed = 0;
        int bound = (int) Math.ceil(reach);
        for (int i = 0; i < 64 && removed < 3; i++) {
            BlockPos pos = r.center.add(random.nextInt(bound * 2 + 1) - bound, random.nextInt(bound * 2 + 1) - bound,
                    random.nextInt(bound * 2 + 1) - bound);
            double distance = Math.sqrt(pos.distanceSq(r.center));
            if (distance >= radius - 3 && distance <= reach && ejectOverheatBlock(r, world, pos, true))
                removed++;
        }
    }

    private static void attract(StfrReactor r, World world, double reach, int tick) {
        Vec3d center = new Vec3d(r.center).add(.5, .5, .5);
        double force = .01
                + .075 * StfrTurbineOverheat.progress(tick, StfrTurbineOverheat.DEBRIS, StfrTurbineOverheat.FULL_SIZE);
        for (Entity entity : world.getEntitiesWithinAABB(Entity.class, new AxisAlignedBB(r.center).grow(reach))) {
            if (entity instanceof EntityPlayer
                    && (((EntityPlayer) entity).isSpectator() || ((EntityPlayer) entity).capabilities.isCreativeMode))
                continue;
            Vec3d delta = center.subtract(entity.getEntityBoundingBox().getCenter());
            if (delta.lengthSquared() > reach * reach)
                continue;
            Vec3d impulse = delta.normalize().scale(force);
            entity.addVelocity(impulse.x, impulse.y, impulse.z);
            entity.velocityChanged = true;
        }
    }

    private static boolean ejectOverheatBlock(StfrReactor r, World world, BlockPos pos, boolean orbit) {
        if (!world.isBlockLoaded(pos) || world.isAirBlock(pos))
            return false;
        IBlockState state = world.getBlockState(pos);
        if (state.getMaterial().isLiquid() || state.getBlockHardness(world, pos) < 0
                || world.getTileEntity(pos) instanceof TileEntityStructureAnalyzer)
            return false;
        TileEntity tile = world.getTileEntity(pos);
        EntityStfrDebris debris = new EntityStfrDebris(world, pos, state, r.center, pos.getY(), 600, 200);
        if (tile != null)
            debris.tileEntityData = tile.writeToNBT(new NBTTagCompound());
        debris.getEntityData().setUniqueId("stfrOwner", r.id);
        if (orbit)
            debris.overheatOrbit(r.stateTicks());
        else
            debris.launch(StfrSelfDestructMechanics.shellVelocity(pos.subtract(r.center), world.rand));
        if (!world.spawnEntity(debris))
            return false;
        if (tile != null)
            world.removeTileEntity(pos);
        if (!world.setBlockToAir(pos)) {
            debris.setDead();
            if (tile != null)
                world.setTileEntity(pos, tile);
            return false;
        }
        world.playEvent(2001, pos, Block.getStateId(state));
        return true;
    }

    static void disassembleSelfDestruct(StfrReactor r, World world, boolean seals) {
        if (!r.failure.allowsPhysical(world, StfrFailureEffects.STRUCTURE))
            return;
        BlockPos origin = r.center.subtract(StfrStructureTemplate.CENTER);
        TileEntityStructureAnalyzer analyzer = StfrStructureValidator.matchingAnalyzer(world, r.center);
        for (StfrStructureTemplate.Cell cell : StfrStructureTemplate.cells()) {
            if (r.rotorPositions.contains(cell.localPos.toLong()))
                continue;
            StfrBlockRole role = analyzer == null ? cell.defaultRole : analyzer.getRole(cell.localPos);
            if (seals ? role != StfrBlockRole.SEAL : !r.destructibleBlock(cell.localPos) || role == StfrBlockRole.SEAL)
                continue;
            BlockPos pos = origin.add(cell.localPos);
            if (!world.isBlockLoaded(pos))
                continue;
            IBlockState state = world.getBlockState(pos);
            if (state.getBlock() == Blocks.AIR || state.getBlockHardness(world, pos) < 0)
                continue;
            if (!seals) {
                world.destroyBlock(pos, false);
                continue;
            }
            EntityStfrDebris debris = new EntityStfrDebris(world, pos, state, r.center, pos.getY(), 600, 200);
            TileEntity tile = world.getTileEntity(pos);
            if (tile != null)
                debris.tileEntityData = tile.writeToNBT(new NBTTagCompound());
            debris.launch(StfrSelfDestructMechanics.shellVelocity(pos.subtract(r.center), world.rand));
            debris.getEntityData().setUniqueId("stfrOwner", r.id);
            // Spawn cancellation must leave the original material and inventory in place.
            if (!world.spawnEntity(debris))
                continue;
            if (tile != null)
                world.removeTileEntity(pos);
            if (!world.setBlockToAir(pos)) {
                debris.setDead();
                if (tile != null)
                    world.setTileEntity(pos, tile);
                continue;
            }
            world.playEvent(2001, pos, Block.getStateId(state));
        }
    }

    static void removeRecoveryShielding(StfrReactor r, World world, EnumFacing side) {
        if (!r.failure.allowsPhysical(world, StfrFailureEffects.STRUCTURE))
            return;
        BlockPos origin = r.center.subtract(StfrStructureTemplate.CENTER);
        TileEntityStructureAnalyzer analyzer = StfrStructureValidator.matchingAnalyzer(world, r.center);
        for (BlockPos cursor : BlockPos.getAllInBox(BlockPos.ORIGIN, new BlockPos(StfrStructureTemplate.SIZE - 1,
                StfrStructureTemplate.SIZE - 1, StfrStructureTemplate.SIZE - 1))) {
            BlockPos local = cursor.toImmutable();
            if (side != null && StfrRadialSymmetry.sourceDirection(local) != side)
                continue;
            StfrStructureTemplate.Cell cell = StfrStructureTemplate.cellAt(local);
            StfrBlockRole role = analyzer == null
                    ? (cell == null ? StfrBlockRole.UNASSIGNED : cell.defaultRole)
                    : analyzer.getRole(local);
            if (role != StfrBlockRole.RADIATION_SHIELD && role != StfrBlockRole.OPTIONAL_EFFICIENCY)
                continue;
            BlockPos pos = origin.add(local);
            if (world.isBlockLoaded(pos)) {
                world.setBlockToAir(pos);
                r.hiddenRotors.remove(local.toLong());
            }
        }
    }

    static void ejectSelfDestructRotor(StfrReactor r, World world, EnumFacing face) {
        if (!r.failure.allowsPhysical(world, StfrFailureEffects.STRUCTURE))
            return;
        BlockPos origin = r.center.subtract(StfrStructureTemplate.CENTER);
        for (long key : r.rotorPositions) {
            BlockPos local = BlockPos.fromLong(key);
            if (StfrRadialSymmetry.sourceDirection(local) != face)
                continue;
            BlockPos pos = origin.add(local);
            if (!world.isBlockLoaded(pos))
                continue;
            TileEntity tile = world.getTileEntity(pos);
            IBlockState state = tile instanceof TileEntityRotorPlaceholder
                    ? ((TileEntityRotorPlaceholder) tile).original()
                    : world.getBlockState(pos);
            if (state == null || state.getBlock() == Blocks.AIR || state.getBlock().hasTileEntity(state))
                continue;
            EntityFallingBlock debris = new EntityFallingBlock(world, pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5,
                    state);
            debris.shouldDropItem = false;
            debris.fallTime = 1;
            debris.getEntityData().setUniqueId("stfrOwner", r.id);
            debris.motionX = face.getXOffset() * .8 + world.rand.nextGaussian() * .3;
            debris.motionY = face.getYOffset() * .8 + .3 + world.rand.nextDouble() * .4;
            debris.motionZ = face.getZOffset() * .8 + world.rand.nextGaussian() * .3;
            world.playEvent(2001, pos, Block.getStateId(state));
            world.setBlockToAir(pos);
            r.hiddenRotors.remove(key);
            world.spawnEntity(debris);
        }
    }
}
