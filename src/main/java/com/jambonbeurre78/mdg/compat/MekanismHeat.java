package com.jambonbeurre78.mdg.compat;

import com.jambonbeurre78.mdg.machines.TileHeatExchanger;
import net.minecraft.util.EnumFacing;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fml.common.Loader;

import javax.annotation.Nullable;

/**
 * The heat exchanger's link to Mekanism heat (its top and bottom), only when Mekanism (CE) is installed.
 * Modified for the 1.12.2 port: Mekanism CE's HEAT_HANDLER_CAPABILITY; based on Mekanism Diesel Generators by
 * JambonBeurre78 (Apache-2.0).
 */
public final class MekanismHeat {
    private static final boolean LOADED = Loader.isModLoaded("mekanism");

    private MekanismHeat() {}

    public static boolean isHeat(Capability<?> cap) { return LOADED && Impl.isHeat(cap); }

    @Nullable
    public static Object handler(TileHeatExchanger be, @Nullable EnumFacing side) {
        return side != null && side.getAxis() != EnumFacing.Axis.Y ? null : Impl.adapter(be);
    }

    /** touches Mekanism classes: only loaded when Mekanism is there */
    private static final class Impl {
        static boolean isHeat(Capability<?> cap) {
            return cap != null && cap == mekanism.common.capabilities.Capabilities.HEAT_HANDLER_CAPABILITY;
        }

        static Object adapter(TileHeatExchanger be) {
            return new mekanism.api.heat.IHeatHandler() {
                @Override
                public int getHeatCapacitorCount() { return 1; }

                @Override
                public double getTemperature(int c) { return be.temperature(); }

                @Override
                public double getInverseConduction(int c) { return 1.0; }

                @Override
                public double getHeatCapacity(int c) { return be.heatCapacity(); }

                @Override
                public void handleHeat(int c, double transfer) { be.addHeat(transfer); }
            };
        }
    }
}
