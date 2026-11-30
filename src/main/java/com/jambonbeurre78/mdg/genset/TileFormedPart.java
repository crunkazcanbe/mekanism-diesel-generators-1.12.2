package com.jambonbeurre78.mdg.genset;

import net.minecraft.block.state.IBlockState;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import javax.annotation.Nullable;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;

/**
 * Remembers which cell of its machine a formed part is. 1.20 keeps that in the block state (cell=0..N); 1.12 has only
 * 16 metadata values, which hold the facing, so the cell index lives here and the block reads it in getActualState.
 * The controller and port tiles extend this one.
 * Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
@net.minecraftforge.fml.common.Optional.Interface(iface = "li.cil.oc.api.network.SimpleComponent", modid = "opencomputers")
public class TileFormedPart extends TileEntity implements li.cil.oc.api.network.SimpleComponent {
    /** the cell being formed: set by Multiblock around setBlockState so the tile is born with the right index */
    public static final ThreadLocal<Integer> PENDING = new ThreadLocal<>();
    private int cell;

    public TileFormedPart() {
        Integer p = PENDING.get();
        this.cell = p == null ? 0 : p;
    }

    public int cell() { return this.cell; }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        this.cell = tag.getInteger("cell");
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setInteger("cell", this.cell);
        return tag;
    }

    @Override
    public NBTTagCompound getUpdateTag() { return writeToNBT(new NBTTagCompound()); }

    @Override
    public SPacketUpdateTileEntity getUpdatePacket() { return new SPacketUpdateTileEntity(this.pos, 0, getUpdateTag()); }

    @Override
    public void onDataPacket(NetworkManager net, SPacketUpdateTileEntity pkt) {
        handleUpdateTag(pkt.getNbtCompound());
    }

    @Override
    public void handleUpdateTag(NBTTagCompound tag) {
        // the client made a plain part when the block appeared (it doesn't know the cell yet): become the controller
        ResourceLocation mine = TileEntity.getKey(getClass());
        if (this.world != null && tag.hasKey("id") && mine != null && !mine.toString().equals(tag.getString("id"))) {
            TileEntity te = TileEntity.create(this.world, tag);
            if (te != null) {
                this.world.setTileEntity(this.pos, te);
                this.world.markBlockRangeForRenderUpdate(this.pos, this.pos);
                return;
            }
        }
        int old = this.cell;
        readFromNBT(tag);
        if (old != this.cell && this.world != null) this.world.markBlockRangeForRenderUpdate(this.pos, this.pos);
    }

    // ---- ports: a port cell hands out the controller's energy / fluid handler on its outer face

    /** the controller tile of this port cell, if the side is the port's outer face; kindOut gets the port kind */
    @Nullable
    private TileEntity portController(@Nullable EnumFacing side, MachineData.PortKind[] kindOut) {
        if (side == null || this.world == null) return null;
        IBlockState s = this.world.getBlockState(this.pos);
        if (!(s.getBlock() instanceof FormedPartBlock)) return null;
        FormedPartBlock b = (FormedPartBlock) s.getBlock();
        MachineData data = MachineData.get(b.type);
        MachineData.Cell c = data.cell(b.module.name(), this.cell);
        MachineData.Port p = c == null ? null : data.portAt(c.local);
        if (p == null) return null;
        EnumFacing facing = s.getValue(FormedPartBlock.FACING);
        if (Multiblock.toWorld(facing, p.face) != side) return null;
        BlockPos ctrl = Multiblock.toWorld(Multiblock.origin(this.pos, facing, c.local), facing, data.controller);
        if (!this.world.isBlockLoaded(ctrl)) return null;
        kindOut[0] = p.kind;
        return this.world.getTileEntity(ctrl);
    }

    @Nullable
    private Object portHandler(Capability<?> cap, @Nullable EnumFacing side) {
        if (cap != CapabilityEnergy.ENERGY && cap != CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY
                && cap != net.minecraftforge.items.CapabilityItemHandler.ITEM_HANDLER_CAPABILITY) return null;
        MachineData.PortKind[] kind = new MachineData.PortKind[1];
        TileEntity te = portController(side, kind);
        if (te instanceof TileGensetController) {
            TileGensetController be = (TileGensetController) te;
            if (cap == CapabilityEnergy.ENERGY) return kind[0] == MachineData.PortKind.FE ? be.energyPort : null;
            if (cap != CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY) return null;
            switch (kind[0]) {
                case HOT: case STEAM: return be.hotPort;
                case COLD: return be.coldPort;
                case FUEL: return be.fuelPort;
                case OIL: return be.oilPort;
                default: return null;
            }
        }
        if (te instanceof TileProcessController) {
            TileProcessController pc = (TileProcessController) te;
            if (cap == CapabilityEnergy.ENERGY) return kind[0] == MachineData.PortKind.FEIN ? pc.energyIn : null;
            if (cap == net.minecraftforge.items.CapabilityItemHandler.ITEM_HANDLER_CAPABILITY) return kind[0] == MachineData.PortKind.ITEM ? pc.itemPort : null;
            switch (kind[0]) {
                case FLUID: return pc.fluidIn;
                case GASOUT: return pc.gasOut;
                case HOT: return pc.hotIn;
                case COLD: return pc.coldOut;
                default: return null;
            }
        }
        return null;
    }

    @Override
    public boolean hasCapability(Capability<?> cap, @Nullable EnumFacing side) {
        return portHandler(cap, side) != null || super.hasCapability(cap, side);
    }

    @Nullable
    @Override
    public <T> T getCapability(Capability<T> cap, @Nullable EnumFacing side) {
        Object h = portHandler(cap, side);
        return h != null ? castUnchecked(h) : super.getCapability(cap, side);
    }

    @SuppressWarnings("unchecked")
    private static <T> T castUnchecked(Object o) { return (T) o; }

    @Override
    public boolean shouldRefresh(World world, BlockPos pos, IBlockState oldState, IBlockState newState) {
        return oldState.getBlock() != newState.getBlock();
    }

    // ---- OpenComputers: an adapter next to any part of a genset reads and runs it (the original's ComputerCraft peripheral)

    @Override
    public String getComponentName() { return "mdg_genset"; }

    @Nullable
    private TileGensetController genset() {
        if (this instanceof TileGensetController) return (TileGensetController) this;
        if (world == null) return null;
        IBlockState s = world.getBlockState(pos);
        return s.getBlock() instanceof FormedPartBlock ? ((FormedPartBlock) s.getBlock()).controller(world, pos, s) : null;
    }

    private Object[] with(java.util.function.Function<TileGensetController, Object> f) {
        TileGensetController be = genset();
        return be == null ? new Object[]{null, "not an engine"} : new Object[]{f.apply(be)};
    }

    private static java.util.Map<String, Object> tank(net.minecraftforge.fluids.FluidTank t) {
        java.util.Map<String, Object> m = new java.util.HashMap<>();
        m.put("fluid", t.getFluid() == null ? null : t.getFluid().getFluid().getName());
        m.put("amount", t.getFluidAmount());
        m.put("capacity", t.getCapacity());
        return m;
    }

    @net.minecraftforge.fml.common.Optional.Method(modid = "opencomputers")
    @li.cil.oc.api.machine.Callback(doc = "function():string -- the machine id (genset6, genset12, turbine...)")
    public Object[] getMachine(li.cil.oc.api.machine.Context c, li.cil.oc.api.machine.Arguments a) { return with(be -> be.type().id()); }

    @net.minecraftforge.fml.common.Optional.Method(modid = "opencomputers")
    @li.cil.oc.api.machine.Callback(doc = "function():string -- OFF, CRANKING, STARTING, IDLE, RUNNING or STOPPING")
    public Object[] getState(li.cil.oc.api.machine.Context c, li.cil.oc.api.machine.Arguments a) { return with(be -> be.engineState().name()); }

    @net.minecraftforge.fml.common.Optional.Method(modid = "opencomputers")
    @li.cil.oc.api.machine.Callback(doc = "function():boolean -- idling or running")
    public Object[] isRunning(li.cil.oc.api.machine.Context c, li.cil.oc.api.machine.Arguments a) {
        return with(be -> be.engineState() == TileGensetController.EngineState.IDLE || be.engineState() == TileGensetController.EngineState.RUNNING);
    }

    @net.minecraftforge.fml.common.Optional.Method(modid = "opencomputers")
    @li.cil.oc.api.machine.Callback(doc = "function():number -- engine speed (rpm)")
    public Object[] getRpm(li.cil.oc.api.machine.Context c, li.cil.oc.api.machine.Arguments a) { return with(TileGensetController::rpm); }

    @net.minecraftforge.fml.common.Optional.Method(modid = "opencomputers")
    @li.cil.oc.api.machine.Callback(doc = "function():number -- FE/t produced now")
    public Object[] getPower(li.cil.oc.api.machine.Context c, li.cil.oc.api.machine.Arguments a) { return with(TileGensetController::producedPerTick); }

    @net.minecraftforge.fml.common.Optional.Method(modid = "opencomputers")
    @li.cil.oc.api.machine.Callback(doc = "function():number -- FE/t at full load")
    public Object[] getMaxPower(li.cil.oc.api.machine.Context c, li.cil.oc.api.machine.Arguments a) { return with(TileGensetController::maxPower); }

    @net.minecraftforge.fml.common.Optional.Method(modid = "opencomputers")
    @li.cil.oc.api.machine.Callback(doc = "function():number -- load 0..1")
    public Object[] getLoad(li.cil.oc.api.machine.Context c, li.cil.oc.api.machine.Arguments a) { return with(TileGensetController::load); }

    @net.minecraftforge.fml.common.Optional.Method(modid = "opencomputers")
    @li.cil.oc.api.machine.Callback(doc = "function():number -- fuel use (mB/t)")
    public Object[] getFuelRate(li.cil.oc.api.machine.Context c, li.cil.oc.api.machine.Arguments a) { return with(TileGensetController::fuelRate); }

    @net.minecraftforge.fml.common.Optional.Method(modid = "opencomputers")
    @li.cil.oc.api.machine.Callback(doc = "function():table -- {fluid, amount, capacity} of the fuel tank")
    public Object[] getFuel(li.cil.oc.api.machine.Context c, li.cil.oc.api.machine.Arguments a) { return with(be -> tank(be.fuelTank())); }

    @net.minecraftforge.fml.common.Optional.Method(modid = "opencomputers")
    @li.cil.oc.api.machine.Callback(doc = "function():table -- {cold = tank, hot = tank} of the cooling circuit")
    public Object[] getCoolant(li.cil.oc.api.machine.Context c, li.cil.oc.api.machine.Arguments a) {
        return with(be -> {
            java.util.Map<String, Object> m = new java.util.HashMap<>();
            m.put("cold", tank(be.coldTank()));
            m.put("hot", tank(be.hotTank()));
            return m;
        });
    }

    @net.minecraftforge.fml.common.Optional.Method(modid = "opencomputers")
    @li.cil.oc.api.machine.Callback(doc = "function():number -- water (or turbine exhaust gas) temperature, C")
    public Object[] getTemperature(li.cil.oc.api.machine.Context c, li.cil.oc.api.machine.Arguments a) {
        return with(be -> Double.isNaN(be.temperature()) ? 20.0 : be.temperature());
    }

    @net.minecraftforge.fml.common.Optional.Method(modid = "opencomputers")
    @li.cil.oc.api.machine.Callback(doc = "function():boolean -- shut down by overheating")
    public Object[] isOverheated(li.cil.oc.api.machine.Context c, li.cil.oc.api.machine.Arguments a) { return with(TileGensetController::overheated); }

    @net.minecraftforge.fml.common.Optional.Method(modid = "opencomputers")
    @li.cil.oc.api.machine.Callback(doc = "function():number -- oil level 0..1")
    public Object[] getOil(li.cil.oc.api.machine.Context c, li.cil.oc.api.machine.Arguments a) { return with(be -> be.maintenance().oil()); }

    @net.minecraftforge.fml.common.Optional.Method(modid = "opencomputers")
    @li.cil.oc.api.machine.Callback(doc = "function():string or nil -- the broken part (piston, rod, fuel_pump, water_pump)")
    public Object[] getBrokenPart(li.cil.oc.api.machine.Context c, li.cil.oc.api.machine.Arguments a) {
        return with(be -> be.maintenance().broken() == null ? null : be.maintenance().broken().key());
    }

    @net.minecraftforge.fml.common.Optional.Method(modid = "opencomputers")
    @li.cil.oc.api.machine.Callback(doc = "function():table -- {stored, capacity} of the energy buffer")
    public Object[] getEnergy(li.cil.oc.api.machine.Context c, li.cil.oc.api.machine.Arguments a) {
        return with(be -> {
            java.util.Map<String, Object> m = new java.util.HashMap<>();
            m.put("stored", be.energyStored());
            m.put("capacity", be.maxPower() * 20);
            return m;
        });
    }

    @net.minecraftforge.fml.common.Optional.Method(modid = "opencomputers")
    @li.cil.oc.api.machine.Callback(doc = "function() -- start the engine")
    public Object[] start(li.cil.oc.api.machine.Context c, li.cil.oc.api.machine.Arguments a) {
        return with(be -> {
            be.setManual(true);
            return true;
        });
    }

    @net.minecraftforge.fml.common.Optional.Method(modid = "opencomputers")
    @li.cil.oc.api.machine.Callback(doc = "function() -- stop the engine")
    public Object[] stop(li.cil.oc.api.machine.Context c, li.cil.oc.api.machine.Arguments a) {
        return with(be -> {
            be.setManual(false);
            return true;
        });
    }

    @net.minecraftforge.fml.common.Optional.Method(modid = "opencomputers")
    @li.cil.oc.api.machine.Callback(doc = "function(percent:number) -- throttle 0..100, or -1 for automatic")
    public Object[] setThrottle(li.cil.oc.api.machine.Context c, li.cil.oc.api.machine.Arguments a) {
        int p = a.checkInteger(0);
        if (p < -1 || p > 100) return new Object[]{null, "throttle must be -1 (auto) or 0..100"};
        return with(be -> {
            be.setThrottle(p);
            return true;
        });
    }

    @net.minecraftforge.fml.common.Optional.Method(modid = "opencomputers")
    @li.cil.oc.api.machine.Callback(doc = "function():number -- throttle 0..100, -1 = automatic")
    public Object[] getThrottle(li.cil.oc.api.machine.Context c, li.cil.oc.api.machine.Arguments a) { return with(TileGensetController::throttle); }
}
