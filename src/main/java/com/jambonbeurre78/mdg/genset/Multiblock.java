package com.jambonbeurre78.mdg.genset;

import com.jambonbeurre78.mdg.registry.ModBlocks;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.SoundEvents;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.Rotation;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;

import javax.annotation.Nullable;

/**
 * Forming and taking apart: match a machine's construction-block pattern in any of the four facings, swap every cell
 * for its formed part, and put the construction blocks back when one part is broken.
 * Modified for the 1.12.2 port: the cell index goes into each part's tile (TileFormedPart) instead of the block state.
 * Based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public final class Multiblock {
    /** biggest first, so a larger machine wins when a smaller one's pattern also fits inside it */
    private static final MachineType[] ORDER = {
            MachineType.MARINE6, MachineType.TURBINE, MachineType.MOTOR, MachineType.MOTOR_M, MachineType.TDI, MachineType.GENSET,
            MachineType.GENSET12, MachineType.PETROL8, MachineType.GENSET8, MachineType.GENSET6, MachineType.HELI,
            MachineType.COOLTOWER, MachineType.DIGESTER
    };
    private static final EnumFacing[] FACINGS = {EnumFacing.NORTH, EnumFacing.EAST, EnumFacing.SOUTH, EnumFacing.WEST};
    private static boolean busy;

    private Multiblock() {}

    public static boolean isBusy() { return busy; }

    public static Rotation rotation(EnumFacing facing) {
        switch (facing) {
            case EAST: return Rotation.CLOCKWISE_90;
            case SOUTH: return Rotation.CLOCKWISE_180;
            case WEST: return Rotation.COUNTERCLOCKWISE_90;
            default: return Rotation.NONE;
        }
    }

    public static BlockPos toWorld(BlockPos origin, EnumFacing facing, BlockPos local) {
        return origin.add(local.rotate(rotation(facing)));
    }

    public static EnumFacing toWorld(EnumFacing facing, EnumFacing localDir) {
        return rotation(facing).rotate(localDir);
    }

    public static BlockPos origin(BlockPos partPos, EnumFacing facing, BlockPos local) {
        return partPos.subtract(local.rotate(rotation(facing)));
    }

    public static boolean tryForm(World world, BlockPos clicked, @Nullable EntityPlayer player) {
        Block clickedBlock = world.getBlockState(clicked).getBlock();
        if (!(clickedBlock instanceof ConstructionBlock)) return false;
        char symbol = ((ConstructionBlock) clickedBlock).symbol;
        for (MachineType type : ORDER) {
            if (!type.formable()) continue;                      // the drive-end machines need Create (not on 1.12)
            MachineData data = MachineData.get(type);
            for (EnumFacing facing : FACINGS) {
                for (MachineData.Cell anchor : data.cells) {
                    if (anchor.symbol != symbol) continue;
                    BlockPos origin = origin(clicked, facing, anchor.local);
                    if (matches(world, data, origin, facing)) {
                        form(world, data, origin, facing);
                        if (player != null) player.sendStatusMessage(formedMessage(type), true);
                        return true;
                    }
                }
            }
        }
        if (player != null) player.sendStatusMessage(new TextComponentTranslation("message.mekanismdieselgenerators.incomplete"), true);
        return false;
    }

    public static boolean formAt(World world, MachineType type, BlockPos origin, EnumFacing facing, @Nullable EntityPlayer player) {
        if (!type.formable()) return false;
        MachineData data = MachineData.get(type);
        if (!matches(world, data, origin, facing)) return false;
        form(world, data, origin, facing);
        if (player != null) player.sendStatusMessage(formedMessage(type), true);
        return true;
    }

    private static TextComponentTranslation formedMessage(MachineType type) {
        return new TextComponentTranslation("message.mekanismdieselgenerators.formed",
                new TextComponentTranslation("machine.mekanismdieselgenerators." + type.id()));
    }

    private static boolean matches(World world, MachineData data, BlockPos origin, EnumFacing facing) {
        for (MachineData.Cell c : data.cells) {
            BlockPos p = toWorld(origin, facing, c.local);
            if (!world.isBlockLoaded(p)) return false;
            if (c.airCell()) {
                if (!world.isAirBlock(p)) return false;
            } else {
                Block b = world.getBlockState(p).getBlock();
                if (!(b instanceof ConstructionBlock) || ((ConstructionBlock) b).symbol != c.symbol) return false;
            }
        }
        return true;
    }

    private static void form(World world, MachineData data, BlockPos origin, EnumFacing facing) {
        busy = true;
        try {
            for (MachineData.Cell c : data.cells) {
                FormedPartBlock part = ModBlocks.part(data.type, c.module);
                IBlockState st = part.getDefaultState().withProperty(FormedPartBlock.FACING, facing);
                TileFormedPart.PENDING.set(c.index);
                try {
                    world.setBlockState(toWorld(origin, facing, c.local), st, 3);
                } finally {
                    TileFormedPart.PENDING.remove();
                }
            }
        } finally {
            busy = false;
        }
        if (world instanceof WorldServer) {
            WorldServer ws = (WorldServer) world;
            BlockPos center = toWorld(origin, facing, new BlockPos(data.cx, data.cy, data.cz));
            for (MachineData.Cell c : data.cells) {
                if (ws.rand.nextInt(4) != 0) continue;
                BlockPos p = toWorld(origin, facing, c.local);
                ws.spawnParticle(EnumParticleTypes.VILLAGER_HAPPY, p.getX() + 0.5, p.getY() + 1.0, p.getZ() + 0.5, 1, 0.3, 0.2, 0.3, 0.01);
            }
            ws.playSound(null, center, SoundEvents.BLOCK_ANVIL_USE, SoundCategory.BLOCKS, 1f, 0.8f);
            ws.playSound(null, center, SoundEvents.BLOCK_PISTON_EXTEND, SoundCategory.BLOCKS, 1f, 1f);
        }
    }

    /** a formed part at removedPos (cell index, facing) was broken: put every other cell back to its construction block */
    public static void disassemble(World world, BlockPos removedPos, FormedPartBlock block, EnumFacing facing, int cellIndex) {
        if (busy || world.isRemote) return;
        MachineData data = MachineData.get(block.type);
        MachineData.Cell removed = data.cell(block.module.name(), cellIndex);
        if (removed == null) return;
        BlockPos origin = origin(removedPos, facing, removed.local);
        BlockPos ctrl = toWorld(origin, facing, data.controller);
        net.minecraft.tileentity.TileEntity cte = world.getTileEntity(ctrl);
        if (cte instanceof TileProcessController) {        // the digester's feed comes out
            net.minecraft.item.ItemStack feed = ((TileProcessController) cte).takeFeed();
            if (!feed.isEmpty()) net.minecraft.inventory.InventoryHelper.spawnItemStack(world, ctrl.getX() + 0.5, ctrl.getY() + 0.5, ctrl.getZ() + 0.5, feed);
        }
        busy = true;
        try {
            for (MachineData.Cell c : data.cells) {
                BlockPos p = toWorld(origin, facing, c.local);
                if (p.equals(removedPos) || !world.isBlockLoaded(p)) continue;
                IBlockState s = world.getBlockState(p);
                if (!(s.getBlock() instanceof FormedPartBlock)) continue;
                FormedPartBlock fp = (FormedPartBlock) s.getBlock();
                if (fp.type != data.type || !fp.module.name().equals(c.module) || s.getValue(FormedPartBlock.FACING) != facing
                        || FormedPartBlock.cellIndex(world, p) != c.index) continue;
                world.setBlockState(p, c.airCell() ? Blocks.AIR.getDefaultState() : ModBlocks.construction(c.symbol).getDefaultState(), 3);
            }
        } finally {
            busy = false;
        }
    }
}
