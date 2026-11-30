package com.jambonbeurre78.mdg.machines;

import com.jambonbeurre78.mdg.Config;
import com.jambonbeurre78.mdg.compat.MekanismHeat;
import com.jambonbeurre78.mdg.registry.ModFluids;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Heat exchanger: water (left side) through a body that trades heat with Mekanism (top / bottom: heat pipes, boilers,
 * resistive heaters); it leaves on the right side hot (60 C or more) or as water. Hot engine water in = Mekanism heat out.
 * Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public class TileHeatExchanger extends TileMachine {
    public static final double AMBIENT = 300, WATER_IN = 293, HOT_WATER = 353, HOT_LIMIT = 333, CAPACITY = 1000;
    private final FluidTank in = new FluidTank(4000) {
        @Override
        public boolean canFillFluidType(FluidStack s) { return s != null && ModFluids.isWater(s.getFluid()); }
    };
    private final FluidTank out = new FluidTank(4000);
    private final IFluidHandler inPort = oneWay(in, true, false), outPort = oneWay(out, false, true);
    private double temperature = AMBIENT, mekHeat, mekHeatAcc;
    private int flowNow;

    public double temperature() { return temperature; }

    public double heatCapacity() { return CAPACITY; }

    public void addHeat(double heat) {
        temperature += heat / CAPACITY;
        mekHeatAcc += heat;
        markDirty();
    }

    @Nullable
    private Object handler(Capability<?> cap, @Nullable EnumFacing side) {
        if (world == null) return null;
        if (cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY && side != null) return side == side(EnumFacing.WEST) ? inPort : side == side(EnumFacing.EAST) ? outPort : null;
        if (MekanismHeat.isHeat(cap)) return MekanismHeat.handler(this, side);
        return null;
    }

    @Override
    public boolean hasCapability(Capability<?> cap, @Nullable EnumFacing side) { return handler(cap, side) != null || super.hasCapability(cap, side); }

    @SuppressWarnings("unchecked")
    @Nullable
    @Override
    public <T> T getCapability(Capability<T> cap, @Nullable EnumFacing side) {
        Object h = handler(cap, side);
        return h != null ? (T) h : super.getCapability(cap, side);
    }

    @Override
    protected void tickServer() {
        mekHeat = mekHeatAcc;
        mekHeatAcc = 0;
        int n = Math.min(Config.EXCHANGER_FLOW, Math.min(in.getFluidAmount(), out.getCapacity() - out.getFluidAmount()));
        flowNow = n;
        if (n > 0) {
            boolean hotIn = in.getFluid().getFluid() == ModFluids.HOT_WATER;
            double tin = hotIn ? HOT_WATER : WATER_IN;
            double m = n * Config.EXCHANGER_HEAT_PER_MB;
            temperature = (CAPACITY * temperature + m * tin) / (CAPACITY + m);
            in.drain(n, true);
            out.fill(new FluidStack(temperature >= HOT_LIMIT ? ModFluids.HOT_WATER : FluidRegistry.WATER, n), true);
            markDirty();
        }
        temperature += (AMBIENT - temperature) * 5.0E-4;
        pushFluid(out, side(EnumFacing.EAST), 1000);
    }

    @Override
    public boolean active() { return flowNow > 0; }

    @Override
    public List<ITextComponent> statusLines() {
        return Collections.singletonList(new TextComponentTranslation("status.mekanismdieselgenerators.exchanger",
                String.format(Locale.ROOT, "%.0f", temperature - 273.15), flowNow, String.format(Locale.ROOT, "%.1f", mekHeat)));
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setTag("In", in.writeToNBT(new NBTTagCompound()));
        tag.setTag("Out", out.writeToNBT(new NBTTagCompound()));
        tag.setDouble("Temperature", temperature);
        tag.setInteger("Flow", flowNow);
        return tag;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        in.readFromNBT(tag.getCompoundTag("In"));
        out.readFromNBT(tag.getCompoundTag("Out"));
        temperature = tag.hasKey("Temperature") ? tag.getDouble("Temperature") : AMBIENT;
        flowNow = tag.getInteger("Flow");
    }
}
