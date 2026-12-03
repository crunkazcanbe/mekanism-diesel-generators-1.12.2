package com.jambonbeurre78.mdg.hv;

import com.jambonbeurre78.mdg.Config;
import com.jambonbeurre78.mdg.MDG;
import com.jambonbeurre78.mdg.registry.ModTab;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.util.List;

/**
 * The terminal block of a step-up / step-down transformer yard: FE in (step up) or out (step down) on any side, the
 * yard's bushings join it to the HV lines. Right-click: status; sneak: re-find the bushings.
 * Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public class HvTransformerBlock extends Block {
    public final boolean stepUp, large;

    public HvTransformerBlock(String name, boolean stepUp, boolean large) {
        super(Material.IRON);
        this.stepUp = stepUp;
        this.large = large;
        setRegistryName(MDG.MODID, name);
        setTranslationKey(MDG.MODID + "." + name);
        setHardness(3f);
        setResistance(6f);
        setSoundType(SoundType.METAL);
        setHarvestLevel("pickaxe", 1);
        setCreativeTab(ModTab.INSTANCE);
    }

    @Override
    public boolean hasTileEntity(IBlockState state) { return true; }

    @Override
    public TileEntity createTileEntity(World world, IBlockState state) { return new HvTransformerTile(); }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
        if (world.isRemote) return true;
        TileEntity te = world.getTileEntity(pos);
        if (te instanceof HvTransformerTile) player.sendStatusMessage(player.isSneaking() ? ((HvTransformerTile) te).rescan() : ((HvTransformerTile) te).status(), true);
        return true;
    }

    @SideOnly(Side.CLIENT)
    @Override
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tip, ITooltipFlag flag) {
        tip.add(TextFormatting.GRAY + I18n.format("tooltip.mekanismdieselgenerators.hv_transformer." + (stepUp ? "up" : "down")));
        tip.add(TextFormatting.GRAY + I18n.format("tooltip.mekanismdieselgenerators.hv_transformer.rating", String.format("%,d", large ? Config.HV_LARGE_RATING : Config.HV_SMALL_RATING)));
    }
}
