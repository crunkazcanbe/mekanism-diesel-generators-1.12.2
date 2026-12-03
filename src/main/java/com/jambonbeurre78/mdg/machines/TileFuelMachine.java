package com.jambonbeurre78.mdg.machines;

import com.jambonbeurre78.mdg.genset.Multiblock;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.inventory.InventoryHelper;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.server.management.PlayerChunkMapEntry;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.EnergyStorage;
import net.minecraftforge.energy.IEnergyStorage;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.FluidTankProperties;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import net.minecraftforge.items.CapabilityItemHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.ItemStackHandler;

import javax.annotation.Nullable;
import java.util.*;

/**
 * A fuel machine's brain (cell 0): runs batches (inputs + FE over its time -> outputs), sped up by Mekanism speed
 * upgrades (and their energy cost cut by energy upgrades), pushes outputs out of the ports set to them; every port can
 * be set to input, an output, or off. The pumpjack draws crude from the deposit under it.
 * Modified for the 1.12.2 port: Mekanism CE upgrade items by name; based on Mekanism Diesel Generators by
 * JambonBeurre78 (Apache-2.0).
 */
public class TileFuelMachine extends TileFuelPart implements ITickable {
    public static final int TANK = 16000, ENERGY_CAP = 1000000, PUSH = 1000, MODE_OFF = -2, MODE_IN = -1, MAX_UPGRADES = 8;
    private static final ResourceLocation SPEED_UPGRADE = new ResourceLocation("mekanism", "speedupgrade"),
            ENERGY_UPGRADE = new ResourceLocation("mekanism", "energyupgrade");
    private FuelSpec spec;
    private final Battery energy = new Battery(ENERGY_CAP);
    private final List<FluidTank> ins = new ArrayList<>(), outs = new ArrayList<>();
    private ItemStackHandler items, upgrades;
    private int[] modes;
    private int progress, viewers, syncTimer;
    private boolean working, wasWorking;
    private String status = "idle";
    private float deposit = -1;
    private final Map<Integer, IFluidHandler> fluidViews = new HashMap<>();
    // client
    public float animAngle, animSpeed, animAnglePrev;
    @Nullable
    Object soundState;

    public final IEnergyStorage energyIn = new IEnergyStorage() {
        @Override
        public int receiveEnergy(int max, boolean sim) { return energy.receiveEnergy(max, sim); }

        @Override
        public int extractEnergy(int max, boolean sim) { return 0; }

        @Override
        public int getEnergyStored() { return energy.getEnergyStored(); }

        @Override
        public int getMaxEnergyStored() { return energy.getMaxEnergyStored(); }

        @Override
        public boolean canExtract() { return false; }

        @Override
        public boolean canReceive() { return true; }
    };

    /** built lazily: the spec comes from the block, which a tile made from NBT only learns once it has a world */
    public FuelSpec spec() {
        if (spec == null) {
            String id = world != null && world.getBlockState(pos).getBlock() instanceof BlockFuelMachine
                    ? ((BlockFuelMachine) world.getBlockState(pos).getBlock()).id() : pendingId != null ? pendingId : "refinery";
            init(FuelSpec.of(id));
        }
        return spec;
    }

    @Nullable
    private String pendingId;

    private void init(FuelSpec s) {
        spec = s;
        for (FuelSpec.FluidIn in : s.fluidIns) ins.add(new FluidTank(TANK) {
            @Override
            public boolean canFillFluidType(FluidStack f) { return in.accepts(f); }

            @Override
            protected void onContentsChanged() { markDirty(); }
        });
        for (int i = 0; i < s.fluidOuts.size(); i++) outs.add(new FluidTank(TANK) {
            @Override
            protected void onContentsChanged() { markDirty(); }
        });
        modes = new int[s.ports.size()];
        for (int i = 0; i < modes.length; i++) modes[i] = s.ports.get(i).out;
        items = new ItemStackHandler(2) {
            @Override
            public boolean isItemValid(int slot, ItemStack stack) { return slot == 0 && spec.itemIn != null && spec.itemIn.accepts(stack); }

            @Override
            public ItemStack insertItem(int slot, ItemStack stack, boolean sim) { return isItemValid(slot, stack) ? super.insertItem(slot, stack, sim) : stack; }

            @Override
            protected void onContentsChanged(int slot) { markDirty(); }
        };
        upgrades = new ItemStackHandler(2) {
            @Override
            public boolean isItemValid(int slot, ItemStack stack) { return isUpgrade(slot, stack); }

            @Override
            public ItemStack insertItem(int slot, ItemStack stack, boolean sim) { return isItemValid(slot, stack) ? super.insertItem(slot, stack, sim) : stack; }

            @Override
            public int getSlotLimit(int slot) { return MAX_UPGRADES; }

            @Override
            protected void onContentsChanged(int slot) {
                applyUpgrades();
                markDirty();
                sync();
            }
        };
    }

