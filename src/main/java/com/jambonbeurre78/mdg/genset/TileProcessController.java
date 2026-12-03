package com.jambonbeurre78.mdg.genset;

import com.jambonbeurre78.mdg.Config;
import com.jambonbeurre78.mdg.machines.TileMachine;
import com.jambonbeurre78.mdg.registry.ModFluids;
import net.minecraft.block.Block;
import net.minecraft.block.BlockBush;
import net.minecraft.block.BlockLeaves;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Items;
import net.minecraft.item.*;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.server.management.PlayerChunkMapEntry;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.oredict.OreDictionary;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.List;

/**
 * The controller of the two process multiblocks: the biogas digester (compostable items + water + FE -> methane, a
 * slow digestion) and the packaged cooling tower (hot water -> cold water, faster with its fan powered).
 * Modified for the 1.12.2 port: the Create three-phase motors it also drives in the original are not on 1.12; 1.12 has
 * no composter, so compost chances come from the item's kind. Based on Mekanism Diesel Generators by JambonBeurre78
 * (Apache-2.0).
 */
public class TileProcessController extends TileFormedPart implements ITickable {
    public static final int ENERGY_CAP = 20000;
    private MachineType type;
    private final TileMachine.Battery energy = new TileMachine.Battery(ENERGY_CAP) {
        @Override
        public int receiveEnergy(int max, boolean sim) {
            int r = super.receiveEnergy(max, sim);
            if (r > 0 && !sim) markDirty();
            return r;
        }
    };
    private final ItemStackHandler items = new ItemStackHandler(1) {
        @Override
        public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            return compostChance(stack) > 0 ? super.insertItem(slot, stack, simulate) : stack;
        }

