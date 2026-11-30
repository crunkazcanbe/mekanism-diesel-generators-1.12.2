package com.jambonbeurre78.mdg.compat;

import com.jambonbeurre78.mdg.MDG;
import com.jambonbeurre78.mdg.genset.*;
import mcjty.theoneprobe.api.*;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidStack;

import java.util.Locale;
import java.util.function.Function;

/**
 * The One Probe: looking at a genset shows its state and power, the problem if any, fuel, and water (or exhaust gas)
 * temperature; a digester / packaged tower shows its status line.
 * Modified for the 1.12.2 port: TOP instead of Jade (text translated on the server, TOP CE takes plain strings);
 * based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
@SuppressWarnings("deprecation")
public final class TopCompat implements Function<ITheOneProbe, Void> {
    @Override
    public Void apply(ITheOneProbe top) {
        top.registerProvider(new IProbeInfoProvider() {
            @Override
            public String getID() { return MDG.MODID + ":machine"; }

            @Override
            public void addProbeInfo(ProbeMode mode, IProbeInfo info, EntityPlayer player, World world, IBlockState state, IProbeHitData data) {
                if (state.getBlock() instanceof FormedPartBlock) describe(info, world, data.getPos(), state, (FormedPartBlock) state.getBlock());
            }
        });
        return null;
    }

    private static String tr(String key, Object... args) { return net.minecraft.util.text.translation.I18n.translateToLocalFormatted(key, args); }

    private static String fmt(double v) { return String.format(Locale.ROOT, "%,.0f", v).replace(',', ' '); }

    private static void describe(IProbeInfo info, World world, BlockPos pos, IBlockState state, FormedPartBlock part) {
        BlockPos cp = part.controllerPos(world, pos, state);
        TileEntity te = cp == null ? null : world.getTileEntity(cp);
        if (te instanceof TileProcessController) {
            for (ITextComponent line : ((TileProcessController) te).statusLines()) info.text(line.getUnformattedText().isEmpty() ? line.getFormattedText() : tr(keyOf(line), argsOf(line)));
            return;
        }
        if (!(te instanceof TileGensetController)) return;
        TileGensetController be = (TileGensetController) te;
        String k = "jade.mekanismdieselgenerators.";
        TileGensetController.EngineState st = be.engineState();
        String stateName = tr("status.mekanismdieselgenerators.state." + st.name().toLowerCase(Locale.ROOT));
        boolean running = st == TileGensetController.EngineState.IDLE || st == TileGensetController.EngineState.RUNNING;
        info.text(running ? tr(k + "state_power", stateName, fmt(be.kw())) : tr(k + "state", stateName));
        String issue = be.issue();
        if (issue != null) {
            boolean soft = issue.equals("low_oil") || issue.startsWith("no_load") || issue.equals("no_shaft_load");
            info.text((soft ? TextFormatting.GOLD : TextFormatting.RED) + tr("issue.mekanismdieselgenerators." + issue));
        }
        FluidStack fuel = be.fuelTank().getFluid();
        info.text(tr(k + "fuel", fuel == null || fuel.amount <= 0 ? tr(k + "empty") : fuel.getLocalizedName(), fmt(be.fuelTank().getFluidAmount()), fmt(be.fuelTank().getCapacity())));
        FluidStack heavy = be.heavyTank().getFluid();
        if (heavy != null && heavy.amount > 0) info.text(tr(k + "heavy", heavy.getLocalizedName(), fmt(heavy.amount)));
        double t = Double.isNaN(be.temperature()) ? 20 : be.temperature();
        if (be.type().isTurbine()) info.text(tr(k + "egt", fmt(t)));
        else info.text(tr(k + "water", fmt(t), fmt(be.coldTank().getFluidAmount()), fmt(be.hotTank().getFluidAmount())));
    }

    private static String keyOf(ITextComponent c) {
        return c instanceof net.minecraft.util.text.TextComponentTranslation ? ((net.minecraft.util.text.TextComponentTranslation) c).getKey() : c.getUnformattedText();
    }

    private static Object[] argsOf(ITextComponent c) {
        return c instanceof net.minecraft.util.text.TextComponentTranslation ? ((net.minecraft.util.text.TextComponentTranslation) c).getFormatArgs() : new Object[0];
    }
}