    public static boolean isUpgrade(int slot, ItemStack stack) {
        return !stack.isEmpty() && (slot == 0 ? SPEED_UPGRADE : ENERGY_UPGRADE).equals(stack.getItem().getRegistryName());
    }

    // ---- upgrades: 8 speed = 10x faster (100x energy per tick), 8 energy = 10x less energy, bigger buffer

    public ItemStackHandler upgradeHandler() {
        spec();
        return upgrades;
    }

    public int speedUpgrades() { return Math.min(MAX_UPGRADES, upgradeHandler().getStackInSlot(0).getCount()); }

    public int energyUpgrades() { return Math.min(MAX_UPGRADES, upgradeHandler().getStackInSlot(1).getCount()); }

    public int ticksPerBatch() { return Math.max(1, (int) Math.round(spec().ticks / Math.pow(10, speedUpgrades() / 8.0))); }

    public int fePerTick() { return Math.max(1, (int) Math.ceil(spec().fePerTick * Math.pow(10, (2 * speedUpgrades() - energyUpgrades()) / 8.0))); }

    public int energyCapacity() { return (int) Math.min(Integer.MAX_VALUE, Math.round(ENERGY_CAP * Math.pow(10, energyUpgrades() / 8.0))); }

    private void applyUpgrades() {
        energy.resize(energyCapacity());
        progress = Math.min(progress, ticksPerBatch() - 1);
    }

    // ---- getters

    /** /mdg fuel: a full battery, every input tank full of its first known fluid, the item input stocked (testing) */
    public void demoFill() {
        FuelSpec s = spec();
        energy.set(energy.getMaxEnergyStored());
        for (int i = 0; i < s.fluidIns.size() && i < ins.size(); i++)
            for (String n : s.fluidIns.get(i).accepted) {
                net.minecraftforge.fluids.Fluid f = net.minecraftforge.fluids.FluidRegistry.getFluid(n);
                if (f != null) {
                    ins.get(i).fill(new FluidStack(f, ins.get(i).getCapacity()), true);
                    break;
                }
            }
        if (s.itemIn != null && items.getStackInSlot(0).isEmpty())
            for (String a : s.itemIn.accepted) {
                net.minecraft.item.Item it = a.startsWith("ore:") ? null : net.minecraft.item.Item.getByNameOrId(a);
                if (a.startsWith("ore:") && !net.minecraftforge.oredict.OreDictionary.getOres(a.substring(4)).isEmpty())
                    it = net.minecraftforge.oredict.OreDictionary.getOres(a.substring(4)).get(0).getItem();
                if (it != null) {
                    items.setStackInSlot(0, new ItemStack(it, 64));
                    break;
                }
            }
        markDirty();
    }

    public List<FluidTank> inputs() { spec(); return ins; }
    public List<FluidTank> outputs() { spec(); return outs; }
    public ItemStackHandler itemHandler() { spec(); return items; }
    public ItemStack itemIn() { return itemHandler().getStackInSlot(0); }
    public ItemStack itemOut() { return itemHandler().getStackInSlot(1); }
    public int energyStored() { return energy.getEnergyStored(); }
    public int energyCap() { return energy.getMaxEnergyStored(); }
    public double progress() { return (double) progress / ticksPerBatch(); }
    public boolean working() { return working; }
    public float deposit() { return deposit; }
    public String status() { return status; }

    public int mode(int port) {
        spec();
        return port >= 0 && port < modes.length ? modes[port] : MODE_OFF;
    }

    public List<Integer> modeChoices() {
        List<Integer> l = new ArrayList<>();
        l.add(MODE_IN);
        for (int i = 0; i < outputs().size(); i++) l.add(i);
        if (spec().itemOut != null) l.add(FuelSpec.ITEM_OUT);
        l.add(MODE_OFF);
        return l;
    }

    public void cyclePort(int port, boolean back) {
        spec();
        if (port < 0 || port >= modes.length) return;
        List<Integer> c = modeChoices();
        int i = Math.max(0, c.indexOf(modes[port]));
        modes[port] = c.get(Math.floorMod(i + (back ? -1 : 1), c.size()));
        markDirty();
        sync();
        if (world != null && !world.isRemote) {
            BlockPos cell = Multiblock.toWorld(pos, facing(), spec.ports.get(port).cell);
            world.notifyNeighborsOfStateChange(cell, getBlockType(), false);
        }
    }

