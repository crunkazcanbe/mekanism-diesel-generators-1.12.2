package com.jambonbeurre78.mdg.compat.create;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.World;

/**
 * W22 three-phase motors (1 / 2 / 3: 16 384 / 32 768 / 65 536 SU) and the matching generators (Create, optional):
 * a motor turns FE into rotation on its facing shaft; a generator turns rotation into FE. Right-click: status.
 * Modified for the 1.12.2 port (single block; the original's body blocks are left out); based on Mekanism Diesel
 * Generators by JambonBeurre78 (Apache-2.0).
 */
public class SmallMotorBlock extends KineticBlock {
    public final int size;
    public final boolean generator;

    public SmallMotorBlock(String name, int size, boolean generator) {
        super(name, false, true);
        this.size = size;
        this.generator = generator;
    }

    @Override
    public TileEntity createTileEntity(World world, IBlockState state) { return generator ? new SmallGeneratorTile() : new SmallMotorTile(); }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
        if (world.isRemote) return true;
        TileEntity te = world.getTileEntity(pos);
        if (te instanceof SmallMotorTile) player.sendStatusMessage(new TextComponentString(((SmallMotorTile) te).status()), true);
        if (te instanceof SmallGeneratorTile) player.sendStatusMessage(new TextComponentString(((SmallGeneratorTile) te).status()), true);
        return true;
    }
}
