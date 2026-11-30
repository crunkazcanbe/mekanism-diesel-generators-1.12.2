package com.jambonbeurre78.mdg.machines;

import com.jambonbeurre78.mdg.Config;
import com.jambonbeurre78.mdg.MDG;
import com.jambonbeurre78.mdg.registry.ModTab;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyInteger;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.World;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;

import javax.annotation.Nullable;

/**
 * Load bank: a resistor block that burns FE to test an engine at 0 / 25 / 50 / 75 / 100 % (right-click up, sneak down).
 * Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public class BlockLoadBank extends Block {
    public static final PropertyInteger STEP = PropertyInteger.create("step", 0, 4);

    public BlockLoadBank() {
        super(Material.IRON);
        setRegistryName(MDG.MODID, "load_bank");
        setTranslationKey(MDG.MODID + ".load_bank");
        setHardness(3.5f);
        setResistance(6f);
        setSoundType(SoundType.METAL);
        setHarvestLevel("pickaxe", 1);
        setCreativeTab(ModTab.INSTANCE);
        setDefaultState(this.blockState.getBaseState().withProperty(STEP, 0));
    }

    public static int demand(IBlockState state) { return Config.LOAD_BANK_FE / 4 * state.getValue(STEP); }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, STEP); }

    @Override
    public IBlockState getStateFromMeta(int meta) { return getDefaultState().withProperty(STEP, Math.min(4, meta)); }

    @Override
    public int getMetaFromState(IBlockState state) { return state.getValue(STEP); }

    @Override
    public boolean hasTileEntity(IBlockState state) { return true; }

    @Override
    public TileEntity createTileEntity(World world, IBlockState state) { return new Tile(); }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
        if (!world.isRemote) {
            int step = player.isSneaking() ? (state.getValue(STEP) + 4) % 5 : (state.getValue(STEP) + 1) % 5;
            IBlockState ns = state.withProperty(STEP, step);
            world.setBlockState(pos, ns, 3);
            player.sendStatusMessage(new TextComponentTranslation("message.mekanismdieselgenerators.load_bank", step * 25, demand(ns)), true);
        }
        return true;
    }

    public static class Tile extends TileEntity implements ITickable {
        private int takenThisTick;

        public final IEnergyStorage energy = new IEnergyStorage() {
            @Override
            public int receiveEnergy(int max, boolean simulate) {
                int r = Math.min(max, Math.max(0, demand(world.getBlockState(pos)) - takenThisTick));
                if (!simulate) takenThisTick += r;
                return r;
            }

            @Override
            public int extractEnergy(int max, boolean simulate) { return 0; }

            @Override
            public int getEnergyStored() { return 0; }

            @Override
            public int getMaxEnergyStored() { return demand(world.getBlockState(pos)); }

            @Override
            public boolean canExtract() { return false; }

            @Override
            public boolean canReceive() { return true; }
        };

        @Override
        public void update() { takenThisTick = 0; }

        @Override
        public boolean hasCapability(Capability<?> cap, @Nullable EnumFacing side) { return cap == CapabilityEnergy.ENERGY || super.hasCapability(cap, side); }

        @Nullable
        @Override
        public <T> T getCapability(Capability<T> cap, @Nullable EnumFacing side) {
            return cap == CapabilityEnergy.ENERGY ? CapabilityEnergy.ENERGY.cast(energy) : super.getCapability(cap, side);
        }

        @Override
        public boolean shouldRefresh(World w, BlockPos p, IBlockState o, IBlockState n) { return o.getBlock() != n.getBlock(); }
    }
}
