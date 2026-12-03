package com.jambonbeurre78.mdg.process;

import com.jambonbeurre78.mdg.Config;
import com.jambonbeurre78.mdg.genset.*;
import com.jambonbeurre78.mdg.machines.OilDeposit;
import com.jambonbeurre78.mdg.pipe.SurplusSink;
import net.minecraft.block.state.IBlockState;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.management.PlayerChunkMapEntry;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.WorldServer;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.fluids.*;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.FluidTankProperties;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.oredict.OreDictionary;

import javax.annotation.Nullable;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

/**
 * The controller of a refinery / offshore / utility process unit (upstream 1.5.0): fills its input tanks from the
 * ports, turns feed into products at the unit's ratios, at a speed set by the Create shaft (16..256 rpm) or by FE,
 * and pushes products out of the output ports. Special units: storage / pass-through tanks, gas puller, pumps, flare,
 * drill (needs drawworks + BOP nearby and oil below), BOP (needs a charged accumulator), sea lift pump, loading arm,
 * steam boiler (fan on a shaft or FE), steam turbine (FE out, back pressure without a condenser). Coker on oil sludge:
 * less gas oil, more coke.
 * Modified for the 1.12.2 port: a tile of its own; shaft units run on FE when no shaft turns them (no Create, or not
 * connected: unit.energyModeFe() FE/t). Based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public class TileRefineryUnit extends TileFormedPart implements ITickable {
    private static final List<TileRefineryUnit> ALL = new CopyOnWriteArrayList<>();
    private MachineType type;
    private RefineryUnit unit;
    private FluidTank[] tanks;
    private IFluidHandler[] views;
    private double[] frac;
    private final ItemStackHandler itemsIn = new ItemStackHandler(1) {
        @Override
        protected void onContentsChanged(int slot) { markDirty(); }
    }, itemsOut = new ItemStackHandler(1) {
        @Override
        protected void onContentsChanged(int slot) { markDirty(); }
    };
    private int energy, generated;
    private boolean working, powered, condensing, fanOnFe, cokerSludge, registered;
    private double rateNow, storeFlow;
    /** platform KO drum: the flare tip on the boom it burns its gas at (set when the site is generated) */
    @javax.annotation.Nullable
    private BlockPos flareTip;
    private int feMade, flareTimer, syncTimer, viewers;
    private float shaftRpm;
    private boolean shaftStalled;
    private int shaftAge = 1000;
    private long shaftReportTick = -1;
    private float deposit = -1;
    private int depositAge = 1000;
    private long supervisedUntil;
    private boolean plcStop;
    private float rateSp = 1;
    private boolean energyMode;
    /**
     * generated sites (upstream DumpMode.EXCESS): outputs over 90 % are let go so a unit never stops on a full tank.
     * fieldFeed (1.12.2 port, generated sites only): the refinery's pipeline import gets crude while no pipe is connected;
     * a hill plant boiler takes its fan power from the nearest turbine (station auxiliary supply) and make-up feedwater.
     */
    private boolean dumpExcess, fieldFeed;
    /** a unit on part duty (feed trickling in, its consumer full now and then) still shows as running: the last tick it worked, the rate averaged */
    private long workedAt = -1000;
    private double rateAvg;
    private int pumpLevel;
    @Nullable
    private Object hum;

    public TileRefineryUnit() {}

    public TileRefineryUnit(MachineType type) { init(type); }

    private void init(MachineType t) {
        if (this.unit != null || t == null) return;
        this.type = t;
        this.unit = RefineryUnit.of(t);
        int n = unit.slots.size();
        tanks = new FluidTank[n];
        views = new IFluidHandler[n];
        frac = new double[n];
        boolean shared = unit.special == RefineryUnit.Special.STORE || unit.special == RefineryUnit.Special.PULL_GAS || unit.special == RefineryUnit.Special.PUMP;
        for (int i = 0; i < n; i++) {
            RefineryUnit.Slot sl = unit.slots.get(i);
            if (sl.isItem()) continue;
            if (shared && i > 0) tanks[i] = tanks[0];
            else {
                List<String> acc = sl.accepts;
                boolean input = sl.input;
                tanks[i] = new FluidTank(sl.capacity) {
                    @Override
                    public boolean canFillFluidType(FluidStack s) { return !input || acc.isEmpty() || matches(acc, s); }

                    @Override
                    protected void onContentsChanged() { markDirty(); }
                };
            }
            boolean surplus = sl.input && (unit.special == RefineryUnit.Special.FLARE || t == MachineType.OFS_KO_DRUM);
            views[i] = new View(tanks[i], sl.input, !sl.input, surplus);
        }
    }

    public MachineType type() {
        if (this.type == null && this.world != null && this.world.getBlockState(this.pos).getBlock() instanceof FormedPartBlock)
            init(((FormedPartBlock) this.world.getBlockState(this.pos).getBlock()).type);
        return this.type;
    }

    public RefineryUnit unit() {
        type();
        return unit;
    }

    // ---- fluid / item matching (upstream ids and tags -> 1.12 fluid names / ore dictionary)

    public static boolean matches(List<String> accepts, @Nullable FluidStack s) {
        if (s == null || s.getFluid() == null) return false;
        String name = s.getFluid().getName();
        for (String a : accepts) {
            if (a.equals("#mekanismdieselgenerators:lubricants")) {
                if (Maintenance.isLubricant(s)) return true;
                continue;
            }
            String n = a.startsWith("#") ? a.substring(a.indexOf(':') + 1) : a.substring(a.indexOf(':') + 1);
            if (n.equals(name)) return true;
        }
        return false;
    }

    static boolean itemMatches(List<String> accepts, ItemStack stack) {
        if (stack.isEmpty()) return false;
        String id = String.valueOf(stack.getItem().getRegistryName());
        for (String a : accepts) {
            if (!a.startsWith("#")) {
                if (id.equals(a)) return true;
                continue;
            }
            String n = a.substring(a.indexOf(':') + 1).replace("dusts/", "dust_");
            for (int oid : OreDictionary.getOreIDs(stack)) {
                String ore = OreDictionary.getOreName(oid).toLowerCase(Locale.ROOT);
                if (ore.equals(n.replace("_", "")) || ore.endsWith(n.replace("_", "")) && ore.length() <= n.length() + 4) return true;
            }
        }
        return false;
    }

    // ---- ports

    private final class View implements IFluidHandler, SurplusSink {
        final FluidTank tank;
        final boolean in, out, surplus;
        int moved;

        View(FluidTank tank, boolean in, boolean out, boolean surplus) {
            this.tank = tank;
            this.in = in;
            this.out = out;
            this.surplus = surplus;
        }

        @Override
        public boolean surplusOnly() { return surplus; }

        @Override
        public IFluidTankProperties[] getTankProperties() { return new IFluidTankProperties[]{new FluidTankProperties(tank.getFluid(), tank.getCapacity(), in, out)}; }

        @Override
        public int fill(FluidStack s, boolean doFill) { return in ? tank.fill(s, doFill) : 0; }

        @Nullable
        @Override
        public FluidStack drain(FluidStack s, boolean doDrain) { return out ? count(tank.drain(s, doDrain), doDrain) : null; }

        @Nullable
        @Override
        public FluidStack drain(int max, boolean doDrain) { return out ? count(tank.drain(max, doDrain), doDrain) : null; }

        private FluidStack count(@Nullable FluidStack f, boolean doDrain) {
            if (f != null && doDrain) moved += f.amount;
            return f;
        }

        int takeMoved() {
            int m = moved;
            moved = 0;
            return m;
        }
    }

    public final IEnergyStorage energyIn = new IEnergyStorage() {
        @Override
        public int receiveEnergy(int max, boolean sim) {
            int r = Math.max(0, Math.min(max, energyCap() - energy));
            if (!sim && r > 0) {
                energy += r;
                markDirty();
            }
            return r;
        }

        @Override
        public int extractEnergy(int max, boolean sim) { return 0; }

        @Override
        public int getEnergyStored() { return energy; }

        @Override
        public int getMaxEnergyStored() { return energyCap(); }

        @Override
        public boolean canExtract() { return false; }

        @Override
        public boolean canReceive() { return true; }
    };

    public final IEnergyStorage energyOut = new IEnergyStorage() {
        @Override
        public int receiveEnergy(int max, boolean sim) { return 0; }

        @Override
        public int extractEnergy(int max, boolean sim) {
            int r = Math.min(max, generated);
            if (!sim && r > 0) {
                generated -= r;
                markDirty();
            }
            return r;
        }

        @Override
        public int getEnergyStored() { return generated; }

        @Override
        public int getMaxEnergyStored() { return Math.max(1, unit().feOutput() * 20); }

        @Override
        public boolean canExtract() { return true; }

        @Override
        public boolean canReceive() { return false; }
    };

    private final IItemHandler itemsInPort = new IItemHandler() {
        @Override
        public int getSlots() { return 1; }

        @Override
        public ItemStack getStackInSlot(int slot) { return itemsIn.getStackInSlot(0); }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            for (RefineryUnit.Slot sl : unit().slots) if (sl.input && sl.isItem() && itemMatches(sl.accepts, stack)) return itemsIn.insertItem(0, stack, simulate);
            return stack;
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) { return ItemStack.EMPTY; }

        @Override
        public int getSlotLimit(int slot) { return 64; }
    };

    private final IItemHandler itemsOutPort = new IItemHandler() {
        @Override
        public int getSlots() { return 1; }

        @Override
        public ItemStack getStackInSlot(int slot) { return itemsOut.getStackInSlot(0); }

        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) { return stack; }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) { return itemsOut.extractItem(0, amount, simulate); }

        @Override
        public int getSlotLimit(int slot) { return 64; }
    };

    @Nullable
    public IFluidHandler fluidPort(int port) {
        RefineryUnit u = unit();
        for (int i = 0; i < views.length; i++) if (u.slots.get(i).port == port) return views[i];
        return null;
    }

    @Nullable
    public IItemHandler itemPort(int port) {
        RefineryUnit.Slot sl = unit().slotAt(port);
        return sl == null || !sl.isItem() ? null : sl.input ? itemsInPort : itemsOutPort;
    }

    /** FE goes in: units with an FE need, shaft units running on energy (drive end / controller / any port) */
    public boolean takesEnergy() { return unit().fe > 0 || unit().shaft() || unit().special == RefineryUnit.Special.BOILER; }

    public int energyCap() {
        RefineryUnit u = unit();
        return Math.max(20000, Math.max(u.fe, u.energyModeFe()) * 40);
    }

    // ---- shaft (Create, wave 5) and remote control

    public static float shaftImpact(MachineType t) {
        RefineryUnit u = RefineryUnit.of(t);
        return u == null ? 0 : u.suPerRpm;
    }

    /** the drive end reports its shaft each tick it turns */
    public void shaftReport(float rpm, boolean stalled) {
        float r = stalled ? 0 : Math.abs(rpm);
        long now = world == null ? 0 : world.getTotalWorldTime();
        shaftRpm = now == shaftReportTick && shaftAge == 0 ? Math.max(shaftRpm, r) : r;
        shaftStalled = stalled && (now != shaftReportTick || shaftStalled);
        shaftReportTick = now;
        shaftAge = 0;
    }

    public boolean shaftWorking() { return working || tanks.length > 0 && tanks[0] != null && tanks[0].getFluidAmount() > 0; }

    public float shaftLoad() { return shaftWorking() ? 1f : 0.1f; }

    public float shaftRpm() { return shaftRpm; }

    public boolean shaftStalled() { return shaftStalled; }

    public void supervise(int ticks) { if (world != null) supervisedUntil = world.getTotalWorldTime() + ticks; }

    public boolean supervised() { return world != null && world.getTotalWorldTime() < supervisedUntil; }

    public void plcCommand(boolean run, float rate) {
        plcStop = !run;
        rateSp = Math.max(0, Math.min(1, rate));
    }

    private double plcShare() { return !supervised() ? 1 : plcStop ? 0 : rateSp; }

    // ---- platform links (offshore drill / BOP / accumulator)

    @Nullable
    public static TileRefineryUnit nearest(TileRefineryUnit from, MachineType type, double radius, Predicate<TileRefineryUnit> test) {
        TileRefineryUnit best = null;
        double bestD = radius * radius;
        for (TileRefineryUnit o : ALL) {
            if (o == from || o.isInvalid() || o.type() != type || o.world != from.world) continue;
            double d = o.pos.distanceSq(from.pos);
            if (d <= bestD && test.test(o)) {
                best = o;
                bestD = d;
            }
        }
        return best;
    }

    public boolean isWorking() { return working; }

    public float charge() {
        for (int i = 0; i < tanks.length; i++)
            if (tanks[i] != null && !unit.slots.get(i).input) return (float) tanks[i].getFluidAmount() / tanks[i].getCapacity();
        return 0;
    }

    public float deposit() { return Math.max(0, deposit); }

    private double drillGate() {
        if (deposit < 0 || ++depositAge > 1200) {
            deposit = OilDeposit.richness(world, pos);
            depositAge = 0;
        }
        if (deposit <= 0) return 0;
        if (nearest(this, MachineType.OFS_DRAWWORKS, 64, TileRefineryUnit::isWorking) == null) return 0;
        if (nearest(this, MachineType.OFS_BOP, 64, TileRefineryUnit::isWorking) == null) return 0;
        boolean injecting = nearest(this, MachineType.OFS_INJECTION_PUMP, 96, TileRefineryUnit::isWorking) != null;
        return deposit * (injecting ? 1.25 : 1);
    }

    // ---- geometry

    private EnumFacing facing() {
        IBlockState s = world.getBlockState(pos);
        return s.getBlock() instanceof FormedPartBlock ? s.getValue(FormedPartBlock.FACING) : EnumFacing.NORTH;
    }

    private BlockPos origin() { return Multiblock.origin(pos, facing(), MachineData.get(type).controller); }

    private boolean seaBelow() {
        BlockPos p = Multiblock.toWorld(origin(), facing(), new BlockPos(1, -1, 1));
        return world.isBlockLoaded(p) && world.getBlockState(p).getMaterial() == net.minecraft.block.material.Material.WATER;
    }

    @Nullable
    private <T> T neighbourCap(net.minecraftforge.common.capabilities.Capability<T> cap, int port) {
        List<MachineData.Port> ports = MachineData.get(type).ports;
        if (port < 0 || port >= ports.size()) return null;
        MachineData.Port p = ports.get(port);
        EnumFacing face = Multiblock.toWorld(facing(), p.face);
        BlockPos target = Multiblock.toWorld(origin(), facing(), p.local).offset(face);
        if (!world.isBlockLoaded(target)) return null;
        TileEntity te = world.getTileEntity(target);
        return te != null && te.hasCapability(cap, face.getOpposite()) ? te.getCapability(cap, face.getOpposite()) : null;
    }

    private void pushPort(int port, FluidTank tank, int max) {
        if (tank.getFluidAmount() <= 0) return;
        IFluidHandler h = neighbourCap(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, port);
        if (h == null) return;
        int n = h.fill(tank.drain(max, false), true);
        if (n > 0) tank.drain(n, true);
    }

    private void pushItems(int port) {
        ItemStack have = itemsOut.getStackInSlot(0);
        if (have.isEmpty()) return;
        IItemHandler h = neighbourCap(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, port);
        if (h != null) itemsOut.setStackInSlot(0, ItemHandlerHelper.insertItem(h, have.copy(), false));
    }

    private void pushEnergy() {
        if (generated <= 0) return;
        List<MachineData.Port> ports = MachineData.get(type).ports;
        for (int i = 0; i < ports.size(); i++) {
            if (ports.get(i).kind != MachineData.PortKind.FE) continue;
            IEnergyStorage t = neighbourCap(CapabilityEnergy.ENERGY, i);
            if (t != null && t.canReceive()) generated -= t.receiveEnergy(generated, false);
        }
    }

    // ---- the tick

    @Override
    public void update() {
        if (type() == null || unit == null) return;
        if (world.isRemote) {
            clientTick();
            return;
        }
        if (!registered) {
            registered = true;
            if (!ALL.contains(this)) ALL.add(this);
        }
        boolean was = working;
        if (dumpExcess) applyDump();
        if (fieldFeed && unit.special == RefineryUnit.Special.BOILER) auxiliarySupply();
        else if (fieldFeed) feedFromField();
        tickRefinery();
        if (working) workedAt = world.getTotalWorldTime();
        else working = world.getTotalWorldTime() - workedAt < 40;
        rateAvg += (rateNow - rateAvg) * 0.05;
        if (was != working || ++syncTimer >= (viewers > 0 ? 4 : 40)) sync();
        markDirty();
    }

    private double speed() {
        if (++shaftAge > 40) {
            shaftRpm = 0;
            shaftStalled = false;
        }
        boolean shaftTurning = shaftRpm >= 16;
        if (unit.special == RefineryUnit.Special.BOILER) {
            fanOnFe = !shaftTurning;
            energyMode = fanOnFe;
            return !fanOnFe ? Math.min(256, shaftRpm) / 256.0 : energy >= unit.fe ? 1 : 0;
        }
        if (!unit.shaft()) {
            energyMode = false;
            return unit.fe <= 0 || energy >= unit.fe ? 1 : 0;
        }
        if (shaftTurning) {
            energyMode = false;
            double s = Math.min(256, shaftRpm) / 256.0;
            return unit.fe > 0 && energy < unit.fe ? 0 : s;
        }
        // 1.12.2 port: no shaft turning -> run on FE (shaft power as FE + the unit's own FE need)
        energyMode = true;
        int need = unit.energyModeFe() + unit.fe;
        return energy >= need ? 1 : 0;
    }

    private double ratioOf(RefineryUnit.Slot sl) {
        if (unit.special == RefineryUnit.Special.BOILER && sl.input && sl.key.equals("fuel")) {
            FluidStack f = tanks[unit.slots.indexOf(sl)].getFluid();
            double e = f == null ? 2400 : FuelEnergy.of(f);
            return RefineryUnit.BOILER_FE_PER_MB / Math.max(1, e);
        }
        boolean usedOil = tanks.length > 0 && tanks[0] != null && tanks[0].getFluid() != null && "used_engine_oil".equals(tanks[0].getFluid().getFluid().getName());
        if (type == MachineType.LUBE_SEPARATOR && !sl.input && sl.key.equals("sludge")) return usedOil ? sl.ratio : 0;
        if (type == MachineType.LUBE_SEPARATOR && !sl.input && !usedOil) return 1;
        return cokerSludge && !sl.input ? sl.ratio * (sl.isItem() ? 1.6 : 0.5) : sl.ratio;
    }

    private void tickRefinery() {
        double speed = speed();
        powered = speed > 0;
        List<RefineryUnit.Slot> slots = unit.slots;
        int max = (int) Math.round(unit.flow * speed * plcShare() * (supervised() ? 1.4 : 1));
        working = false;
        rateNow = 0;
        if (unit.special == RefineryUnit.Special.DRILL) max = (int) Math.floor(max * drillGate());
        if (unit.special == RefineryUnit.Special.LIFT && !seaBelow()) max = 0;
        switch (unit.special) {
            case BOP: {
                TileRefineryUnit acc = nearest(this, MachineType.OFS_ACCUMULATOR, 48, a -> a.charge() >= 0.5f);
                working = acc != null;
                powered = true;
                rateNow = working ? 1 : 0;
                return;
            }
            case PUMP: {
                int moved = Math.max(0, pumpLevel - tanks[0].getFluidAmount());      // what the discharge line took since our last tick
                if (max > 0 && tanks[0].getFluidAmount() > 0) {
                    int before = tanks[0].getFluidAmount();
                    pushPort(slots.get(1).port, tanks[0], max);
                    moved += before - tanks[0].getFluidAmount();
                }
                pumpLevel = tanks[0].getFluidAmount();
                if (moved > 0) useEnergy();
                working = moved > 0;
                rateNow = moved;
                return;
            }
            case TURBINE:
                tickTurbine(max);
                return;
            case LOAD: {
                int n = load(max);
                if (n > 0) useEnergy();
                working = n > 0;
                rateNow = n;
                return;
            }
            case STORE: {
                int before = tanks[0].getFluidAmount();
                if (plcShare() > 0) pushPort(slots.get(1).port, tanks[0], (int) Math.round(unit.flow * plcShare()));
                if (fieldFeed && type == MachineType.OFS_PIG_LAUNCHER && neighbourCap(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, slots.get(0).port) != null)
                    tanks[0].drain(unit.flow, true);      // a platform's launcher: what the export line does not take goes down the subsea line to shore
                working = tanks[0].getFluidAmount() > 0 || before > 0;      // a pass-through that hands on all it gets each tick is running too
                if (views[1] instanceof View) storeFlow += (((View) views[1]).takeMoved() - storeFlow) * 0.05;
                rateNow = storeFlow;
                return;
            }
            case PULL_GAS: {
                int got = 0;
                IFluidHandler src = neighbourCap(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, slots.get(0).port);
                int space = tanks[0].getCapacity() - tanks[0].getFluidAmount();
                if (src != null && max > 0 && space > 0) {
                    FluidStack want = tanks[0].getFluid() == null ? src.drain(Math.min(max, space), false)
                            : src.drain(new FluidStack(tanks[0].getFluid(), Math.min(max, space)), false);
                    if (want != null && want.amount > 0) {
                        int n = tanks[0].fill(want, false);
                        if (n > 0) {
                            FluidStack d = src.drain(new FluidStack(want, n), true);
                            got = d == null ? 0 : tanks[0].fill(d, true);
                        }
                    }
                }
                if (got > 0) useEnergy();
                working = got > 0;
                rateNow = got;
                pushPort(slots.get(1).port, tanks[0], Math.max(1000, unit.flow * 2));
                return;
            }
            default:
                break;
        }
        cokerSludge = type == MachineType.COKER && tanks[0].getFluid() != null && "oil_sludge".equals(tanks[0].getFluid().getFluid().getName());
        double m = max;
        for (int i = 0; i < slots.size(); i++) {
            RefineryUnit.Slot sl = slots.get(i);
            double r = ratioOf(sl);
            if (r <= 0) continue;
            if (sl.input && sl.isItem()) m = Math.min(m, (itemsIn.getStackInSlot(0).getCount() - frac[i]) / r);
            else if (sl.input) m = Math.min(m, (tanks[i].getFluidAmount() + frac[i]) / r);
            else if (!sl.optional) {
                if (sl.isItem()) {
                    ItemStack have = itemsOut.getStackInSlot(0);
                    int room = have.isEmpty() ? 64 : have.getMaxStackSize() - have.getCount();
                    m = Math.min(m, (room - frac[i]) / r);
                } else if (sl.fluid != null) {
                    m = Math.min(m, (tanks[i].getCapacity() - tanks[i].getFluidAmount() - frac[i]) / r);
                }
            }
        }
        int move = (int) Math.floor(Math.max(0, m));
        if (move > 0) {
            for (int i = 0; i < slots.size(); i++) {
                RefineryUnit.Slot sl = slots.get(i);
                frac[i] += move * ratioOf(sl);
                int whole = (int) Math.floor(frac[i] + 1e-9);
                if (whole <= 0) continue;
                frac[i] -= whole;
                if (sl.input && sl.isItem()) itemsIn.extractItem(0, whole, false);
                else if (sl.input) tanks[i].drain(whole, true);
                else if (sl.isItem()) {
                    Item item = Item.getByNameOrId(sl.item);
                    if (item != null) itemsOut.insertItem(0, new ItemStack(item, whole), false);
                } else if (sl.fluid != null && sl.fluid.get() != null) {
                    tanks[i].fill(new FluidStack(sl.fluid.get(), whole), true);
                }
            }
            useEnergy();
            working = true;
            rateNow = move;
        }
        if (world instanceof WorldServer) particles((WorldServer) world);
        for (int i = 0; i < slots.size(); i++) {
            RefineryUnit.Slot sl = slots.get(i);
            if (sl.isItem()) {
                if (!sl.input) pushItems(sl.port);
            } else if (!sl.input) pushPort(sl.port, tanks[i], Math.max(1000, unit.flow * 2));
        }
    }

    private void useEnergy() {
        int use = unit.fe;
        if (energyMode && unit.shaft() && unit.special != RefineryUnit.Special.BOILER) use += unit.energyModeFe();     // a boiler's fan on FE is its own fe (upstream)
        if (unit.special == RefineryUnit.Special.BOILER && !fanOnFe) use = 0;
        energy = Math.max(0, energy - use);
    }

    public void setFlareTip(BlockPos tip) {
        flareTip = tip.toImmutable();
        markDirty();
    }

    private void particles(WorldServer ws) {
        if (type == MachineType.OFS_KO_DRUM && flareTip != null && working && ++flareTimer >= 4) {
            flareTimer = 0;
            if (ws.isBlockLoaded(flareTip) && ws.getBlockState(flareTip).getBlock() instanceof com.jambonbeurre78.mdg.deco.FlareTipBlock)
                com.jambonbeurre78.mdg.deco.FlareTipBlock.burn(ws, flareTip, Math.min(1, rateNow / Math.max(1, unit.flow)));
        }
        if (unit.special == RefineryUnit.Special.BOILER && working && ++flareTimer >= 5) {
            flareTimer = 0;
            MachineData.Port flue = null;
            for (MachineData.Port q : MachineData.get(type).ports) if (q.kind == MachineData.PortKind.GASOUT) flue = q;
            if (flue != null) {
                EnumFacing face = Multiblock.toWorld(facing(), flue.face);
                BlockPos p = Multiblock.toWorld(origin(), facing(), flue.local).offset(face);
                FluidStack f = tanks[unit.slots.size() > 1 ? 1 : 0].getFluid();
                boolean dirty = f != null && "oil_sludge".equals(f.getFluid().getName());
                ws.spawnParticle(EnumParticleTypes.SMOKE_LARGE, p.getX() + 0.5, p.getY() + 0.7, p.getZ() + 0.5, dirty ? 7 : 2, dirty ? 0.4 : 0.25, 0.3, dirty ? 0.4 : 0.25, 0.02);
            }
        }
        if (unit.special == RefineryUnit.Special.FLARE && ++flareTimer >= (working ? 4 : 10)) {
            flareTimer = 0;
            MachineData d = MachineData.get(type);
            BlockPos tip = Multiblock.toWorld(origin(), facing(), new BlockPos(d.cx - 0.5, d.cy * 2 - 0.5, d.cz - 0.5));
            double k = Math.min(1, rateNow / 200);
            if (!working) {
                if (ws.getClosestPlayer(tip.getX() + 0.5, tip.getY(), tip.getZ() + 0.5, 64, false) != null)
                    ws.spawnParticle(EnumParticleTypes.FLAME, tip.getX() + 0.5, tip.getY() + 0.6, tip.getZ() + 0.5, 1, 0.05, 0.1, 0.05, 0.005);
            } else {
                ws.spawnParticle(EnumParticleTypes.FLAME, tip.getX() + 0.5, tip.getY() + 0.6, tip.getZ() + 0.5, 2 + (int) (10 * k), 0.25, 0.4, 0.25, 0.02);
                ws.spawnParticle(EnumParticleTypes.SMOKE_LARGE, tip.getX() + 0.5, tip.getY() + 1.4, tip.getZ() + 0.5, 1 + (int) (3 * k), 0.2, 0.3, 0.2, 0.01);
            }
        }
    }

    private void tickTurbine(int max) {
        FluidTank steam = tanks[0], exhaust = tanks[1];
        RefineryUnit.Slot ex = unit.slots.get(1);
        int room = (energyOut.getMaxEnergyStored() - generated) / RefineryUnit.TURBINE_FE_PER_MB;
        int take = Math.max(0, Math.min(Math.min(max, steam.getFluidAmount()), room));
        feMade = 0;
        if (take > 0) {
            steam.drain(take, true);
            frac[1] += take * ex.ratio;
            int e = (int) Math.floor(frac[1] + 1e-9);
            frac[1] -= e;
            condensing = exhaust.getCapacity() - exhaust.getFluidAmount() >= e;
            Fluid ef = ex.fluid == null ? null : ex.fluid.get();
            if (e > 0 && ef != null) exhaust.fill(new FluidStack(ef, e), true);
            feMade = (int) Math.round(take * RefineryUnit.TURBINE_FE_PER_MB * (condensing ? 1 : RefineryUnit.BACK_PRESSURE));
            generated += feMade;
        }
        working = take > 0;
        powered = true;
        rateNow = take;
        pushPort(ex.port, exhaust, Math.max(1000, unit.flow * 2));
        pushEnergy();
    }

    /** loading arm: fill a tank (cart, tanker) 1..4 blocks under the spout */
    private int load(int max) {
        if (max <= 0 || tanks[0].getFluidAmount() <= 0) return 0;
        BlockPos spout = Multiblock.toWorld(origin(), facing(), new BlockPos(1, 3, 0));
        for (int k = 1; k <= 4; k++) {
            BlockPos p = spout.down(k);
            if (!world.isBlockLoaded(p)) return 0;
            TileEntity te = world.getTileEntity(p);
            IFluidHandler h = te != null && te.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, EnumFacing.UP)
                    ? te.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, EnumFacing.UP) : null;
            if (h == null) {
                for (net.minecraft.entity.Entity ent : world.getEntitiesWithinAABB(net.minecraft.entity.Entity.class, new AxisAlignedBB(p))) {
                    if (ent.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, null)) {
                        h = ent.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, null);
                        break;
                    }
                }
            }
            if (h != null) {
                int n = h.fill(tanks[0].drain(max, false), true);
                if (n > 0) tanks[0].drain(n, true);
                return n;
            }
            if (!world.isAirBlock(p)) return 0;
        }
        return 0;
    }

    public static Fluid steamFluid() {
        for (String name : Config.STEAM_FLUIDS) {
            Fluid f = FluidRegistry.getFluid(name);
            if (f != null && !"superheated_steam".equals(name)) return f;
        }
        Fluid f = FluidRegistry.getFluid("steam");
        return f != null ? f : FluidRegistry.WATER;
    }

    public void siteMode(boolean dump, boolean field) {
        dumpExcess = dump;
        fieldFeed = field;
        markDirty();
    }

    private void applyDump() {
        ItemStack out = itemsOut.getStackInSlot(0);
        if (out.getCount() > 48) out.setCount(48);
        for (int i = 0; i < tanks.length; i++) {
            if (tanks[i] == null || i > 0 && tanks[i] == tanks[0] || unit.slots.get(i).input && type != MachineType.STORAGE_TANK) continue;
            int n = tanks[i].getFluidAmount() - tanks[i].getCapacity() * 9 / 10;
            if (n > 0) tanks[i].drain(n, true);
        }
    }

    /**
     * crude from the field while nothing is connected to the unit's inlet: the refinery's pipeline import (the subsea
     * line from the field) at the unit's flow, a platform's Christmas tree (its completed well) at flow x oil below
     */
    private void feedFromField() {
        RefineryUnit.Slot in = unit.slots.isEmpty() ? null : unit.slots.get(0);
        Fluid crude = FluidRegistry.getFluid("crude_oil");
        if (in == null || !in.input || tanks[0] == null || crude == null) return;
        if (type != MachineType.OFS_XMAS_TREE && neighbourCap(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, in.port) != null && !loosePipe(in.port)) return;     // a tree sits on its well whatever is piped to it
        int n = unit.flow;
        if (type == MachineType.OFS_XMAS_TREE) {
            if (deposit < 0 || ++depositAge > 1200) {
                deposit = OilDeposit.richness(world, pos);
                depositAge = 0;
            }
            n = (int) Math.floor(unit.flow * Math.max(0, deposit));
        }
        if (n > 0) tanks[0].fill(new FluidStack(crude, n), true);
    }

    /** the pipe on a port leads nowhere else (the refinery's import: upstream's one pipe stub where the line from the field came in) */
    private boolean loosePipe(int port) {
        List<MachineData.Port> ports = MachineData.get(type).ports;
        if (port < 0 || port >= ports.size()) return false;
        MachineData.Port p = ports.get(port);
        BlockPos target = Multiblock.toWorld(origin(), facing(), p.local).offset(Multiblock.toWorld(facing(), p.face));
        return world.getTileEntity(target) instanceof com.jambonbeurre78.mdg.pipe.FluidPipeTile && com.jambonbeurre78.mdg.pipe.FluidPipeNetwork.ends(world, target) <= 1;
    }

    private void auxiliarySupply() {
        int need = energyCap() - energy;
        TileRefineryUnit t = need <= 0 ? null : nearest(this, MachineType.STEAM_TURBINE, 96, x -> x.generated > 0);
        if (t != null) {
            int n = Math.min(need, t.generated);
            t.generated -= n;
            energy += n;
        }
        for (int i = 0; i < unit.slots.size(); i++) {
            RefineryUnit.Slot sl = unit.slots.get(i);
            if (sl.input && "feedwater".equals(sl.key) && tanks[i] != null && tanks[i].getFluidAmount() < tanks[i].getCapacity() / 2)
                tanks[i].fill(new FluidStack(FluidRegistry.WATER, unit.flow / 8), true);
        }
    }

    /** /mdg fuel: fill the inputs and the battery so a unit can be tried at once */
    public void demoFill(@Nullable Fluid store) {
        for (int i = 0; i < unit().slots.size(); i++) {
            RefineryUnit.Slot sl = unit.slots.get(i);
            if (sl.isItem() || tanks[i] == null) continue;
            if (sl.input || unit.special == RefineryUnit.Special.STORE && i == 0) {
                Fluid f = null;
                List<String> acc = sl.accepts.isEmpty() && store != null ? Collections.singletonList(store.getName()) : sl.accepts;
                for (String a : acc) {
                    f = FluidRegistry.getFluid(a.substring(a.indexOf(':') + 1));
                    if (f != null) break;
                }
                if (f != null) tanks[i].fill(new FluidStack(f, tanks[i].getCapacity()), true);
            }
        }
        energy = energyCap();
        markDirty();
    }

    // ---- client

    @SideOnly(Side.CLIENT)
    private void clientTick() {
        String set = type.refinerySound();
        if (set != null) hum = com.jambonbeurre78.mdg.client.ClientHooks.machineHum(this, hum, "refinery." + set + ".", working);
    }

    @Override
    public void invalidate() {
        super.invalidate();
        ALL.remove(this);
        if (world != null && world.isRemote && hum != null) com.jambonbeurre78.mdg.client.ClientHooks.stopHum(hum);
    }

    @Override
    public void onChunkUnload() {
        super.onChunkUnload();
        ALL.remove(this);
        if (world != null && world.isRemote && hum != null) com.jambonbeurre78.mdg.client.ClientHooks.stopHum(hum);
    }

    // ---- status

    public boolean working() { return working; }

    public boolean powered() { return powered; }

    public boolean energyMode() { return energyMode; }

    public double rateNow() { return rateNow; }

    public int energyStored() { return energy; }

    public int feMade() { return feMade; }

    public FluidTank[] tanks() { return tanks; }

    public ItemStack itemIn() { return itemsIn.getStackInSlot(0); }

    public ItemStack itemOut() { return itemsOut.getStackInSlot(0); }

    public void addViewer() {
        viewers++;
        sync();
    }

    public void removeViewer() { viewers = Math.max(0, viewers - 1); }

    public List<ITextComponent> statusLines() {
        List<ITextComponent> l = new ArrayList<>();
        String m = "machine.mekanismdieselgenerators." + type.id();
        ITextComponent head = new TextComponentTranslation(m);
        head.appendText(working ? "  " + TextFormatting.GREEN + "running " + Math.round(Math.max(rateNow, rateAvg)) + " mB/t" : "  " + TextFormatting.GRAY + (powered ? "idle" : "no power"));
        l.add(head);
        if (unit.shaft()) l.add(new TextComponentString(TextFormatting.GRAY + (energyMode ? "on FE: " + (unit.special == RefineryUnit.Special.BOILER ? unit.fe : unit.energyModeFe() + unit.fe) + " FE/t" : "shaft: " + Math.round(shaftRpm) + " rpm")));
        if (unit.fe > 0 || energyMode) l.add(new TextComponentString(TextFormatting.GRAY + "energy " + energy + " / " + energyCap() + " FE"));
        if (unit.special == RefineryUnit.Special.DRILL || fieldFeed && type == MachineType.OFS_XMAS_TREE) l.add(new TextComponentString(TextFormatting.GRAY + "oil below: " + Math.round(deposit() * 100) + " %"));
        if (unit.special == RefineryUnit.Special.TURBINE) l.add(new TextComponentString(TextFormatting.GRAY.toString() + feMade + " FE/t" + (condensing ? "" : " (back pressure)")));
        for (int i = 0; i < unit.slots.size(); i++) {
            RefineryUnit.Slot sl = unit.slots.get(i);
            if (sl.isItem()) {
                ItemStack s = sl.input ? itemsIn.getStackInSlot(0) : itemsOut.getStackInSlot(0);
                l.add(new TextComponentString((sl.input ? " > " : " < ") + sl.key + ": " + (s.isEmpty() ? "-" : s.getCount() + " " + s.getDisplayName())));
            } else if (tanks[i] != null && (i == 0 || tanks[i] != tanks[0])) {
                FluidStack f = tanks[i].getFluid();
                l.add(new TextComponentString((sl.input ? " > " : " < ") + sl.key + ": " + (f == null ? "-" : f.amount + " mB " + f.getLocalizedName()) + " / " + tanks[i].getCapacity()));
            }
        }
        return l;
    }

    // ---- save / sync

    private void sync() {
        syncTimer = 0;
        if (!(world instanceof WorldServer)) return;
        PlayerChunkMapEntry e = ((WorldServer) world).getPlayerChunkMap().getEntry(pos.getX() >> 4, pos.getZ() >> 4);
        if (e != null) e.sendPacket(getUpdatePacket());
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        if (type() == null) return tag;
        tag.setString("machine", type.id());
        for (int i = 0; i < tanks.length; i++) if (tanks[i] != null && (i == 0 || tanks[i] != tanks[0])) tag.setTag("T" + i, tanks[i].writeToNBT(new NBTTagCompound()));
        tag.setTag("ItemsIn", itemsIn.serializeNBT());
        tag.setTag("ItemsOut", itemsOut.serializeNBT());
        tag.setInteger("Energy", energy);
        tag.setInteger("Generated", generated);
        tag.setBoolean("Working", working);
        tag.setBoolean("Powered", powered);
        tag.setBoolean("EnergyMode", energyMode);
        tag.setDouble("Rate", rateNow);
        tag.setFloat("Rpm", shaftRpm);
        tag.setInteger("FeMade", feMade);
        tag.setFloat("Deposit", deposit);
        if (dumpExcess) tag.setBoolean("DumpExcess", true);
        if (fieldFeed) tag.setBoolean("FieldFeed", true);
        if (flareTip != null) tag.setLong("FlareTip", flareTip.toLong());
        return tag;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        MachineType t = MachineType.byId(tag.getString("machine"));
        if (t != null) init(t);
        if (unit == null) return;
        for (int i = 0; i < tanks.length; i++) if (tanks[i] != null && tag.hasKey("T" + i)) tanks[i].readFromNBT(tag.getCompoundTag("T" + i));
        itemsIn.deserializeNBT(tag.getCompoundTag("ItemsIn"));
        itemsOut.deserializeNBT(tag.getCompoundTag("ItemsOut"));
        energy = tag.getInteger("Energy");
        generated = tag.getInteger("Generated");
        working = tag.getBoolean("Working");
        powered = tag.getBoolean("Powered");
        energyMode = tag.getBoolean("EnergyMode");
        rateNow = tag.getDouble("Rate");
        shaftRpm = tag.getFloat("Rpm");
        feMade = tag.getInteger("FeMade");
        deposit = tag.hasKey("Deposit") ? tag.getFloat("Deposit") : -1;
        dumpExcess = tag.getBoolean("DumpExcess");
        fieldFeed = tag.getBoolean("FieldFeed");
        flareTip = tag.hasKey("FlareTip") ? BlockPos.fromLong(tag.getLong("FlareTip")) : null;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public AxisAlignedBB getRenderBoundingBox() { return new AxisAlignedBB(pos).grow(16); }
}
