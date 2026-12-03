package com.jambonbeurre78.mdg.skin;

import com.jambonbeurre78.mdg.MDG;
import com.jambonbeurre78.mdg.genset.WrenchHandler;
import com.jambonbeurre78.mdg.registry.ModTab;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyInteger;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * Industrial casing (upstream 1.5.0): a plain building block in 7 paints (grey, green, blue, raw, energy, induction,
 * hazard); a wrench repaints it. Modified for the 1.12.2 port (paint = metadata); based on Mekanism Diesel Generators
 * by JambonBeurre78 (Apache-2.0).
 */
public class IndustrialCasingBlock extends Block {
    public static final PropertyInteger SKIN = PropertyInteger.create("skin", 0, 6);

    public IndustrialCasingBlock() {
        super(Material.IRON);
        setRegistryName(MDG.MODID, "industrial_casing");
        setTranslationKey(MDG.MODID + ".industrial_casing");
        setHardness(4f);
        setResistance(8f);
        setSoundType(SoundType.METAL);
        setHarvestLevel("pickaxe", 1);
        setCreativeTab(ModTab.INSTANCE);
    }

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, SKIN); }

    @Override
    public IBlockState getStateFromMeta(int meta) { return getDefaultState().withProperty(SKIN, Math.min(6, meta)); }

    @Override
    public int getMetaFromState(IBlockState s) { return s.getValue(SKIN); }

    @Override
    public int damageDropped(IBlockState s) { return 0; }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing face, float hx, float hy, float hz) {
        if (!WrenchHandler.isWrench(player.getHeldItem(hand))) return false;
        if (!world.isRemote) {
            world.setBlockState(pos, state.withProperty(SKIN, (state.getValue(SKIN) + 1) % 7), 3);
            world.playSound(null, pos, SoundEvents.BLOCK_ANVIL_LAND, SoundCategory.BLOCKS, 0.3f, 1.8f);
        }
        return true;
    }
}