    private EnumFacing facing() {
        IBlockState s = world.getBlockState(pos);
        return s.getBlock() instanceof BlockFuelMachine ? s.getValue(BlockFuelMachine.FACING) : EnumFacing.NORTH;
    }

    public void addViewer() {
        viewers++;
        sync();
    }

    public void removeViewer() { viewers = Math.max(0, viewers - 1); }

    // ---- tick

    @Override
    public void update() {
        if (world.isRemote) {
            clientTick();
            return;
        }
        spec();
        if (spec.pumpsOil() && deposit < 0) deposit = OilDeposit.richness(world, pos);
        String why = check();
        working = why == null;
        if (working) {
            energy.use(fePerTick());
            if (++progress >= ticksPerBatch()) {
                progress = 0;
                finish();
            }
            status = "running";
        } else {
            status = why;
        }
        push();
        if (working != wasWorking || ++syncTimer >= (viewers > 0 ? 4 : 40)) {
            wasWorking = working;
            sync();
        }
    }

    @Nullable
    private String check() {
        if (spec.pumpsOil() && deposit <= 0) return "no_deposit";
        for (int i = 0; i < ins.size(); i++) if (ins.get(i).getFluidAmount() < spec.fluidIns.get(i).amount) return "no_input";
        if (spec.itemIn != null && items.getStackInSlot(0).getCount() < spec.itemIn.count) return "no_input";
        for (int i = 0; i < outs.size(); i++) {
            FuelSpec.FluidOut o = spec.fluidOuts.get(i);
            if (outs.get(i).fill(new FluidStack(o.fluid(), o.amount), false) < o.amount) return "output_full";
        }
        if (spec.itemOut != null) {
            ItemStack out = items.getStackInSlot(1);
            if (!out.isEmpty() && (out.getItem() != spec.itemOut.item.get() || out.getCount() + spec.itemOut.count > out.getMaxStackSize())) return "output_full";
        }
        return energy.getEnergyStored() < fePerTick() ? "no_power" : null;
    }

    private void finish() {
        for (int i = 0; i < ins.size(); i++) ins.get(i).drain(spec.fluidIns.get(i).amount, true);
        if (spec.itemIn != null) items.extractItem(0, spec.itemIn.count, false);
        for (int i = 0; i < outs.size(); i++) {
            FuelSpec.FluidOut o = spec.fluidOuts.get(i);
            int amount = spec.pumpsOil() ? Math.max(1, Math.round(o.amount * deposit)) : o.amount;
            outs.get(i).fill(new FluidStack(o.fluid(), amount), true);
        }
        if (spec.itemOut != null) {
            ItemStack out = items.getStackInSlot(1);
            if (out.isEmpty()) items.setStackInSlot(1, new ItemStack(spec.itemOut.item.get(), spec.itemOut.count));
            else out.grow(spec.itemOut.count);
            markDirty();
        }
    }