        @Override
        protected void onContentsChanged(int slot) { markDirty(); }
    };
    private final FluidTank water = tank(8000, FluidRegistry.WATER), gas = tank(8000, null), hot = tank(8000, ModFluids.HOT_WATER), cold = tank(8000, FluidRegistry.WATER);
    public final net.minecraftforge.energy.IEnergyStorage energyIn = energy;
    public final IItemHandler itemPort = items;
    public final IFluidHandler fluidIn = TileMachine.oneWay(water, true, false), gasOut = TileMachine.oneWay(gas, false, true),
            hotIn = TileMachine.oneWay(hot, true, false), coldOut = TileMachine.oneWay(cold, false, true),
            coldIn = TileMachine.oneWay(cold, true, false), hotOut = TileMachine.oneWay(hot, false, true);
    // three-phase motors (Create drive end, see compat/create/MotorDriveTile)
    private int motorFe, motorAge = 1000;
    private float motorRpm, motorStress, motorCap, windingC = 25, coolerShare = 1;
    private boolean motorStalled, tripped, rsStop;
    private double pending, gasFrac, rateNow;
    private int feedTimer, viewers, syncTimer;
    private boolean working, powered;
    /** cooling tower: make-up water replaces what evaporates (generated sites, upstream setMakeUp) */
    private boolean makeUp;

    public void setMakeUp(boolean on) {
        makeUp = on;
        markDirty();
    }

    public TileProcessController() {}

    public TileProcessController(MachineType type) {
        this.type = type;
        sizeBattery();
    }

    private void sizeBattery() {
        if (type != null && type.isMotor()) energy.resize(Math.max(ENERGY_CAP, motorMaxFe(type) * 20));
    }

    /** FE/t at full load: 75 kW (medium), 370 kW, 5 MW (synchronous); upstream defaults */
    public static int motorMaxFe(MachineType t) { return t == MachineType.MOTOR_M ? 3511 : t == MachineType.MOTOR_XL ? 234057 : 17320; }

    public static double motorEfficiency(MachineType t) { return t == MachineType.MOTOR_M ? 0.954 : t == MachineType.MOTOR_XL ? 0.975 : 0.953; }

    private FluidTank tank(int cap, @Nullable Fluid only) {
        return new FluidTank(cap) {
            @Override
            public boolean canFillFluidType(FluidStack s) { return only == null || s != null && s.getFluid() == only; }

            @Override
            protected void onContentsChanged() { markDirty(); }
        };
    }

    public MachineType type() {
        if (type == null && world != null && world.getBlockState(pos).getBlock() instanceof FormedPartBlock)
            type = ((FormedPartBlock) world.getBlockState(pos).getBlock()).type;
        return type == null ? MachineType.DIGESTER : type;
    }

    /** share of an item that rots into methane (1.12 has no composter table: by kind, as vanilla 1.14+ does) */
    public static float compostChance(ItemStack stack) {
        if (stack.isEmpty()) return 0;
        Item item = stack.getItem();
        if (item == Items.CAKE || item == Items.PUMPKIN_PIE) return 1.0f;
        if (item == Items.BREAD || item == Items.COOKIE || item == Items.BAKED_POTATO) return 0.85f;
        if (item == Items.WHEAT || item == Items.CARROT || item == Items.POTATO || item == Items.BEETROOT || item == Items.APPLE || item == Items.MELON
                || item == Items.NETHER_WART || item == Items.REEDS || item == Items.SPECKLED_MELON || item == Items.POISONOUS_POTATO) return 0.65f;
        if (item instanceof ItemSeeds || item == Items.MELON_SEEDS || item == Items.PUMPKIN_SEEDS || item == Items.BEETROOT_SEEDS) return 0.3f;
        if (item instanceof ItemBlock) {
            Block b = ((ItemBlock) item).getBlock();
            if (b instanceof BlockLeaves || b instanceof BlockBush) return 0.3f;
            if (b == net.minecraft.init.Blocks.PUMPKIN || b == net.minecraft.init.Blocks.MELON_BLOCK || b == net.minecraft.init.Blocks.CACTUS
                    || b == net.minecraft.init.Blocks.VINE || b == net.minecraft.init.Blocks.WATERLILY) return 0.5f;
            if (b == net.minecraft.init.Blocks.HAY_BLOCK) return 0.85f;
        }
        if (item instanceof ItemFood) return 0.65f;
        for (int id : OreDictionary.getOreIDs(stack)) {
            String n = OreDictionary.getOreName(id);
            if (n.startsWith("crop") || n.startsWith("food") || n.startsWith("listAll")) return 0.65f;
            if (n.startsWith("seed") || n.startsWith("treeSapling") || n.startsWith("treeLeaves")) return 0.3f;
        }
        return 0;
    }

    public static Fluid methaneFluid() {
        for (String s : Config.METHANE_FLUIDS) {
            Fluid f = FluidRegistry.getFluid(s);
            if (f != null) return f;
        }
        return ModFluids.METHANE;
    }

    @Nullable
    private BlockPos origin() {
        IBlockState st = world.getBlockState(pos);
        return st.getBlock() instanceof FormedPartBlock ? Multiblock.origin(pos, st.getValue(FormedPartBlock.FACING), MachineData.get(type()).controller) : null;
    }

    private void push(MachineData.PortKind kind, FluidTank tank, int max) {
        if (tank.getFluidAmount() <= 0) return;
        BlockPos o = origin();
        if (o == null) return;
        EnumFacing facing = world.getBlockState(pos).getValue(FormedPartBlock.FACING);
        for (MachineData.Port p : MachineData.get(type()).ports) {
            if (p.kind != kind) continue;
            EnumFacing face = Multiblock.toWorld(facing, p.face);
            BlockPos target = Multiblock.toWorld(o, facing, p.local).offset(face);
            if (!world.isBlockLoaded(target)) continue;
            TileEntity te = world.getTileEntity(target);
            if (te == null || !te.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, face.getOpposite())) continue;
            IFluidHandler h = te.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, face.getOpposite());
            FluidStack offer = tank.drain(max, false);
            if (offer == null) return;
            int n = h.fill(offer, true);
            if (n > 0) tank.drain(n, true);
        }
    }

    @Override
    public void update() {
        if (world.isRemote) return;
        boolean wasWorking = working;
        if (type().isMotor()) tickMotor();
        else if (type() == MachineType.DIGESTER) tickDigester();
        else tickTower();
        if (wasWorking != working || ++syncTimer >= (viewers > 0 ? 4 : 40)) sync();
    }

    private void tickDigester() {
        int fe = Config.DIGESTER_FE, perItem = Config.DIGESTER_METHANE_PER_ITEM, waterPerItem = Config.DIGESTER_WATER_PER_ITEM;
        ItemStack in = items.getStackInSlot(0);
        if (++feedTimer >= 10) {
            feedTimer = 0;
            if (!in.isEmpty() && water.getFluidAmount() >= waterPerItem && pending < 4000) {
                float chance = compostChance(in);
                items.extractItem(0, 1, false);
                water.drain(waterPerItem, true);
                pending += perItem * chance;
            }
        }
        powered = energy.getEnergyStored() >= fe;
        working = false;
        rateNow = 0;
        if (pending > 0.001 && powered && gas.getFluidAmount() < gas.getCapacity()) {
            double rate = Math.min(pending, pending / (Config.DIGESTER_SECONDS * 20.0) + 0.005);
            pending -= rate;
            gasFrac += rate;
            int whole = (int) gasFrac;
            if (whole > 0) {
                gasFrac -= whole;
                gas.fill(new FluidStack(gas.getFluidAmount() <= 0 ? methaneFluid() : gas.getFluid().getFluid(), whole), true);
            }
            energy.use(fe);
            working = true;
            rateNow = rate;
        }
        push(MachineData.PortKind.GASOUT, gas, 1000);
    }

    private void tickTower() {
        int fe = Config.SMALL_TOWER_FE, max = Config.SMALL_TOWER_FLOW;
        powered = energy.getEnergyStored() >= fe;
        int flow = powered ? max : max / 4;                 // no power: natural draught
        int move = Math.min(flow, Math.min(hot.getFluidAmount(), cold.getCapacity() - cold.getFluidAmount()));
        working = move > 0;
        rateNow = move;
        if (move > 0) {
            hot.drain(move, true);
            cold.fill(new FluidStack(FluidRegistry.WATER, makeUp ? move : (int) Math.round(move * (1 - Config.TOWER_EVAPORATION))), true);
            if (powered) energy.use(fe);
        }
        push(MachineData.PortKind.COLD, cold, max * 2);
    }

    // ---- motors

    /** FE for the drive end this tick (0 when tripped or stopped by redstone) */
    public int drawMotorEnergy(int want) {
        if (tripped || rsStop) return 0;
        int n = Math.min(Math.min(want, motorMaxFe(type()) * 5), energy.getEnergyStored());
        if (n > 0) energy.use(n);
        return n;
    }

    public boolean motorEnabled() { return !tripped && !rsStop; }

    public void motorReport(int fe, float rpm, float stress, float cap, boolean stalled) {
        motorFe = fe;
        motorRpm = rpm;
        motorStress = stress;
        motorCap = cap;
        motorStalled = stalled && fe > 0;
        motorAge = 0;
    }

    private void tickMotor() {
        MachineType t = type();
        if (world.getTotalWorldTime() % 10 == 0) {
            BlockPos o = origin();
            boolean p = false;
            if (o != null) {
                EnumFacing f = world.getBlockState(pos).getValue(FormedPartBlock.FACING);
                for (MachineData.Cell c : MachineData.get(t).cells) if (world.isBlockPowered(Multiblock.toWorld(o, f, c.local))) { p = true; break; }
            }
            rsStop = p;
        }
        if (++motorAge > 40) motorReport(0, 0, 0, 0, false);
        float i = motorStalled ? 5 : (float) motorFe / motorMaxFe(t);
        float cooling = 1 + 2 * Math.min(1, Math.abs(motorRpm) / 256);
        if (t == MachineType.MOTOR_XL) cooling *= coolXl(i);
        windingC += 0.035416666f * i * i - 4.1666668e-4f * (windingC - 25) * cooling;
        if (!tripped && windingC >= 155) {
            tripped = true;
            world.playSound(null, pos, net.minecraft.init.SoundEvents.BLOCK_LEVER_CLICK, net.minecraft.util.SoundCategory.BLOCKS, 1, 0.6f);
        } else if (tripped && windingC < 100) tripped = false;          // 1.12.2: the protection resets itself once cool
        working = motorFe > 0;
        powered = energy.getEnergyStored() > 0;
        rateNow = motorFe;
    }

    /** synchronous motor: cooling water through the winding (cold in, hot out); short of water it runs hotter */
    private float coolXl(float load) {
        boolean turning = Math.abs(motorRpm) > 1 || motorStalled;
        int want = turning ? (int) Math.ceil(200 * Math.max(0.1f, Math.min(1, load))) : 0;
        int move = Math.min(want, Math.min(cold.getFluidAmount(), hot.getCapacity() - hot.getFluidAmount()));
        if (move > 0) {
            cold.drain(move, true);
            hot.fill(new FluidStack(ModFluids.HOT_WATER, move), true);
        }
        push(MachineData.PortKind.HOT, hot, Math.max(want, 1000) * 2);
        coolerShare = want == 0 ? 1 : (float) move / want;
        return 0.2f + 0.8f * coolerShare;
    }

    /** /mdg fuel: a full battery (and cooling water) */
    public void demoFill() {
        energy.set(energy.getMaxEnergyStored());
        cold.fill(new FluidStack(FluidRegistry.WATER, cold.getCapacity()), true);
        markDirty();
    }

    public int motorFe() { return motorFe; }
    public float motorRpm() { return motorRpm; }
    public float motorStress() { return motorStress; }
    public float motorCapacity() { return motorCap; }
    public float windingC() { return windingC; }
    public boolean tripped() { return tripped; }
    public boolean stalled() { return motorStalled; }
    public boolean redstoneStop() { return rsStop; }
    public float coolerShare() { return coolerShare; }

    // ---- GUI / status

    public int energyStored() { return energy.getEnergyStored(); }
    public int energyCap() { return energy.getMaxEnergyStored(); }
    public ItemStack feedStack() { return items.getStackInSlot(0); }
    public ItemStackHandler items() { return items; }

    public ItemStack takeFeed() {
        ItemStack s = items.getStackInSlot(0).copy();
        items.setStackInSlot(0, ItemStack.EMPTY);
        return s;
    }

    public FluidTank waterTank() { return water; }
    public FluidTank gasTank() { return gas; }
    public FluidTank hotTank() { return hot; }
    public FluidTank coldTank() { return cold; }
    public double pending() { return pending; }
    public boolean working() { return working; }
    public boolean powered() { return powered; }
    public double rateNow() { return rateNow; }

    public void addViewer() {
        viewers++;
        sync();
    }

    public void removeViewer() { viewers = Math.max(0, viewers - 1); }

    public List<ITextComponent> statusLines() {
        String k = "gui.mekanismdieselgenerators.process.";
        if (type().isMotor())
            return Collections.singletonList(new TextComponentTranslation(k + "motor.status", motorFe, Math.round(motorRpm), Math.round(motorStress),
                    Math.round(motorCap), energy.getEnergyStored()));
        if (type() == MachineType.DIGESTER)
            return Collections.singletonList(new TextComponentTranslation(k + "digester.status", feedStack().getCount(), water.getFluidAmount(), (int) pending,
                    gas.getFluidAmount(), energy.getEnergyStored()));
        return Collections.singletonList(new TextComponentTranslation(k + "cooltower.status", hot.getFluidAmount(), cold.getFluidAmount(), (int) rateNow,
                energy.getEnergyStored()));
    }

    private void sync() {
        syncTimer = 0;
        if (!(world instanceof WorldServer)) return;
        PlayerChunkMapEntry e = ((WorldServer) world).getPlayerChunkMap().getEntry(pos.getX() >> 4, pos.getZ() >> 4);
        if (e != null) e.sendPacket(getUpdatePacket());
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setString("machine", type().id());
        tag.setInteger("Energy", energy.getEnergyStored());
        tag.setTag("Items", items.serializeNBT());
        tag.setTag("Water", water.writeToNBT(new NBTTagCompound()));
        tag.setTag("Gas", gas.writeToNBT(new NBTTagCompound()));
        tag.setTag("Hot", hot.writeToNBT(new NBTTagCompound()));
        tag.setTag("Cold", cold.writeToNBT(new NBTTagCompound()));
        if (makeUp) tag.setBoolean("MakeUp", true);
        tag.setDouble("Pending", pending);
        tag.setDouble("GasFrac", gasFrac);
        tag.setBoolean("Working", working);
        tag.setBoolean("Powered", powered);
        tag.setDouble("Rate", rateNow);
        if (type().isMotor()) {
            tag.setInteger("MotorFe", motorFe);
            tag.setFloat("MotorRpm", motorRpm);
            tag.setFloat("MotorStress", motorStress);
            tag.setFloat("MotorCap", motorCap);
            tag.setFloat("Winding", windingC);
            tag.setFloat("Cooler", coolerShare);
            tag.setBoolean("Tripped", tripped);
            tag.setBoolean("Stalled", motorStalled);
            tag.setBoolean("RsStop", rsStop);
        }
        return tag;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        MachineType t = MachineType.byId(tag.getString("machine"));
        if (t != null) type = t;
        sizeBattery();
        energy.set(tag.getInteger("Energy"));
        if (tag.hasKey("Items")) items.deserializeNBT(tag.getCompoundTag("Items"));
        water.readFromNBT(tag.getCompoundTag("Water"));
        gas.readFromNBT(tag.getCompoundTag("Gas"));
        hot.readFromNBT(tag.getCompoundTag("Hot"));
        cold.readFromNBT(tag.getCompoundTag("Cold"));
        makeUp = tag.getBoolean("MakeUp");
        pending = tag.getDouble("Pending");
        gasFrac = tag.getDouble("GasFrac");
        working = tag.getBoolean("Working");
        powered = tag.getBoolean("Powered");
        rateNow = tag.getDouble("Rate");
        motorFe = tag.getInteger("MotorFe");
        motorRpm = tag.getFloat("MotorRpm");
        motorStress = tag.getFloat("MotorStress");
        motorCap = tag.getFloat("MotorCap");
        windingC = tag.hasKey("Winding") ? tag.getFloat("Winding") : 25;
        coolerShare = tag.hasKey("Cooler") ? tag.getFloat("Cooler") : 1;
        tripped = tag.getBoolean("Tripped");
        motorStalled = tag.getBoolean("Stalled");
        rsStop = tag.getBoolean("RsStop");
    }
}
