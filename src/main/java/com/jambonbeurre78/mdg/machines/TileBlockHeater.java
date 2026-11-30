package com.jambonbeurre78.mdg.machines;

import com.jambonbeurre78.mdg.Config;
import com.jambonbeurre78.mdg.registry.ModFluids;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.List;

/**
 * Block heater: FE (back) heats cold water (left side) into hot water (right side), to keep an engine warm or feed a
 * heat exchanger. Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public class TileBlockHeater extends TileMachine {
    private final Battery energy = new Battery(10000);
    private final FluidTank cold = new FluidTank(4000) {
        @Override
        public boolean canFillFluidType(FluidStack s) { return s != null && s.getFluid() == FluidRegistry.WATER; }
    };
    private final FluidTank hot = new FluidTank(4000) {
        @Override
        public boolean canFillFluidType(FluidStack s) { return s != null && s.getFluid() == ModFluids.HOT_WATER; }
    };
    private final IFluidHandler coldIn = oneWay(cold, true, false), hotOut = oneWay(hot, false, true);
    private boolean heating;

    @Nullable
    private Object handler(Capability<?> cap, @Nullable EnumFacing side) {
        if (side == null || world == null) return null;
        if (cap == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY) return side == side(EnumFacing.WEST) ? coldIn : side == side(EnumFacing.EAST) ? hotOut : null;
        if (cap == CapabilityEnergy.ENERGY) return side == side(EnumFacing.SOUTH) ? energy : null;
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
        int fe = Config.HEATER_FE;
        int n = Math.min(Config.HEATER_FLOW, Math.min(cold.getFluidAmount(), hot.getCapacity() - hot.getFluidAmount()));
        heating = n > 0 && energy.getEnergyStored() >= fe;
        if (heating) {
            energy.use(fe);
            cold.drain(n, true);
            hot.fill(new FluidStack(ModFluids.HOT_WATER, n), true);
            markDirty();
        }
        pushFluid(hot, side(EnumFacing.EAST), 1000);
    }

    @Override
    public boolean active() { return heating; }

    public FluidTank hotTank() { return hot; }

    @Override
    public List<ITextComponent> statusLines() {
        return Collections.singletonList(new TextComponentTranslation("status.mekanismdieselgenerators.heater",
                new TextComponentTranslation(heating ? "status.mekanismdieselgenerators.on" : "status.mekanismdieselgenerators.off"),
                cold.getFluidAmount(), hot.getFluidAmount(), energy.getEnergyStored()));
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setInteger("Energy", energy.getEnergyStored());
        tag.setTag("Cold", cold.writeToNBT(new NBTTagCompound()));
        tag.setTag("Hot", hot.writeToNBT(new NBTTagCompound()));
        tag.setBoolean("Heating", heating);
        return tag;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        energy.set(tag.getInteger("Energy"));
        cold.readFromNBT(tag.getCompoundTag("Cold"));
        hot.readFromNBT(tag.getCompoundTag("Hot"));
        heating = tag.getBoolean("Heating");
    }
}
