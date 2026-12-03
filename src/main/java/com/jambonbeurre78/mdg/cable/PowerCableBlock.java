package com.jambonbeurre78.mdg.cable;

import com.jambonbeurre78.mdg.pipe.ConnectorBlock;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.world.World;
import net.minecraftforge.energy.CapabilityEnergy;

import javax.annotation.Nullable;
import java.util.List;

/**
 * GregTech-style power cables (upstream 1.5.0): tin / copper / gold / aluminium / platinum = 32 / 128 / 512 / 2048 / 8192 V
 * (LV..IV), 1x..16x = 1..16 A; a cable carries V x A x 4 FE/t and a network is limited by its thinnest section.
 * Modified for the 1.12.2 port: FE only (the original's GregTech CEu EU output is 1.20+; GTCE on 1.12 is not wired).
 * Based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public class PowerCableBlock extends ConnectorBlock {
    public static final int FE_PER_EU = 4;
    public final int voltage, amps;

    public PowerCableBlock(String name, int voltage, int amps, int px) {
        super(name, px, Material.CLOTH, SoundType.CLOTH);
        this.voltage = voltage;
        this.amps = amps;
        setHardness(1f);
    }

    public int fePerTick() { return (int) Math.min(Integer.MAX_VALUE, (long) voltage * amps * FE_PER_EU); }

    public String tier() {
        switch (voltage) {
            case 8: return "ULV";
            case 32: return "LV";
            case 128: return "MV";
            case 512: return "HV";
            case 2048: return "EV";
            case 8192: return "IV";
            default: return voltage + " V";
        }
    }

    @Override
    protected String linkName() { return "cable"; }

    @Override
    protected boolean sameKind(Block b) { return b instanceof PowerCableBlock; }

    @Override
    protected boolean port(World world, BlockPos n, EnumFacing towardUs) { return powered(world, n, towardUs); }

    static boolean powered(World world, BlockPos n, EnumFacing towardUs) {
        if (!world.isBlockLoaded(n) || world.getBlockState(n).getBlock() instanceof PowerCableBlock) return false;
        return com.jambonbeurre78.mdg.compat.gt.GtEnergy.anyTarget(world, n, towardUs);
    }

    @Override
    protected void invalidate(World world) { PowerCableNetwork.invalidate(world); }

    @Override
    protected ITextComponent status(World world, BlockPos pos) { return PowerCableNetwork.status(world, pos); }

    @Override
    public TileEntity createTileEntity(World world, IBlockState state) { return new PowerCableTile(); }

    @Override
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
        tooltip.add(net.minecraft.util.text.TextFormatting.GRAY + String.format(java.util.Locale.ROOT, "%s %d V x %d A = %,d FE/t", tier(), voltage, amps, fePerTick()));
    }
}
