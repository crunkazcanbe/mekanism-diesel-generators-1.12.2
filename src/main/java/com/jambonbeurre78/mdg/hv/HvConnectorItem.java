package com.jambonbeurre78.mdg.hv;

import com.jambonbeurre78.mdg.MDG;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemBlock;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * Pin insulator / insulator string / earth peak: places the connector block of that kind, along the player's facing.
 * Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public class HvConnectorItem extends ItemBlock {
    public final HvConnectorBlock.Kind kind;

    public HvConnectorItem(HvConnectorBlock block, String name, HvConnectorBlock.Kind kind) {
        super(block);
        this.kind = kind;
        setRegistryName(MDG.MODID, name);
        setTranslationKey(MDG.MODID + "." + name);
        setCreativeTab(com.jambonbeurre78.mdg.registry.ModTab.INSTANCE);
    }

    @Override
    public boolean placeBlockAt(ItemStack stack, EntityPlayer player, World world, BlockPos pos, EnumFacing side, float hx, float hy, float hz, IBlockState newState) {
        return super.placeBlockAt(stack, player, world, pos, side, hx, hy, hz, ((HvConnectorBlock) this.block).with(this.kind, player.getHorizontalFacing().getAxis()));
    }
}