    private void push() {
        if (!(world.getBlockState(pos).getBlock() instanceof BlockFuelMachine)) return;
        EnumFacing facing = facing();
        for (int pi = 0; pi < spec.ports.size(); pi++) {
            int mode = modes[pi];
            if (mode < 0) continue;
            FuelSpec.Port port = spec.ports.get(pi);
            BlockPos cell = Multiblock.toWorld(pos, facing, port.cell);
            EnumFacing face = Multiblock.toWorld(facing, port.face);
            BlockPos n = cell.offset(face);
            if (!world.isBlockLoaded(n)) continue;
            TileEntity te = world.getTileEntity(n);
            if (te == null) continue;
            if (mode != FuelSpec.ITEM_OUT) {
                if (mode >= outs.size() || outs.get(mode).getFluidAmount() <= 0) continue;
                if (!te.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, face.getOpposite())) continue;
                IFluidHandler h = te.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, face.getOpposite());
                if (h == null || h == portFluid(pi)) continue;
                FluidTank t = outs.get(mode);
                FluidStack offer = t.drain(PUSH, false);
                int took = offer == null ? 0 : h.fill(offer, true);
                if (took > 0) t.drain(took, true);
            } else {
                ItemStack out = items.getStackInSlot(1);
                if (out.isEmpty() || !te.hasCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, face.getOpposite())) continue;
                IItemHandler h = te.getCapability(CapabilityItemHandler.ITEM_HANDLER_CAPABILITY, face.getOpposite());
                if (h == null) continue;
                ItemStack left = out.copy();
                for (int s = 0; s < h.getSlots() && !left.isEmpty(); s++) left = h.insertItem(s, left, false);
                if (left.getCount() != out.getCount()) items.setStackInSlot(1, left);
            }
        }
    }

    // ---- ports

    /** the port index at that cell + side, or -1 (also when the port is off) */
    public int portAt(BlockPos cellPos, EnumFacing side) {
        spec();
        EnumFacing facing = facing();
        for (int i = 0; i < spec.ports.size(); i++) {
            FuelSpec.Port p = spec.ports.get(i);
            if (Multiblock.toWorld(pos, facing, p.cell).equals(cellPos) && Multiblock.toWorld(facing, p.face) == side) return modes[i] == MODE_OFF ? -1 : i;
        }
        return -1;
    }

    public IFluidHandler portFluid(int port) {
        return fluidViews.computeIfAbsent(port, p -> new IFluidHandler() {
            @Override
            public IFluidTankProperties[] getTankProperties() {
                List<IFluidTankProperties> l = new ArrayList<>();
                for (FluidTank t : ins) l.add(new FluidTankProperties(t.getFluid(), TANK, modes[p] == MODE_IN, false));
                for (int i = 0; i < outs.size(); i++) l.add(new FluidTankProperties(outs.get(i).getFluid(), TANK, false, modes[p] == i));
                return l.toArray(new IFluidTankProperties[0]);
            }

            @Override
            public int fill(FluidStack resource, boolean doFill) {
                if (modes[p] != MODE_IN || resource == null) return 0;
                for (FluidTank t : ins)
                    if (t.canFillFluidType(resource) && (t.getFluidAmount() <= 0 || t.getFluid().isFluidEqual(resource))) return t.fill(resource, doFill);
                return 0;
            }

            @Nullable
            @Override
            public FluidStack drain(FluidStack resource, boolean doDrain) {
                int out = modes[p];
                if (out < 0 || out >= outs.size() || resource == null) return null;
                FluidTank t = outs.get(out);
                return t.getFluid() != null && t.getFluid().isFluidEqual(resource) ? t.drain(resource, doDrain) : null;
            }

            @Nullable
            @Override
            public FluidStack drain(int max, boolean doDrain) {
                int out = modes[p];
                return out >= 0 && out < outs.size() ? outs.get(out).drain(max, doDrain) : null;
            }
        });
    }

    public IItemHandler portItems(int port) {
        return new IItemHandler() {
            private boolean in() { return modes[port] == MODE_IN; }

            private boolean out() { return modes[port] == FuelSpec.ITEM_OUT; }

            @Override
            public int getSlots() { return 2; }

            @Override
            public ItemStack getStackInSlot(int slot) { return items.getStackInSlot(slot); }

            @Override
            public ItemStack insertItem(int slot, ItemStack stack, boolean sim) { return slot == 0 && in() ? items.insertItem(0, stack, sim) : stack; }

            @Override
            public ItemStack extractItem(int slot, int amount, boolean sim) { return slot == 1 && out() ? items.extractItem(1, amount, sim) : ItemStack.EMPTY; }

            @Override
            public int getSlotLimit(int slot) { return 64; }
        };
    }

    /** a bucket used on the machine: into the inputs, or out of the first output */
    public IFluidHandler handFluid() {
        spec();
        return new IFluidHandler() {
            @Override
            public IFluidTankProperties[] getTankProperties() {
                List<IFluidTankProperties> l = new ArrayList<>();
                for (FluidTank t : ins) l.add(new FluidTankProperties(t.getFluid(), TANK, true, false));
                for (FluidTank t : outs) l.add(new FluidTankProperties(t.getFluid(), TANK, false, true));
                return l.toArray(new IFluidTankProperties[0]);
            }

            @Override
            public int fill(FluidStack resource, boolean doFill) {
                for (FluidTank t : ins) if (resource != null && t.canFillFluidType(resource)) return t.fill(resource, doFill);
                return 0;
            }

            @Nullable
            @Override
            public FluidStack drain(FluidStack resource, boolean doDrain) {
                for (FluidTank t : outs) if (t.getFluid() != null && t.getFluid().isFluidEqual(resource)) return t.drain(resource, doDrain);
                return null;
            }

            @Nullable
            @Override
            public FluidStack drain(int max, boolean doDrain) {
                for (FluidTank t : outs) if (t.getFluidAmount() > 0) return t.drain(max, doDrain);
                return null;
            }
        };
    }

    public ItemStack insertFromPlayer(ItemStack stack) { return spec().itemIn == null ? stack : items.insertItem(0, stack, false); }

    public void dropContents() {
        for (ItemStackHandler h : Arrays.asList(itemHandler(), upgradeHandler())) {
            for (int i = 0; i < h.getSlots(); i++) {
                ItemStack st = h.getStackInSlot(i);
                if (st.isEmpty()) continue;
                InventoryHelper.spawnItemStack(world, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, st.copy());
                h.setStackInSlot(i, ItemStack.EMPTY);
            }
        }
    }

    // ---- client: animation + sound

    private void clientTick() {
        if (cell() != 0) return;
        animAnglePrev = animAngle;
        animSpeed += ((working ? 1f : 0f) - animSpeed) * 0.04f;
        animAngle += animSpeed * 0.12566371f;
        if (animAngle > Math.PI * 2) {
            animAngle -= (float) (Math.PI * 2);
            animAnglePrev -= (float) (Math.PI * 2);
        }
        soundState = com.jambonbeurre78.mdg.client.ClientHooks.fuelMachineSound(this, soundState);
    }

    @Override
    public void invalidate() {
        super.invalidate();
        if (world != null && world.isRemote) com.jambonbeurre78.mdg.client.ClientHooks.stopFuelMachineSound(soundState);
        soundState = null;
    }

    @Override
    public void onChunkUnload() {
        super.onChunkUnload();
        if (world != null && world.isRemote) com.jambonbeurre78.mdg.client.ClientHooks.stopFuelMachineSound(soundState);
        soundState = null;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public AxisAlignedBB getRenderBoundingBox() { return new AxisAlignedBB(pos).grow(3); }

    // ---- save + sync

    private void sync() {
        syncTimer = 0;
        if (!(world instanceof WorldServer)) return;
        PlayerChunkMapEntry e = ((WorldServer) world).getPlayerChunkMap().getEntry(pos.getX() >> 4, pos.getZ() >> 4);
        if (e != null) e.sendPacket(getUpdatePacket());
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        spec();
        tag.setString("machine", spec.id);
        tag.setInteger("Energy", energy.getEnergyStored());
        tag.setTag("Items", items.serializeNBT());
        tag.setTag("Upgrades", upgrades.serializeNBT());
        NBTTagList li = new NBTTagList(), lo = new NBTTagList();
        for (FluidTank t : ins) li.appendTag(t.writeToNBT(new NBTTagCompound()));
        for (FluidTank t : outs) lo.appendTag(t.writeToNBT(new NBTTagCompound()));
        tag.setTag("In", li);
        tag.setTag("Out", lo);
        tag.setInteger("Progress", progress);
        tag.setBoolean("Working", working);
        tag.setString("Status", status);
        tag.setIntArray("Ports", modes);
        tag.setFloat("Deposit", deposit);
        return tag;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        if (spec == null) {
            pendingId = tag.hasKey("machine") ? tag.getString("machine") : null;
            if (pendingId != null) init(FuelSpec.of(pendingId));
        }
        spec();
        if (tag.hasKey("Upgrades")) upgrades.deserializeNBT(tag.getCompoundTag("Upgrades"));
        energy.resize(energyCapacity());
        energy.set(tag.getInteger("Energy"));
        if (tag.hasKey("Items")) items.deserializeNBT(tag.getCompoundTag("Items"));
        NBTTagList li = tag.getTagList("In", 10), lo = tag.getTagList("Out", 10);
        for (int i = 0; i < ins.size() && i < li.tagCount(); i++) ins.get(i).readFromNBT(li.getCompoundTagAt(i));
        for (int i = 0; i < outs.size() && i < lo.tagCount(); i++) outs.get(i).readFromNBT(lo.getCompoundTagAt(i));
        progress = tag.getInteger("Progress");
        working = tag.getBoolean("Working");
        status = tag.hasKey("Status") ? tag.getString("Status") : "idle";
        deposit = tag.hasKey("Deposit") ? tag.getFloat("Deposit") : -1;
        int[] pm = tag.getIntArray("Ports");
        if (pm.length == modes.length) System.arraycopy(pm, 0, modes, 0, pm.length);
    }

    public static class Battery extends EnergyStorage {
        public Battery(int cap) { super(cap, cap, 0); }

        public void use(int n) { energy = Math.max(0, energy - n); }

        public void set(int n) { energy = Math.max(0, Math.min(capacity, n)); }

        public void resize(int cap) {
            capacity = maxReceive = cap;
            energy = Math.min(energy, cap);
        }
    }
}
