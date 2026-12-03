package com.jambonbeurre78.mdg.deco;

import com.jambonbeurre78.mdg.MDG;
import com.jambonbeurre78.mdg.registry.ModTab;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.IBlockState;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import java.util.Random;

/**
 * Flare tip: the burner on the end of the offshore platform's flare boom. Always shows its pilot flame; the platform's
 * KO drum lights the full flare here ({@link #burn}) while it burns gas.
 * New in the 1.12.2 port (upstream's template ends the boom in a bare stack); based on Mekanism Diesel Generators by
 * JambonBeurre78 (Apache-2.0).
 */
public class FlareTipBlock extends Block {
    private static final AxisAlignedBB BOX = new AxisAlignedBB(2 / 16d, 0, 2 / 16d, 14 / 16d, 15 / 16d, 14 / 16d);

    public FlareTipBlock() {
        super(Material.IRON);
        setRegistryName(MDG.MODID, "flare_tip");
        setTranslationKey(MDG.MODID + ".flare_tip");
        setHardness(5f);
        setResistance(6f);
        setSoundType(SoundType.METAL);
        setLightLevel(0.6f);
        setCreativeTab(ModTab.INSTANCE);
    }

    /** the full flare: flame and smoke over the tip, k = 0..1 of the flare's rate; seen from 256 blocks (the boom is high) */
    public static void burn(WorldServer ws, BlockPos tip, double k) {
        double x = tip.getX() + 0.5, y = tip.getY() + 1.1, z = tip.getZ() + 0.5;
        ws.spawnParticle(EnumParticleTypes.FLAME, true, x, y, z, 4 + (int) (14 * k), 0.2, 0.5, 0.2, 0.03);
        ws.spawnParticle(EnumParticleTypes.LAVA, true, x, y, z, 1, 0.1, 0.1, 0.1, 0);
        ws.spawnParticle(EnumParticleTypes.SMOKE_LARGE, true, x, y + 1.2, z, 2 + (int) (4 * k), 0.3, 0.4, 0.3, 0.02);
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void randomDisplayTick(IBlockState state, World world, BlockPos pos, Random rand) {
        double x = pos.getX() + 0.5, y = pos.getY() + 0.95, z = pos.getZ() + 0.5;      // pilot flame
        world.spawnParticle(EnumParticleTypes.FLAME, x + (rand.nextDouble() - 0.5) * 0.2, y, z + (rand.nextDouble() - 0.5) * 0.2, 0, 0.02, 0);
        if (rand.nextInt(3) == 0) world.spawnParticle(EnumParticleTypes.SMOKE_NORMAL, x, y + 0.3, z, 0, 0.03, 0);
    }

    @Override
    public AxisAlignedBB getBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) { return BOX; }

    @Override
    public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    public boolean isFullCube(IBlockState state) { return false; }

    @Override
    public BlockFaceShape getBlockFaceShape(IBlockAccess world, IBlockState state, BlockPos pos, EnumFacing face) {
        return face == EnumFacing.DOWN ? BlockFaceShape.SOLID : BlockFaceShape.UNDEFINED;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public BlockRenderLayer getRenderLayer() { return BlockRenderLayer.CUTOUT; }
}
