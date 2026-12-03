package com.jambonbeurre78.mdg.genset;

import com.jambonbeurre78.mdg.Config;
import com.jambonbeurre78.mdg.exhaust.GensetExhaustHandler;
import com.jambonbeurre78.mdg.registry.ModBlocks;
import com.jambonbeurre78.mdg.registry.ModFluids;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.init.SoundEvents;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.management.PlayerChunkMapEntry;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.ITickable;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.FluidTankProperties;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * The engine: lives in the machine's controller cell and runs everything. Start sequence (crank on the starter battery,
 * fire, idle), throttle notches that follow the power drawn from the FE port, fuel burnt by its energy content, the
 * marine engine's switch to heavy fuel, a thermostat + water circuit (cold port in, hot port out) or a radiator, overheat
 * shutdown, turbine exhaust heat and steam, oil and breakdowns, redstone control on the control panel.
 * Updated to upstream 1.5.0: dual fuel (gas mode), starting air, the external oil loop, fuel table efficiencies,
 * idle fuel per engine, output following a fuel shortfall, redstone on any cell.
 * Modified for the 1.12.2 port: Forge 1.12 capabilities / FluidTank, the cell index of TileFormedPart, packets to
 * watching players instead of block updates. Based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public class TileGensetController extends TileFormedPart implements ITickable {
    private static final double LOAD_ALPHA = 1.0 - Math.exp(-0.025);
    private static final double RADIATOR_TAU = 1200.0;
    private static final double FULL_LOAD_RISE = 65.0;
    private static final double PASSIVE_LOSS = 0.25;
    private static final double THERMOSTAT_C = 72.0;
    private static final double WATER_IN_C = 20.0;
    private static final double HOT_WATER_C = 80.0;

    private MachineType type;
    private Maintenance maintenance;
    private EngineState state = EngineState.OFF;
    private int notch, stateTicks;
    private double load, setting;
    private double temperature = Double.NaN;
    @Nullable
    private BlockPos stackPos;
    private int silencers;
    private int smoke, smokeSynced;
    private boolean manualOn, powered;
    private RedstoneMode redstoneMode = RedstoneMode.HIGH;
    private int throttle = -1;
    private double rpm;
    private int producedPerTick;
    private double fuelRate;
    private int viewers;
    private boolean overheatLock;
    private int rampTicks;
    private int energy, extractedLastTick, extractedThisTick;
    private double starter = -1;
    private int guiStarterPct = 100;
    private int burnedMb;
    private double fuelDebt;
    private double exhaustEff = 1;
    private int syncTimer;
    private int guiFeMax;
    private boolean guiPolluting;
    private long energySent;
    private boolean onHeavy, stoppedOnHeavy;
    private int heavyTimer, lightFlush;
    private double steamDebt;
    private boolean partsChecked;
    // upstream 1.5.0: dual fuel (W50 gas mode), the oil loop (W50, ship engine), fuel shortfall
    private boolean onGas;
    private double pilotDebt;
    private int gasStarved;
    private int oilOutThisSecond, oilFlow, oilThisTick, oilInThisTick;
    private long oilTick, oilInTick;
    private boolean oilCirculating = true;
    private int firingTicks;
    private static final int OIL_PRIME_TICKS = 2400;
    private double fuelShare = 1;
    private float fanAngle, fanAnglePrev;
    @Nullable
    private Object sound;      // client: the GensetSoundController
    private final GensetExhaustHandler exhaust = new GensetExhaustHandler();

    private final FluidTank fuel = new Tank(16000) {
        @Override
        public boolean canFillFluidType(FluidStack s) { return isFuel(s); }
    };
    private final FluidTank heavy = new Tank(64000) {
        @Override
        public boolean canFillFluidType(FluidStack s) { return acceptsHeavyFuel(type, s); }
    };
    private final FluidTank cold = new Tank(4000) {
        @Override
        public boolean canFillFluidType(FluidStack s) { return ModFluids.isWater(s.getFluid()); }
    };
    private final FluidTank hot = new Tank(4000);
    private final FluidTank gas = new Tank(64000) {
        @Override
        public boolean canFillFluidType(FluidStack s) { return acceptsGas(type(), s); }
    };

    public TileGensetController() {}

    public TileGensetController(MachineType type) { setType(type); }

    private void setType(MachineType t) {
        this.type = t;
        if (this.maintenance == null) this.maintenance = new Maintenance(t);
    }

    /** the tanks' sizes for this engine (also before the first tick: generated sites fill them at once) */
    public void sizeTanks() {
        if (type() == null) return;
        int cap = type.fuelTankSize(Config.FUEL_TANK);
        if (fuel.getCapacity() != cap) fuel.setCapacity(cap);
        if (heavy.getCapacity() != 2 * cap) heavy.setCapacity(2 * cap);
        if (gas.getCapacity() != 2 * cap) gas.setCapacity(2 * cap);
        int water = Math.max(4000, coolantFlow() * 20);
        if (cold.getCapacity() != water) {
            cold.setCapacity(water);
            hot.setCapacity(water);
        }
    }

    public MachineType type() {
        if (this.type == null && this.world != null && this.world.getBlockState(this.pos).getBlock() instanceof FormedPartBlock)
            setType(((FormedPartBlock) this.world.getBlockState(this.pos).getBlock()).type);
        return this.type;
    }

    private class Tank extends FluidTank {
        Tank(int capacity) { super(capacity); }

        @Override
        protected void onContentsChanged() { markDirty(); }
    }

    // ---- ports: what the port cells hand out (TileFormedPart.getCapability)

    public final IEnergyStorage energyPort = new IEnergyStorage() {
        @Override
        public int receiveEnergy(int maxReceive, boolean simulate) {
            if (!starterOn() || maxReceive <= 0 || type().airStart() && !Config.AIR_FROM_FE) return 0;
            if (starter < 0) starter = starterCapacity();
            int r = (int) Math.min(maxReceive, Math.floor(starterCapacity() - starter));
            if (r <= 0) return 0;
            if (!simulate) {
                starter += r;
                markDirty();
            }
            return r;
        }

        @Override
        public int extractEnergy(int maxExtract, boolean simulate) {
            int e = Math.min(energy, maxExtract);
            if (!simulate) {
                energy -= e;
                extractedThisTick += e;
            }
            return e;
        }

        @Override
        public int getEnergyStored() { return energy; }

        @Override
        public int getMaxEnergyStored() { return bufferSize(); }

        @Override
        public boolean canExtract() { return true; }

        @Override
        public boolean canReceive() { return starterOn() && (!type().airStart() || Config.AIR_FROM_FE) && starter < starterCapacity(); }
    };

    public final IFluidHandler fuelPort = new IFluidHandler() {
        @Override
        public IFluidTankProperties[] getTankProperties() {
            return new IFluidTankProperties[]{new FluidTankProperties(fuel.getFluid(), fuel.getCapacity(), true, false),
                    new FluidTankProperties(heavy.getFluid(), type().kind == MachineType.Kind.MARINE ? heavy.getCapacity() : 0, true, false)};
        }

        @Override
        public int fill(FluidStack s, boolean doFill) {
            if (s == null) return 0;
            if (Maintenance.isLubricant(s)) {
                int n = maintenance().fillOil(s, doFill);
                if (n > 0 && doFill) markDirty();
                return n;
            }
            if (fuel.canFillFluidType(s)) return fuel.fill(s, doFill);
            return heavy.canFillFluidType(s) ? heavy.fill(s, doFill) : 0;
        }

        @Nullable
        @Override
        public FluidStack drain(FluidStack s, boolean doDrain) { return null; }

        @Nullable
        @Override
        public FluidStack drain(int m, boolean doDrain) { return null; }
    };

    public final IFluidHandler oilPort = new IFluidHandler() {
        @Override
        public IFluidTankProperties[] getTankProperties() {
            return new IFluidTankProperties[]{new FluidTankProperties(type().oilLoop() ? usedOil(maintenance().takeOil(Integer.MAX_VALUE, false)) : null,
                    maintenance().sumpMb(), true, type().oilLoop())};
        }

        @Override
        public int fill(FluidStack s, boolean doFill) {
            int n = fillLoopOil(s, doFill);
            if (n > 0 && doFill) markDirty();
            return n;
        }

        @Nullable
        @Override
        public FluidStack drain(FluidStack s, boolean doDrain) { return type().oilLoop() ? oilOutPort.drain(s, doDrain) : null; }

        @Nullable
        @Override
        public FluidStack drain(int m, boolean doDrain) { return type().oilLoop() ? oilOutPort.drain(m, doDrain) : null; }
    };

    @Nullable
    private static FluidStack usedOil(int mb) {
        Fluid f = FluidRegistry.getFluid("used_engine_oil");
        return f == null || mb <= 0 ? null : new FluidStack(f, mb);
    }

    /** 1.12.2 port: oil back from the loop, at most twice the circulation need per tick on an oil-loop engine (so two engines on one return line both get theirs) */
    private int fillLoopOil(FluidStack s, boolean doFill) {
        if (!type().oilLoop() || s == null) return maintenance().fillOil(s, doFill);
        long now = world == null ? 0 : world.getTotalWorldTime();
        if (now != oilInTick) {
            oilInTick = now;
            oilInThisTick = 0;
        }
        int cap = Math.max(0, 2 * oilLoopNeed() - oilInThisTick);
        if (cap <= 0) return 0;
        int n = maintenance().fillOil(s.amount > cap ? new FluidStack(s, cap) : s, doFill);
        if (doFill) oilInThisTick += n;
        return n;
    }

    /** used oil out to the lube separator / back in through the oil port (upstream 1.5.0 oil loop) */
    public final IFluidHandler oilOutPort = new IFluidHandler() {
        @Override
        public IFluidTankProperties[] getTankProperties() {
            return new IFluidTankProperties[]{new FluidTankProperties(usedOil(state != EngineState.OFF ? maintenance().takeOil(Integer.MAX_VALUE, false) : 0),
                    maintenance().sumpMb(), true, true)};
        }

        @Override
        public int fill(FluidStack s, boolean doFill) {
            int n = fillLoopOil(s, doFill);
            if (n > 0 && doFill) markDirty();
            return n;
        }

        @Nullable
        @Override
        public FluidStack drain(FluidStack s, boolean doDrain) {
            return s != null && s.getFluid() != null && "used_engine_oil".equals(s.getFluid().getName()) ? drain(s.amount, doDrain) : null;
        }

        @Nullable
        @Override
        public FluidStack drain(int m, boolean doDrain) {
            // 1.12.2 port: the engine's own oil pump gives at most twice the circulation it needs per tick, so two engines
            // on one return line both circulate (the first pump each tick took the line's whole budget and the other broke)
            long now = world == null ? 0 : world.getTotalWorldTime();
            if (now != oilTick) {
                oilTick = now;
                oilThisTick = 0;
            }
            int n = state != EngineState.OFF ? maintenance().takeOil(Math.min(m, Math.max(0, 2 * oilLoopNeed() - oilThisTick)), doDrain) : 0;
            if (n <= 0) return null;
            if (doDrain) {
                oilThisTick += n;
                oilOutThisSecond += n;
                markDirty();
            }
            return usedOil(n);
        }
    };

    public final IFluidHandler heavyPort = fillOnly(heavy);
    /** upstream setGasSurplusOnly: a dual-fuel engine on a site's gas header takes only the gas nobody else on the line wants */
    private boolean gasSurplusOnly;

    public void setGasSurplusOnly(boolean on) {
        gasSurplusOnly = on;
        markDirty();
    }

    public final IFluidHandler gasPort = new GasPort();

    private final class GasPort implements IFluidHandler, com.jambonbeurre78.mdg.pipe.SurplusSink {
        private final IFluidHandler in = fillOnly(gas);

        @Override
        public boolean surplusOnly() { return gasSurplusOnly; }

        @Override
        public IFluidTankProperties[] getTankProperties() { return in.getTankProperties(); }

        @Override
        public int fill(FluidStack s, boolean doFill) { return in.fill(s, doFill); }

        @Nullable
        @Override
        public FluidStack drain(FluidStack s, boolean doDrain) { return null; }

        @Nullable
        @Override
        public FluidStack drain(int max, boolean doDrain) { return null; }
    }

    public static final int AIR_PER_START = 2000;

    /** compressed air into the starting-air bottles (air-start engines) */
    public final IFluidHandler airPort = new IFluidHandler() {
        @Override
        public IFluidTankProperties[] getTankProperties() { return new IFluidTankProperties[]{new FluidTankProperties(null, 6000, true, false)}; }

        @Override
        public int fill(FluidStack s, boolean doFill) {
            if (!type().airStart() || s == null || s.getFluid() != com.jambonbeurre78.mdg.registry.ModFluids.COMPRESSED_AIR) return 0;
            if (starter < 0) starter = starterCapacity();
            int room = (int) Math.floor((starterCapacity() - starter) / starterPerMb());
            int n = Math.max(0, Math.min(room, s.amount));
            if (doFill && n > 0) {
                starter += n * starterPerMb();
                markDirty();
            }
            return n;
        }

        @Nullable
        @Override
        public FluidStack drain(FluidStack s, boolean doDrain) { return null; }

        @Nullable
        @Override
        public FluidStack drain(int m, boolean doDrain) { return null; }
    };

    private double starterPerMb() { return (double) starterDraw() * Math.max(1, crankTicks()) / AIR_PER_START; }

    private static IFluidHandler fillOnly(FluidTank tank) {
        return new IFluidHandler() {
            @Override
            public IFluidTankProperties[] getTankProperties() { return tank.getTankProperties(); }

            @Override
            public int fill(FluidStack s, boolean doFill) { return tank.fill(s, doFill); }

            @Nullable
            @Override
            public FluidStack drain(FluidStack s, boolean doDrain) { return null; }

            @Nullable
            @Override
            public FluidStack drain(int m, boolean doDrain) { return null; }
        };
    }

    public final IFluidHandler coldPort = new IFluidHandler() {
        @Override
        public IFluidTankProperties[] getTankProperties() { return cold.getTankProperties(); }

        @Override
        public int fill(FluidStack s, boolean doFill) { return cold.fill(s, doFill); }

        @Nullable
        @Override
        public FluidStack drain(FluidStack s, boolean doDrain) { return null; }

        @Nullable
        @Override
        public FluidStack drain(int m, boolean doDrain) { return null; }
    };

    public final IFluidHandler hotPort = new IFluidHandler() {
        @Override
        public IFluidTankProperties[] getTankProperties() { return hot.getTankProperties(); }

        @Override
        public int fill(FluidStack s, boolean doFill) { return 0; }

        @Nullable
        @Override
        public FluidStack drain(FluidStack s, boolean doDrain) { return hot.drain(s, doDrain); }

        @Nullable
        @Override
        public FluidStack drain(int m, boolean doDrain) { return hot.drain(m, doDrain); }
    };

    // ---- geometry

    private MachineData data() { return MachineData.get(type()); }

    private EnumFacing facing() {
        IBlockState s = this.world.getBlockState(this.pos);
        return s.getBlock() instanceof FormedPartBlock ? s.getValue(FormedPartBlock.FACING) : EnumFacing.NORTH;
    }

    private BlockPos origin() { return Multiblock.origin(this.pos, facing(), data().controller); }

    private BlockPos world(BlockPos local) { return Multiblock.toWorld(origin(), facing(), local); }

    public Vec3d engineCenter() {
        BlockPos o = origin();
        double lx = data().cx - 0.5, lz = data().cz - 0.5, wx, wz;
        switch (facing()) {
            case EAST: wx = -lz; wz = lx; break;
            case SOUTH: wx = -lx; wz = -lz; break;
            case WEST: wx = lz; wz = -lx; break;
            default: wx = lx; wz = lz;
        }
        return new Vec3d(o.getX() + 0.5 + wx, o.getY() + data().cy, o.getZ() + 0.5 + wz);
    }

    public BlockPos outletWorld() { return data().outlet == null ? this.pos.up() : world(data().outlet); }

    // ---- fuels

    private boolean isFuel(FluidStack s) { return acceptsFuel(type(), s); }

    public static boolean acceptsFuel(MachineType type, @Nullable FluidStack s) {
        if (s == null || s.getFluid() == null) return false;
        List<String> list = type.kind == MachineType.Kind.DIESEL ? Config.DIESEL_FUELS : Config.MACHINE_FUELS.get(type);
        return FuelTable.allows(type.kind, s) && (Config.listed(list == null ? type.defaultFuels() : list, s.getFluid().getName()) || tagFuels(type).contains(s.getFluid().getName()));
    }

    /** upstream's fuel tags (data/.../tags/fluid/fuels): accepted on top of the config list, so the gas turbines burn the platform's own gas */
    private static List<String> tagFuels(MachineType type) {
        if (type.kind == MachineType.Kind.TURBINE && type != MachineType.HELI) return java.util.Arrays.asList("dry_gas", "compressed_gas", "natural_gas");
        if (type.kind == MachineType.Kind.DIESEL) return java.util.Arrays.asList("gas_oil", "kerosene");
        return java.util.Collections.emptyList();
    }

    public static boolean acceptsGas(MachineType type, @Nullable FluidStack s) {
        return type.dualFuel() && s != null && s.getFluid() != null && FuelTable.allows(type.kind, s) && Config.listed(Config.W50_GAS, s.getFluid().getName());
    }

    public static boolean acceptsHeavyFuel(MachineType type, @Nullable FluidStack s) {
        return type.kind == MachineType.Kind.MARINE && s != null && s.getFluid() != null && FuelTable.allows(type.kind, s)
                && Config.listed(Config.HEAVY_FUELS, s.getFluid().getName());
    }

    public boolean isFuelFluid(Fluid f) { return isFuel(new FluidStack(f, 1)); }

    public static int ratedFe(MachineType t) {
        Integer fe = Config.FE_MAX.get(t);
        return (int) Math.min(53687091L, Math.round((fe == null ? t.defaultFe : fe) * Config.POWER_MULTIPLIER));
    }

    private int feMax() { return ratedFe(type()); }

    private int coolantFlow() { return (int) Math.max(Config.COOLANT_FLOW, Math.round(Config.COOLANT_FLOW * feMax() / 16384.0)); }

    private int bufferSize() { return feMax() * 20; }

    private static boolean empty(FluidTank t) { return t.getFluidAmount() <= 0; }

    // ---- the tick

    @Override
    public void update() {
        if (this.world.isRemote) {
            clientTick();
            return;
        }
        if (type() == null) return;
        if (!this.partsChecked) completeParts();

        sizeTanks();

        EngineState before = state;
        int notchBefore = notch;
        double ambient = ambient();
        if (Double.isNaN(temperature)) temperature = ambient;
        if (this.world.getTotalWorldTime() % 10 == 0) pollRedstone();

        boolean signal = redstoneMode == RedstoneMode.HIGH ? powered : redstoneMode == RedstoneMode.LOW && !powered;
        boolean wantRun = (manualOn || signal) && !overheatLock && maintenance().broken() == null;
        boolean hasFuel = !empty(fuel) || onHeavy && !empty(heavy);
        extractedLastTick = extractedThisTick;
        extractedThisTick = 0;
        stateTicks++;

        switch (state) {
            case OFF:
                load = 0;
                notch = 0;
                onHeavy = false;
                onGas = false;
                if (wantRun && !empty(fuel) && starterReady()) setState(EngineState.CRANKING);
                break;
            case CRANKING:
                useStarter();
                if (!hasFuel || !wantRun) setState(EngineState.OFF);
                else if (stateTicks >= crankTicks()) setState(EngineState.STARTING);
                break;
            case STARTING:
                if (!hasFuel || !wantRun) setState(EngineState.STOPPING);
                else if (stateTicks >= Math.max(1, type.startTicks - type.crankTicks())) setState(EngineState.IDLE);
                break;
            case IDLE:
            case RUNNING:
                if (type.kind == MachineType.Kind.MARINE) marineFuelSwitch(wantRun);
                if (!hasFuel || !wantRun && lightFlush <= 0) {
                    stoppedOnHeavy = onHeavy && !hasFuel;
                    setState(EngineState.STOPPING);
                } else {
                    double raw = Math.min(1.0, (double) demand() / feMax());
                    if (throttle >= 0) raw = Math.min(raw, throttle / 100.0);
                    load += (raw - load) * LOAD_ALPHA;
                    setting += ((throttle >= 0 ? throttle / 100.0 : load) - setting) * LOAD_ALPHA;
                    int n = type.nextNotch(notch, setting);
                    if (n > notch) rampTicks = notch == 0 ? type.rampUpTicks : 20;
                    notch = n;
                    EngineState s = notch == 0 ? EngineState.IDLE : EngineState.RUNNING;
                    if (s != state) {
                        state = s;
                        stateTicks = 0;
                    }
                }
                break;
            case STOPPING:
                load = 0;
                notch = 0;
                if (stateTicks >= type.shutdownTicks) setState(EngineState.OFF);
                break;
        }
        if (rampTicks > 0) rampTicks--;

        boolean firing = firing();
        fuelRate = 0;
        if (!firing) fuelShare = 1;
        if (firing) burnFuel();
        tickRpm();
        boolean accelerating = state == EngineState.STARTING || rampTicks > 0;
        net.minecraft.world.WorldServer ws = (net.minecraft.world.WorldServer) this.world;
        exhaust.tick(ws, outletWorld(), firing, smokeLoad(), accelerating);
        exhaustEff = exhaust.efficiency();
        smoke = com.jambonbeurre78.mdg.exhaust.ExhaustStackBlock.smokeFor(firing, smokeLoad(), accelerating);
        if (ws.getTotalWorldTime() % 20 == 0) burnedMb = 0;      // ponytail: the original posts an ExhaustEmissionEvent here; no 1.12 listener
        BlockPos st = exhaust.firstStack();
        if (!Objects.equals(st, stackPos)) {
            stackPos = st;
            sync();
        }
        if (exhaust.silencers() != silencers) {
            silencers = exhaust.silencers();
            sync();
        }

        producedPerTick = 0;
        if (state == EngineState.IDLE || state == EngineState.RUNNING) {
            double heater = onHeavy ? 0.97 : 1.0;
            int produced = (int) Math.round(feMax() * load * exhaustEff * thermalFactor() * heater * fuelShare);
            producedPerTick = Math.min(produced, bufferSize() - energy);
            if (starterOn()) chargeStarter(starterDraw() * 0.25);
            energy = Math.min(bufferSize(), energy + produced);
        }
        pushEnergy();
        if (type == MachineType.TURBINE) makeSteam(firing);
        pushHotWater();
        tickTemperature(ambient, firing);
        if (type.oilLoop() && ws.getTotalWorldTime() % 20 == 0) {
            oilCirculating = oilOutThisSecond >= oilLoopNeed() * 20;
            oilFlow = oilOutThisSecond / 20;
            oilOutThisSecond = 0;
        }
        firingTicks = firing ? firingTicks + 1 : 0;
        if (firing) {
            // 1.12.2 port: 2 minutes to prime the oil loop after a start (the lube separators need power from the running plant)
            Maintenance.Part part = maintenance().tick(load, temperature, ws.rand, type.oilLoop() && !oilCirculating && firingTicks > OIL_PRIME_TICKS);
            if (part != null) breakDown(ws, part);
        }

        if (state != before || notch != notchBefore || smoke != smokeSynced) sync();
        else if (++syncTimer >= (viewers > 0 ? 4 : 40)) sync();
        markDirty();
    }

    /** an older or damaged machine missing parts in its air cells gets them back */
    private void completeParts() {
        this.partsChecked = true;
        EnumFacing f = facing();
        for (MachineData.Cell c : data().cells) {
            BlockPos p = world(c.local);
            if (!this.world.isBlockLoaded(p) || !this.world.isAirBlock(p)) continue;
            FormedPartBlock part = ModBlocks.part(type, c.module);
            TileFormedPart.PENDING.set(c.index);
            try {
                this.world.setBlockState(p, part.getDefaultState().withProperty(FormedPartBlock.FACING, f), 3);
            } finally {
                TileFormedPart.PENDING.remove();
            }
        }
    }

    private void breakDown(net.minecraft.world.WorldServer ws, Maintenance.Part part) {
        setState(EngineState.STOPPING);
        Vec3d c = engineCenter();
        ws.playSound(null, c.x, c.y, c.z, SoundEvents.BLOCK_ANVIL_LAND, SoundCategory.BLOCKS, 1f, 0.5f);
        ws.playSound(null, c.x, c.y, c.z, SoundEvents.ENTITY_GENERIC_EXPLODE, SoundCategory.BLOCKS, 1f, 0.6f);
        ws.spawnParticle(EnumParticleTypes.SMOKE_LARGE, c.x, c.y + 1, c.z, 30, 1.0, 0.6, 1.0, 0.02);
        ITextComponent msg = new TextComponentTranslation("message.mekanismdieselgenerators.broken",
                new TextComponentTranslation("machine.mekanismdieselgenerators." + type.id()),
                new TextComponentTranslation(part.item().getTranslationKey() + ".name"));
        for (EntityPlayer p : ws.playerEntities) if (p.getDistanceSq(c.x, c.y, c.z) < 48 * 48) p.sendMessage(msg);
        sync();
    }

    private void setState(EngineState s) {
        state = s;
        stateTicks = 0;
        if (s == EngineState.OFF || s == EngineState.STOPPING) {
            load = 0;
            setting = 0;
            notch = 0;
            rampTicks = 0;
            heavyTimer = 0;
            lightFlush = 0;
        }
        if (s == EngineState.IDLE) stoppedOnHeavy = false;
    }

    private int crankTicks() {
        boolean slow = type.radiatorCooled() && temperature < 20 || stoppedOnHeavy;
        return slow ? type.crankTicks() * 2 : type.crankTicks();
    }

    public int oilLoopNeed() { return Math.max(1, maintenance().sumpMb() / 320); }

    public boolean oilCirculating() { return oilCirculating; }

    public int oilFlow() { return oilFlow; }

    public boolean onGas() { return onGas; }

    public FluidTank gasTank() { return gas; }

    /** fuel share burnt at idle (upstream 1.5.0: per engine) */
    public double idleFuel() { return type() == MachineType.W50 ? 0.03 : type() == MachineType.TURBINE ? 0.06 : 0.15; }

    private void marineFuelSwitch(boolean wantRun) {
        heavyTimer++;
        if (type.dualFuel()) {
            if (wantRun && !onGas && heavyTimer >= 1200 && !empty(gas) && !empty(fuel)) {
                onGas = true;
                onHeavy = false;
            }
            if (onGas && (empty(gas) && gasStarved++ > 100 || empty(fuel) || !wantRun)) onGas = false;
            if (!empty(gas)) gasStarved = 0;
            if (onGas) return;
        }
        if (wantRun) {
            if (!onHeavy && heavyTimer >= 1200 && !empty(heavy)) onHeavy = true;
            if (onHeavy && empty(heavy)) onHeavy = false;
            lightFlush = 0;
        } else if (onHeavy && !empty(fuel)) {
            onHeavy = false;
            lightFlush = 200;         // flush the heavy fuel out on light fuel before stopping
        } else if (lightFlush > 0) {
            lightFlush--;
        }
    }

    private void makeSteam(boolean firing) {
        if (!firing || empty(cold)) return;
        Fluid steam = steamFluid();
        if (steam == null) return;
        double share = 0.15 + 0.85 * Math.max(load, setting);
        steamDebt += feMax() * share * 0.15 / 10.0;
        int mb = Math.min((int) steamDebt, cold.getFluidAmount());
        if (mb <= 0) return;
        int room = hot.fill(new FluidStack(steam, mb), false);
        if (room <= 0) return;
        cold.drain(room, true);
        hot.fill(new FluidStack(steam, room), true);
        steamDebt = Math.min(1000, steamDebt - room);
    }

    @Nullable
    private static Fluid steamFluid() {
        for (String name : Config.STEAM_FLUIDS) {
            Fluid f = FluidRegistry.getFluid(name);
            if (f != null) return f;
        }
        return null;
    }

    private void tickRpm() {
        int[] nr = type.notchRpm;
        double k = 0.06, target;
        switch (state) {
            case CRANKING:
                target = type.crankRpm();
                break;
            case STARTING: {
                double f = Math.min(1.0, (double) stateTicks / Math.max(1, type.startTicks - type.crankTicks()));
                target = type.crankRpm() + (nr[0] * 1.15 - type.crankRpm()) * Math.min(1.0, f * 1.6);
                if (f > 0.7) target = nr[0];
                break;
            }
            case IDLE:
            case RUNNING:
                target = nr[Math.min(notch, nr.length - 1)];
                break;
            case STOPPING:
                target = 0;
                k = 0.02;
                break;
            default:
                target = 0;
                k = 0.1;
        }
        rpm += (target - rpm) * k;
        if (rpm < 1 && target == 0) rpm = 0;
    }

    private double efficiency() {
        Double eff = Config.EFFICIENCY.get(type);
        return eff == null ? type.defaultEfficiency : eff;
    }

    private void burnFuel() {
        if (onGas) {
            burnGas();
            return;
        }
        FluidTank tank = onHeavy ? heavy : fuel;
        double share = idleFuel() + (1 - idleFuel()) * Math.max(load, setting);
        if (type.fixedFuelRate()) {
            Double max = Config.FUEL_MAX.get(type);
            fuelRate = (max == null ? type.defaultFuel : max) * share * Config.POWER_MULTIPLIER * FuelEnergy.fixedRateFactor(tank.getFluid(), type.kind);
        } else {
            double e = FuelEnergy.of(tank.getFluid()) * efficiency() * FuelTable.efficiency(tank.getFluid(), type.kind);
            fuelRate = feMax() / Math.max(1.0, e) * share;
        }
        fuelRate *= Config.FUEL_MULTIPLIER;
        fuelDebt += fuelRate;
        int mb = (int) fuelDebt;
        if (mb <= 0) return;
        FluidStack drained = tank.drain(mb, true);
        int got = drained == null ? 0 : drained.amount;
        if (got < mb && tank == heavy && !empty(fuel)) {
            FluidStack more = fuel.drain(mb - got, true);
            if (more != null) got += more.amount;
        }
        burnedMb += got;
        fuelDebt -= mb;
        if (got < mb) fuelDebt = 0;
        fuelShare = (double) got / mb;
    }

    /** gas mode: 99 % of the energy from gas, a 1 % diesel pilot; short gas is made up from heavy / light fuel */
    private void burnGas() {
        double share = idleFuel() + (1 - idleFuel()) * Math.max(load, setting);
        double fe = feMax() * share;
        double gasRate = fe * 0.99 / Math.max(1, FuelEnergy.of(gas.getFluid()) * efficiency() * FuelTable.efficiency(gas.getFluid(), type.kind));
        double pilotRate = fe * 0.01 / Math.max(1, FuelEnergy.of(fuel.getFluid()) * efficiency() * FuelTable.efficiency(fuel.getFluid(), type.kind));
        gasRate *= Config.FUEL_MULTIPLIER;
        pilotRate *= Config.FUEL_MULTIPLIER;
        fuelRate = gasRate + pilotRate;
        fuelDebt += gasRate;
        pilotDebt += pilotRate;
        int mb = (int) fuelDebt;
        if (mb > 0) {
            FluidStack d = gas.drain(mb, true);
            int got = d == null ? 0 : d.amount;
            burnedMb += got;
            fuelDebt -= mb;
            double share2 = 1;
            if (got < mb) {
                fuelDebt = 0;
                double feShort = fe * 0.99 * (mb - got) / mb, made = 0;
                for (FluidTank t : new FluidTank[]{heavy, fuel}) {
                    if (feShort - made <= 1e-6 || empty(t)) continue;
                    double e = FuelEnergy.of(t.getFluid()) * efficiency() * FuelTable.efficiency(t.getFluid(), type.kind);
                    if (e <= 0) continue;
                    FluidStack l = t.drain((int) Math.ceil((feShort - made) / e * Config.FUEL_MULTIPLIER), true);
                    if (l == null) continue;
                    burnedMb += l.amount;
                    fuelRate += l.amount;
                    made += Math.min(feShort - made, l.amount * e / Config.FUEL_MULTIPLIER);
                }
                share2 = (fe * 0.99 - feShort + made) / (fe * 0.99);
            }
            fuelShare = Math.max(0, Math.min(1, share2));
        }
        int pm = (int) pilotDebt;
        if (pm > 0) {
            fuel.drain(pm, true);
            pilotDebt -= pm;
        }
    }

    private void pollRedstone() {
        boolean p = false;
        for (MachineData.Cell c : data().cells) {          // upstream 1.5.0: any cell takes the signal
            if (this.world.isBlockPowered(world(c.local))) {
                p = true;
                break;
            }
        }
        // the signal going off (HIGH) / on (LOW) also clears a manual start
        if (p != powered && (redstoneMode == RedstoneMode.HIGH && !p || redstoneMode == RedstoneMode.LOW && p)) manualOn = false;
        powered = p;
    }

    // ---- energy

    @Nullable
    private MachineData.Port port(MachineData.PortKind kind) {
        for (MachineData.Port p : data().ports) if (p.kind == kind) return p;
        return null;
    }

    @Nullable
    private <T> T neighbourCap(net.minecraftforge.common.capabilities.Capability<T> cap, MachineData.Port p) {
        EnumFacing face = Multiblock.toWorld(facing(), p.face);
        BlockPos target = world(p.local).offset(face);
        if (!this.world.isBlockLoaded(target)) return null;
        TileEntity te = this.world.getTileEntity(target);
        return te != null && te.hasCapability(cap, face.getOpposite()) ? te.getCapability(cap, face.getOpposite()) : null;
    }

    @Nullable
    private IEnergyStorage feTarget() {
        MachineData.Port p = port(MachineData.PortKind.FE);
        if (p == null) return null;
        EnumFacing face = Multiblock.toWorld(facing(), p.face);
        return com.jambonbeurre78.mdg.compat.gt.GtEnergy.target(this.world, world(p.local).offset(face), face.getOpposite());     // FE, or GregTech EU
    }

    private int shaftDemand;
    private long shaftDemandTick = -100;

    /** a petrol unit's output shaft (Create) asks for this much FE per tick: counts as load even before the buffer has any */
    public void shaftDemand(int fe) {
        shaftDemand = fe;
        shaftDemandTick = world.getTotalWorldTime();
    }

    private int demand() {
        IEnergyStorage t = feTarget();
        int d = world.getTotalWorldTime() - shaftDemandTick <= 2 ? Math.max(extractedLastTick, shaftDemand) : extractedLastTick;
        if (t != null && t.canReceive()) d += t.receiveEnergy(feMax(), true);
        return d;
    }

    private void pushEnergy() {
        if (energy <= 0) return;
        IEnergyStorage t = feTarget();
        if (t == null || !t.canReceive()) return;
        int sent = t.receiveEnergy(Math.min(energy, feMax()), false);
        energy -= sent;
        energySent += sent;
    }

    private void pushHotWater() {
        if (empty(hot)) return;
        MachineData.Port p = port(MachineData.PortKind.HOT);
        if (p == null) p = port(MachineData.PortKind.STEAM);
        if (p == null) return;
        IFluidHandler h = neighbourCap(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, p);
        if (h == null) return;
        FluidStack offer = hot.drain(Math.max(2 * coolantFlow(), 100), false);
        if (offer == null) return;
        int accepted = h.fill(offer, true);
        if (accepted > 0) hot.drain(accepted, true);
    }

    private int starterDraw() { return Math.max(20, feMax() / 50); }

    public int starterCapacity() { return Math.max(1000, starterDraw() * Math.max(1, crankTicks()) * 3); }

    private boolean starterOn() { return Config.STARTER_ENERGY && !type().shaftOutput(); }

    private boolean starterReady() {
        if (!starterOn()) return true;
        if (starter < 0) starter = starterCapacity();
        return starter >= (double) starterDraw() * Math.max(1, crankTicks());
    }

    private void useStarter() {
        if (!starterOn()) return;
        if (starter < 0) starter = starterCapacity();
        starter = Math.max(0, starter - starterDraw());
    }

    private void chargeStarter(double fe) {
        if (type().airStart()) return;
        if (starter < 0) starter = starterCapacity();
        starter = Math.min(starterCapacity(), starter + fe);
    }

    public void fillStarter() {
        starter = starterCapacity();
        markDirty();
    }

    public int starterPercent() {
        if (this.world != null && this.world.isRemote) return guiStarterPct;
        return starter < 0 || !starterOn() ? 100 : (int) Math.round(100.0 * starter / Math.max(1, starterCapacity()));
    }

    // ---- heat

    private double ambient() {
        if (this.world.provider.doesWaterVaporize()) return 60;
        float t = this.world.getBiome(this.pos).getDefaultTemperature();
        return t >= 0.8f ? 20 + (t - 0.8) * (50 / 3.0) : 20 + (t - 0.8) * 37.5;
    }

    private void tickTemperature(double ambient, boolean firing) {
        if (type.isTurbine()) {
            double egt = firing ? 380 + 320 * Math.max(load, setting) : ambient;
            temperature += (egt - temperature) / (firing ? 60.0 : 400.0);
            return;
        }
        double heat = firing ? FULL_LOAD_RISE * (0.15 + 0.85 * load) : 0;
        double loss = firing ? PASSIVE_LOSS * Math.max(0, temperature - THERMOSTAT_C) : PASSIVE_LOSS * (temperature - ambient);
        double dT = (heat - loss) / RADIATOR_TAU;
        if (type.radiatorCooled()) {
            double fan = Math.max(0, Math.min(1, (temperature - 88) / 5));
            dT -= fan * (temperature - ambient) / RADIATOR_TAU;
        }
        double open = Math.max(0, Math.min(1, (temperature - THERMOSTAT_C) / 10));
        int maxFlow = coolantFlow();
        int flow = (int) Math.min(Math.round(maxFlow * open), (long) cold.getFluidAmount());
        if (flow > 0) {
            boolean inHot = cold.getFluid() != null && cold.getFluid().getFluid() == ModFluids.HOT_WATER;
            double tin = inHot ? HOT_WATER_C : WATER_IN_C;
            Fluid out = temperature >= 60 ? ModFluids.HOT_WATER : FluidRegistry.WATER;
            if (!empty(hot) && hot.getFluid().getFluid() != out) hot.setFluid(new FluidStack(out, hot.getFluidAmount()));
            int room = hot.fill(new FluidStack(out, flow), false);
            if (room > 0) {
                cold.drain(room, true);
                hot.fill(new FluidStack(out, room), true);
                dT -= (double) room / maxFlow * 4 * (temperature - tin) / RADIATOR_TAU;
            }
        }
        temperature += dT;
        if (temperature >= 110 && (firing || state == EngineState.CRANKING)) {
            overheatLock = true;
            setState(EngineState.STOPPING);
        } else if (overheatLock && temperature < 90) {
            overheatLock = false;
        }
    }

    private double thermalFactor() {
        if (type.isTurbine()) return 1;
        if (temperature > 100) return Math.max(0, 1 - (temperature - 100) / 10);
        return temperature >= 75 && temperature <= 90 ? 1.03 : 1;
    }

    public double smokeLoad() {
        if (type().isTurbine() || Double.isNaN(temperature)) return load;
        double c = Math.max(0, Math.min(1, (70 - temperature) / 50));
        return Math.max(0, Math.min(1, load * (1 - 0.25 * (1 - c)) + 0.45 * c));
    }

    // ---- player side

    public Maintenance maintenance() {
        if (maintenance == null) setType(type());
        return maintenance;
    }

    public boolean service(net.minecraft.item.ItemStack stack) {
        if (!maintenance().service(stack)) return false;
        markDirty();
        sync();
        return true;
    }

    public void toggleManual(EntityPlayer player) {
        manualOn = !manualOn;
        player.sendStatusMessage(new TextComponentTranslation(manualOn ? "message.mekanismdieselgenerators.start" : "message.mekanismdieselgenerators.stop"), true);
        markDirty();
        sync();
    }

    public void setManual(boolean on) {
        manualOn = on;
        markDirty();
        sync();
    }

    public void cycleRedstone() {
        redstoneMode = redstoneMode.next();
        markDirty();
        sync();
    }

    public void setThrottle(int t) {
        throttle = Math.max(-1, Math.min(100, t));
        markDirty();
        sync();
    }

    public void addViewer() {
        viewers++;
        sync();
    }

    public void removeViewer() { viewers = Math.max(0, viewers - 1); }

    public int comparatorLevel() { return empty(fuel) ? 0 : 1 + (int) (14.0 * fuel.getFluidAmount() / fuel.getCapacity()); }

    public List<ITextComponent> statusLines() {
        List<ITextComponent> l = new ArrayList<>();
        String p = "status.mekanismdieselgenerators.";
        l.add(new TextComponentTranslation(p + "header", new TextComponentTranslation("machine.mekanismdieselgenerators." + type().id()),
                new TextComponentTranslation(p + "state." + state.name().toLowerCase(Locale.ROOT))));
        l.add(new TextComponentTranslation(p + "notch", type.notches().get(notch), String.format(Locale.ROOT, "%.0f", load * 100)));
        l.add(new TextComponentTranslation(p + "fuel", empty(fuel) ? new TextComponentTranslation(p + "empty") : new TextComponentString(fuel.getFluid().getLocalizedName()),
                fuel.getFluidAmount(), fuel.getCapacity()));
        l.add(new TextComponentTranslation(p + "energy", energy, bufferSize(), feMax()));
        l.add(new TextComponentTranslation(p + "temperature", String.format(Locale.ROOT, "%.1f", Double.isNaN(temperature) ? 20 : temperature)));
        l.add(new TextComponentTranslation(p + "coolant", cold.getFluidAmount(), hot.getFluidAmount()));
        l.add(new TextComponentTranslation(p + "exhaust", String.format(Locale.ROOT, "%.0f", exhaustEff * 100),
                new TextComponentTranslation(p + (exhaust.polluting() ? "polluting" : "clean"))));
        l.add(new TextComponentTranslation(p + "oil", String.format(Locale.ROOT, "%.0f", maintenance().oilWithLoop() * 100)));
        if (maintenance().broken() != null)
            l.add(new TextComponentTranslation(p + "broken", new TextComponentTranslation(maintenance().broken().item().getTranslationKey() + ".name")));
        String issue = issue();
        if (issue != null && !issue.equals("broken")) {
            ITextComponent t = new TextComponentTranslation("issue.mekanismdieselgenerators." + issue);
            t.getStyle().setColor(TextFormatting.GOLD);
            l.add(t);
        }
        return l;
    }

    @Nullable
    public String issue() {
        if (maintenance().broken() != null) return "broken";
        if (overheatLock) return "overheated";
        boolean lightFuel = !empty(fuel), heavyFuel = onHeavy && !empty(heavy);
        if (!lightFuel && !heavyFuel) return "no_fuel";
        if (state == EngineState.OFF) {
            boolean signal = redstoneMode == RedstoneMode.HIGH ? powered : redstoneMode == RedstoneMode.LOW && !powered;
            if (!manualOn && !signal) return "stopped";
            if (starterOn() && starterPercent() < 34) return type.kind == MachineType.Kind.MARINE ? "no_air" : "starter_empty";
        }
        if (firing() && !type.isTurbine()) {
            if (hot.getCapacity() > 0 && hot.getFluidAmount() >= hot.getCapacity() * 0.95) return "hot_full";
            if (!type.radiatorCooled() && empty(cold)) return "no_water";
        }
        if (state == EngineState.IDLE && stateTicks > 100 && load < 0.02) return type.shaftOutput() ? "no_shaft_load" : "no_load";
        return maintenance().oilWithLoop() < 0.15 ? "low_oil" : null;
    }

    // ---- getters (GUI, sound, smoke, compat)

    public EngineState engineState() { return state; }
    public boolean firing() { return state == EngineState.STARTING || state == EngineState.IDLE || state == EngineState.RUNNING; }
    public int notch() { return notch; }
    public int stateTicks() { return stateTicks; }
    public double rpm() { return rpm; }
    public double load() { return load; }
    public double temperature() { return temperature; }
    public int producedPerTick() { return producedPerTick; }
    public double fuelRate() { return fuelRate; }
    public int guiFeMax() { return guiFeMax; }
    public int maxPower() { return feMax(); }
    public int energyStored() { return energy; }
    public int energyCapacity() { return guiFeMax * 20; }
    public double exhaustEfficiency() { return exhaustEff; }
    public boolean exhaustPolluting() { return guiPolluting; }
    public FluidTank fuelTank() { return fuel; }
    public FluidTank coldTank() { return cold; }
    public FluidTank hotTank() { return hot; }
    public FluidTank heavyTank() { return heavy; }
    public boolean onHeavy() { return onHeavy; }
    public boolean overheated() { return overheatLock; }
    public boolean manualOn() { return manualOn; }
    public boolean powered() { return powered; }
    public RedstoneMode redstoneMode() { return redstoneMode; }
    public int throttle() { return throttle; }
    public long energySent() { return energySent; }
    @Nullable
    public BlockPos stackPos() { return stackPos; }
    public int silencers() { return silencers; }

    public double kw() { return guiFeMax <= 0 ? 0 : (double) type().ratedKw * producedPerTick / guiFeMax; }

    @SideOnly(Side.CLIENT)
    public float fanAngle(float partial) { return fanAnglePrev + (fanAngle - fanAnglePrev) * partial; }

    private void clientTick() {
        stateTicks++;
        if (type() == null) return;
        fanAnglePrev = fanAngle;
        int[] nr = type.notchRpm;
        fanAngle += (float) (40.0 * rpm / Math.max(1, nr[nr.length - 1]));
        if (fanAngle > 3600f) {
            fanAngle -= 3600f;
            fanAnglePrev -= 3600f;
        }
        sound = com.jambonbeurre78.mdg.client.ClientHooks.engineSound(this, sound);
        com.jambonbeurre78.mdg.client.ClientHooks.engineSmoke(this.world, stackPos, guiFeMax, type.isTurbine(), smoke);
    }

    private void stopSound() {
        if (this.world != null && this.world.isRemote && sound != null) com.jambonbeurre78.mdg.client.ClientHooks.stopEngineSound(sound);
        sound = null;
    }

    @Override
    public void invalidate() {
        super.invalidate();
        stopSound();
    }

    @Override
    public void onChunkUnload() {
        super.onChunkUnload();
        stopSound();
    }

    // ---- save + sync

    /** send the engine state to the players watching this chunk (no block update: that would re-render the chunk) */
    private void sync() {
        syncTimer = 0;
        smokeSynced = smoke;
        if (!(this.world instanceof net.minecraft.world.WorldServer)) return;
        PlayerChunkMapEntry e = ((net.minecraft.world.WorldServer) this.world).getPlayerChunkMap().getEntry(this.pos.getX() >> 4, this.pos.getZ() >> 4);
        if (e != null) e.sendPacket(getUpdatePacket());
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        if (type() == null) return tag;
        tag.setString("machine", type.id());
        tag.setString("state", state.name());
        tag.setInteger("notch", notch);
        tag.setInteger("stateTicks", stateTicks);
        tag.setDouble("load", load);
        if (!Double.isNaN(temperature)) tag.setDouble("temp", temperature);
        if (stackPos != null) tag.setLong("stack", stackPos.toLong());
        tag.setInteger("silencers", silencers);
        tag.setInteger("smoke", smoke);
        tag.setInteger("redstone", redstoneMode.ordinal());
        tag.setInteger("throttle", throttle);
        tag.setBoolean("manual", manualOn);
        if (gasSurplusOnly) tag.setBoolean("GasSurplusOnly", true);
        tag.setBoolean("powered", powered);
        tag.setBoolean("overheat", overheatLock);
        tag.setInteger("energy", energy);
        tag.setDouble("fuelDebt", fuelDebt);
        tag.setTag("fuel", fuel.writeToNBT(new NBTTagCompound()));
        tag.setTag("cold", cold.writeToNBT(new NBTTagCompound()));
        tag.setTag("hot", hot.writeToNBT(new NBTTagCompound()));
        tag.setTag("heavy", heavy.writeToNBT(new NBTTagCompound()));
        tag.setTag("gas", gas.writeToNBT(new NBTTagCompound()));
        tag.setBoolean("gasOn", onGas);
        tag.setBoolean("oilLoop", oilCirculating);
        tag.setInteger("oilFlow", oilFlow);
        tag.setBoolean("heavyOn", onHeavy);
        tag.setBoolean("stoppedOnHeavy", stoppedOnHeavy);
        tag.setInteger("heavyTimer", heavyTimer);
        tag.setDouble("starter", starter);
        tag.setLong("energySent", energySent);
        maintenance().save(tag);
        // the GUI's live numbers (read only by the client)
        if (this.world != null && !this.world.isRemote) {
            guiFeMax = feMax();
            guiPolluting = exhaust.polluting();
        }
        tag.setDouble("rpm", rpm);
        tag.setInteger("produced", producedPerTick);
        tag.setDouble("fuelRate", fuelRate);
        tag.setInteger("feMax", guiFeMax);
        tag.setDouble("exhaustEff", exhaustEff);
        tag.setBoolean("polluting", guiPolluting);
        tag.setInteger("starterGui", starterPercent());
        return tag;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        MachineType t = MachineType.byId(tag.getString("machine"));
        if (t != null) setType(t);
        try {
            state = EngineState.valueOf(tag.getString("state"));
        } catch (IllegalArgumentException e) {
            state = EngineState.OFF;
        }
        notch = tag.getInteger("notch");
        stateTicks = tag.getInteger("stateTicks");
        load = tag.getDouble("load");
        temperature = tag.hasKey("temp") ? tag.getDouble("temp") : Double.NaN;
        stackPos = tag.hasKey("stack") ? BlockPos.fromLong(tag.getLong("stack")) : null;
        silencers = tag.getInteger("silencers");
        smoke = tag.getInteger("smoke");
        redstoneMode = RedstoneMode.byOrdinal(tag.hasKey("redstone") ? tag.getInteger("redstone") : 1);
        throttle = tag.hasKey("throttle") ? tag.getInteger("throttle") : -1;
        manualOn = tag.getBoolean("manual");
        gasSurplusOnly = tag.getBoolean("GasSurplusOnly");
        powered = tag.getBoolean("powered");
        overheatLock = tag.getBoolean("overheat");
        energy = tag.getInteger("energy");
        fuelDebt = tag.getDouble("fuelDebt");
        if (tag.hasKey("fuel")) fuel.readFromNBT(tag.getCompoundTag("fuel"));
        if (tag.hasKey("cold")) cold.readFromNBT(tag.getCompoundTag("cold"));
        if (tag.hasKey("hot")) hot.readFromNBT(tag.getCompoundTag("hot"));
        if (tag.hasKey("heavy")) heavy.readFromNBT(tag.getCompoundTag("heavy"));
        if (tag.hasKey("gas")) gas.readFromNBT(tag.getCompoundTag("gas"));
        onGas = tag.getBoolean("gasOn");
        oilCirculating = !tag.hasKey("oilLoop") || tag.getBoolean("oilLoop");
        oilFlow = tag.getInteger("oilFlow");
        onHeavy = tag.getBoolean("heavyOn");
        stoppedOnHeavy = tag.getBoolean("stoppedOnHeavy");
        heavyTimer = tag.getInteger("heavyTimer");
        starter = tag.hasKey("starter") ? tag.getDouble("starter") : -1;
        energySent = tag.getLong("energySent");
        if (maintenance != null) maintenance.load(tag);
        rpm = tag.getDouble("rpm");
        producedPerTick = tag.getInteger("produced");
        fuelRate = tag.getDouble("fuelRate");
        guiFeMax = tag.getInteger("feMax");
        exhaustEff = tag.hasKey("exhaustEff") ? tag.getDouble("exhaustEff") : 1;
        guiPolluting = tag.getBoolean("polluting");
        guiStarterPct = tag.hasKey("starterGui") ? tag.getInteger("starterGui") : 100;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public AxisAlignedBB getRenderBoundingBox() { return new AxisAlignedBB(this.pos).grow(24); }

    public enum EngineState { OFF, CRANKING, STARTING, IDLE, RUNNING, STOPPING }
}
