package com.jambonbeurre78.mdg.compat.create;

import com.jambonbeurre78.mdg.genset.*;
import com.jambonbeurre78.mdg.registry.ModBlocks;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

import javax.annotation.Nullable;
import java.util.Random;

/**
 * The drive-end cell ('K') of a shaft-driven process unit when Create is loaded: a kinetic block whose shaft comes out
 * on the unit's drive side; it reports the shaft speed to the unit (TileRefineryUnit.shaftReport) and loads the shaft
 * with the unit's SU per rpm. Breaking it takes the machine apart like any part.
 * New in the 1.12.2 port (upstream ShaftInputBlock); based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public class DriveEndBlock extends KineticBlock {
    public final MachineType type;

    public DriveEndBlock(MachineType type) {
        super(type.id() + "_drive_end", true, false);
        this.type = type;
    }

    @Override
    public IBlockState getStateFromMeta(int meta) { return getDefaultState().withProperty(FACING, EnumFacing.byHorizontalIndex(meta & 3)); }

    @Override
    public int getMetaFromState(IBlockState s) { return Math.max(0, s.getValue(FACING).getHorizontalIndex()); }      // up / down never used

    /** FACING holds the machine facing; the shaft leaves on the unit's drive side, turned with the machine */
    @Override
    public EnumFacing shaftSide(IBlockState state) { return Multiblock.toWorld(state.getValue(FACING), this.type.driveSide()); }

    @Override
    public TileEntity createTileEntity(World world, IBlockState state) { return this.type.shaftOutput() ? new EngineDriveTile() : this.type.isMotor() ? new MotorDriveTile() : new DriveEndTile(); }

    @Override
    public Item getItemDropped(IBlockState state, Random rand, int fortune) { return Item.getItemFromBlock(ModBlocks.construction('K')); }

    /** the K cell this block stands for (local), found from the machine data */
    @Nullable
    public MachineData.Cell cell(World world, BlockPos pos, IBlockState state) {
        EnumFacing f = state.getValue(FACING);
        MachineData data = MachineData.get(this.type);
        for (MachineData.Cell c : data.cells) {
            if (c.symbol != 'K') continue;
            BlockPos ctrl = Multiblock.toWorld(Multiblock.origin(pos, f, c.local), f, data.controller);
            TileEntity te = world.getTileEntity(ctrl);
            if (te instanceof TileFormedPart) return c;
        }
        return null;
    }

    @Override
    public void breakBlock(World world, BlockPos pos, IBlockState state) {
        MachineData.Cell c = cell(world, pos, state);
        super.breakBlock(world, pos, state);
        if (c != null && !world.isRemote) Multiblock.disassembleAround(world, pos, this.type, state.getValue(FACING), c);
    }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
        MachineData.Cell c = cell(world, pos, state);
        if (c == null) return false;
        EnumFacing f = state.getValue(FACING);
        BlockPos ctrl = Multiblock.toWorld(Multiblock.origin(pos, f, c.local), f, MachineData.get(this.type).controller);
        IBlockState cs = world.getBlockState(ctrl);
        return cs.getBlock().onBlockActivated(world, ctrl, cs, player, hand, side, hx, hy, hz);
    }
}
