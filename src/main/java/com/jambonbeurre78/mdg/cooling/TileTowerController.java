package com.jambonbeurre78.mdg.cooling;

import com.jambonbeurre78.mdg.Config;
import com.jambonbeurre78.mdg.registry.ModBlocks;
import com.jambonbeurre78.mdg.registry.ModFluids;
import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.SoundEvents;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.server.management.PlayerChunkMapEntry;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumParticleTypes;
import net.minecraft.util.ITickable;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.WorldServer;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.IFluidTankProperties;

import javax.annotation.Nullable;
import java.util.*;

/**
 * A cooling tower of any shape: a closed concrete shell at least 3 levels high, built around air and fill blocks, with
 * valves and louvers in its walls. The controller floods each level from the block behind it to measure the tower;
 * cooling flow grows with volume, height (full at 16), fill packing and louver draught. Hot water in through the input
 * valves, cold water out of the output valves, a little lost as vapour (the plume on top).
 * Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public class TileTowerController extends TileEntity implements ITickable {
    private static final int CHECK_INTERVAL = 100, MIN_LEVELS = 3;
    private boolean formed;
    private final Set<BlockPos> valves = new HashSet<>();
    private int volume, levels, fills, baseArea, louvers;
    private String error = "message.mekanismdieselgenerators.tower.unchecked";
    private int checkTimer = CHECK_INTERVAL;
    @Nullable
    private BlockPos errorPos;
    private double plumeX, plumeY, plumeZ, plumeRadius;
    private float activity;
    private double flowNow;
    private int viewers, viewerTimer;
    private double guiMaxFlow;
    private String guiError = "";
    private double evapDebt;
    private int guiValveCount;

    private final FluidTank hot = new FluidTank(8000) {
        @Override
        public boolean canFillFluidType(FluidStack s) { return s != null && s.getFluid() == ModFluids.HOT_WATER; }

        @Override
        protected void onContentsChanged() { markDirty(); }
    };
    private final FluidTank cold = new FluidTank(8000) {
        @Override
        public boolean canFillFluidType(FluidStack s) { return s != null && s.getFluid() == FluidRegistry.WATER; }

        @Override
        protected void onContentsChanged() { markDirty(); }
    };

    public final IFluidHandler inputHandler = new IFluidHandler() {
        @Override
        public IFluidTankProperties[] getTankProperties() {
            List<IFluidTankProperties> l = new ArrayList<>(Arrays.asList(hot.getTankProperties()));
            l.addAll(Arrays.asList(cold.getTankProperties()));
            return l.toArray(new IFluidTankProperties[0]);
        }

        @Override
        public int fill(FluidStack s, boolean doFill) {
            if (hot.canFillFluidType(s)) return hot.fill(s, doFill);
            return cold.canFillFluidType(s) ? cold.fill(s, doFill) : 0;
        }

        @Nullable
        @Override
        public FluidStack drain(FluidStack s, boolean doDrain) { return null; }

        @Nullable
        @Override
        public FluidStack drain(int m, boolean doDrain) { return null; }
    };

    public final IFluidHandler outputHandler = new IFluidHandler() {
        @Override
        public IFluidTankProperties[] getTankProperties() { return cold.getTankProperties(); }

        @Override
        public int fill(FluidStack s, boolean doFill) { return 0; }

        @Nullable
        @Override
        public FluidStack drain(FluidStack s, boolean doDrain) { return cold.drain(s, doDrain); }

        @Nullable
        @Override
        public FluidStack drain(int m, boolean doDrain) { return cold.drain(m, doDrain); }
    };

    public boolean isFormed() { return formed; }

    public boolean hasValve(BlockPos p) { return valves.contains(p); }

    private static boolean isShell(IBlockState s) {
        Block b = s.getBlock();
        return b == ModBlocks.TOWER_CASING || b == ModBlocks.TOWER_VALVE || b == ModBlocks.TOWER_CONTROLLER || b == ModBlocks.TOWER_LOUVER;
    }

    private boolean isInner(BlockPos p, IBlockState s) { return s.getBlock().isAir(s, world, p) || s.getBlock() == ModBlocks.TOWER_FILL; }

    private enum Flood { CLOSED, OPEN, FOREIGN }

    /** flood one level from the seeds inside the shell; OPEN = leaks out (or too wide), FOREIGN = another block in the way */
    private Flood floodLevel(List<BlockPos> seeds, Set<BlockPos> out, int maxHalf, BlockPos[] foreign) {
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        for (BlockPos s : seeds) if (out.add(s)) queue.add(s);
        int maxCells = (2 * maxHalf + 1) * (2 * maxHalf + 1);
        BlockPos firstForeign = null;
        while (!queue.isEmpty()) {
            BlockPos p = queue.poll();
            if (Math.abs(p.getX() - pos.getX()) > 2 * maxHalf + 1 || Math.abs(p.getZ() - pos.getZ()) > 2 * maxHalf + 1 || out.size() > maxCells) return Flood.OPEN;
            for (EnumFacing d : EnumFacing.Plane.HORIZONTAL) {
                BlockPos n = p.offset(d);
                if (out.contains(n)) continue;
                IBlockState sx = world.getBlockState(n);
                if (isShell(sx)) continue;
                if (!isInner(n, sx)) {
                    if (firstForeign == null) firstForeign = n;
                } else {
                    out.add(n);
                    queue.add(n);
                }
            }
        }
        if (firstForeign != null) {
            foreign[0] = firstForeign;
            return Flood.FOREIGN;
        }
        return Flood.CLOSED;
    }

    public void validate(@Nullable EntityPlayer player) {
        checkTimer = 0;
        boolean wasFormed = formed;
        Set<BlockPos> oldValves = new HashSet<>(valves);
        formed = false;
        valves.clear();
        volume = levels = fills = baseArea = louvers = 0;
        int maxHalf = Config.TOWER_MAX_RADIUS, maxHeight = Config.TOWER_MAX_HEIGHT;
        EnumFacing front = world.getBlockState(pos).getValue(TowerBlocks.Controller.FACING);
        BlockPos seed = pos.offset(front.getOpposite());
        BlockPos[] foreign = new BlockPos[1];
        error = null;
        List<Set<BlockPos>> layers = new ArrayList<>();
        if (!isInner(seed, world.getBlockState(seed))) {
            error = "message.mekanismdieselgenerators.tower.no_inside";
        } else {
            List<BlockPos> seeds = Collections.singletonList(seed);
            while (true) {
                Set<BlockPos> layer = new HashSet<>();
                Flood f = floodLevel(seeds, layer, maxHalf, foreign);
                if (f == Flood.FOREIGN && layers.isEmpty()) {
                    error = "message.mekanismdieselgenerators.tower.foreign";
                    break;
                }
                if (f == Flood.OPEN || f == Flood.FOREIGN) {
                    if (layers.isEmpty()) error = "message.mekanismdieselgenerators.tower.not_closed";
                    else if (layers.size() < MIN_LEVELS) error = "message.mekanismdieselgenerators.tower.too_low";
                    break;                                  // reached the open top: the tower ends here
                }
                layers.add(layer);
                if (layers.size() > maxHeight) {
                    error = "message.mekanismdieselgenerators.tower.too_high";
                    break;
                }
                List<BlockPos> next = new ArrayList<>();
                for (BlockPos p : layer) {
                    BlockPos up = p.up();
                    IBlockState s = world.getBlockState(up);
                    if (isInner(up, s)) next.add(up);
                    else if (!isShell(s)) {
                        foreign[0] = up;
                        error = "message.mekanismdieselgenerators.tower.foreign";
                        break;
                    }
                }
                if (error != null) break;
                if (next.isEmpty()) {
                    error = "message.mekanismdieselgenerators.tower.roof";      // a tower needs an open top
                    break;
                }
                seeds = next;
            }
            if (error == null) {
                for (BlockPos p : layers.get(0)) {
                    IBlockState below = world.getBlockState(p.down());
                    if (!isShell(below) || below.getBlock() == ModBlocks.TOWER_CONTROLLER) {
                        error = "message.mekanismdieselgenerators.tower.floor";
                        foreign[0] = p.down();
                        break;
                    }
                }
            }
        }
        if (error == null) {
            levels = layers.size();
            baseArea = layers.get(0).size();
            Set<BlockPos> top = layers.get(layers.size() - 1);
            Set<BlockPos> louverSet = new HashSet<>();
            for (Set<BlockPos> l : layers) {
                for (BlockPos p : l) {
                    volume++;
                    if (world.getBlockState(p).getBlock() == ModBlocks.TOWER_FILL) fills++;
                    for (EnumFacing d : EnumFacing.VALUES) {
                        BlockPos n = p.offset(d);
                        Block nb = world.getBlockState(n).getBlock();
                        if (nb == ModBlocks.TOWER_VALVE) valves.add(n.toImmutable());
                        else if (nb == ModBlocks.TOWER_LOUVER) louverSet.add(n.toImmutable());
                    }
                }
            }
            louvers = louverSet.size();
            double sx = 0, sz = 0;
            for (BlockPos p : top) {
                sx += p.getX();
                sz += p.getZ();
            }
            plumeX = sx / top.size() + 0.5;
            plumeZ = sz / top.size() + 0.5;
            plumeY = top.iterator().next().getY() + 1.0;
            plumeRadius = Math.sqrt(top.size() / Math.PI);
            formed = true;
        }
        int capacity = Math.max(8000, volume * 100);
        hot.setCapacity(capacity);
        cold.setCapacity(capacity);
        for (BlockPos p : valves) {
            TileEntity te = world.getTileEntity(p);
            if (te instanceof TileTowerValve) ((TileTowerValve) te).link(pos);
        }
        for (BlockPos p : oldValves) {
            if (valves.contains(p)) continue;
            TileEntity te = world.getTileEntity(p);
            if (te instanceof TileTowerValve) ((TileTowerValve) te).link(null);
        }
        if (formed != wasFormed || !oldValves.equals(valves)) sync();
        errorPos = formed ? null : foreign[0];
        updateLit();
        markDirty();
        if (player != null)
            player.sendStatusMessage(formed ? new TextComponentTranslation("message.mekanismdieselgenerators.tower.formed", levels, volume, valves.size())
                    : errorComponent(foreign[0]), true);
    }

    private ITextComponent errorComponent(@Nullable BlockPos at) {
        String key = error == null ? "message.mekanismdieselgenerators.tower.unchecked" : error;
        return at == null ? new TextComponentTranslation(key) : new TextComponentTranslation(key + ".at", at.getX(), at.getY(), at.getZ());
    }

    public double maxFlow() {
        if (!formed) return 0;
        double heightFactor = Math.min(1.0, levels / 16.0);
        double draught = 0.25 + 0.75 * Math.min(1.0, louvers / Math.max(1.0, baseArea / 8.0));
        double f = (Config.TOWER_FLOW_PER_BLOCK * volume * heightFactor + fills * Config.TOWER_FLOW_PER_FILL) * draught;
        return Math.min(Config.TOWER_MAX_FLOW, f);
    }

    @Override
    public void update() {
        if (world.isRemote) {
            clientTick();
            return;
        }
        if (viewers > 0 && ++viewerTimer >= 4) {
            viewerTimer = 0;
            sync();
        }
        if (++checkTimer >= CHECK_INTERVAL) {
            int r = 2 * Config.TOWER_MAX_RADIUS + 3;
            if (world.isAreaLoaded(pos.add(-r, 0, -r), pos.add(r, 0, r))) validate(null);
            else checkTimer = 0;
        }
        if (!formed) {
            flowNow = 0;
            updateActivity(0);
            return;
        }
        int flow = (int) Math.min(maxFlow(), hot.getFluidAmount());
        double keep = 1 - Config.TOWER_EVAPORATION;
        int room = cold.getCapacity() - cold.getFluidAmount();
        flow = (int) Math.min(flow, room / Math.max(0.01, keep));
        if (flow > 0) {
            hot.drain(flow, true);
            evapDebt += flow * keep;
            int out = (int) evapDebt;
            evapDebt -= out;
            if (out > 0) cold.fill(new FluidStack(FluidRegistry.WATER, out), true);
        }
        flowNow = flow;
        pushOutputs();
        double max = maxFlow();
        updateActivity(max > 0 ? (float) Math.min(1.0, flow / max) : 0);
    }

    private void updateActivity(float a) {
        float before = activity;
        activity += (a - activity) * 0.05f;
        if (activity < 0.01f && a == 0) activity = 0;
        if (activity != before && world.getTotalWorldTime() % 40 == 0) sync();
        else if ((before == 0) != (activity == 0)) sync();
        updateLit();
    }

    private void updateLit() {
        IBlockState bs = world.getBlockState(pos);
        if (bs.getBlock() == ModBlocks.TOWER_CONTROLLER && bs.getValue(TowerBlocks.Controller.ACTIVE) != formed)
            world.setBlockState(pos, bs.withProperty(TowerBlocks.Controller.ACTIVE, formed), 3);
    }

    private void pushOutputs() {
        if (cold.getFluidAmount() <= 0) return;
        for (BlockPos v : valves) {
            IBlockState s = world.getBlockState(v);
            if (s.getBlock() != ModBlocks.TOWER_VALVE || !s.getValue(TowerBlocks.Valve.OUTPUT)) continue;
            for (EnumFacing d : EnumFacing.VALUES) {
                BlockPos n = v.offset(d);
                IBlockState ns = world.getBlockState(n);
                if (isShell(ns) || ns.getBlock().isAir(ns, world, n)) continue;
                TileEntity te = world.getTileEntity(n);
                if (te == null || !te.hasCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, d.getOpposite())) continue;
                IFluidHandler h = te.getCapability(CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY, d.getOpposite());
                FluidStack offer = cold.drain(Math.max(1, (int) Math.max(1000, maxFlow())), false);
                if (offer == null || offer.amount <= 0) return;
                int accepted = h.fill(offer, true);
                if (accepted > 0) cold.drain(accepted, true);
            }
        }
    }

    public List<ITextComponent> statusLines() {
        String p = "status.mekanismdieselgenerators.tower.";
        List<ITextComponent> l = new ArrayList<>();
        if (!formed) {
            l.add(new TextComponentTranslation(p + "not_formed"));
            l.add(errorComponent(errorPos));
            return l;
        }
        l.add(new TextComponentTranslation(p + "formed", levels, volume, baseArea, fills, valves.size()));
        l.add(new TextComponentTranslation(p + "louvers", louvers, (int) Math.ceil(baseArea / 8.0)));
        l.add(new TextComponentTranslation(p + "flow", (int) flowNow, (int) maxFlow()));
        l.add(new TextComponentTranslation(p + "tanks", hot.getFluidAmount(), cold.getFluidAmount(), hot.getCapacity()));
        return l;
    }

    private void clientTick() {
        if (activity <= 0.01f) return;
        Random r = world.rand;
        int n = 1 + (int) (activity * Math.min(12.0, plumeRadius * 2));
        for (int i = 0; i < n; i++) {
            double a = r.nextDouble() * Math.PI * 2, d = Math.sqrt(r.nextDouble()) * plumeRadius * 0.9;
            double x = plumeX + Math.cos(a) * d, z = plumeZ + Math.sin(a) * d;
            double vy = 0.12 + 0.1 * activity + r.nextDouble() * 0.05;
            if (r.nextInt(3) == 0)
                world.spawnParticle(EnumParticleTypes.SMOKE_NORMAL, true, x, plumeY, z, (r.nextDouble() - 0.5) * 0.02, vy * 0.5, (r.nextDouble() - 0.5) * 0.02);
            else
                world.spawnParticle(EnumParticleTypes.CLOUD, true, x, plumeY, z, (r.nextDouble() - 0.5) * 0.03, vy, (r.nextDouble() - 0.5) * 0.03);
        }
        if (world.getTotalWorldTime() % 40 == 0)
            world.playSound(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, SoundEvents.WEATHER_RAIN, SoundCategory.BLOCKS, 0.4f + 0.4f * activity, 0.7f, false);
    }

    // ---- GUI side

    public void addViewer() {
        viewers++;
        sync();
    }

    public void removeViewer() { viewers = Math.max(0, viewers - 1); }

    public int levels() { return levels; }
    public int volume() { return volume; }
    public int baseArea() { return baseArea; }
    public int fills() { return fills; }
    public int louvers() { return louvers; }
    public int valveCount() { return world != null && world.isRemote ? guiValveCount : valves.size(); }
    public double flowNow() { return flowNow; }
    public double guiMaxFlow() { return guiMaxFlow; }
    public String errorKey() { return guiError; }
    public FluidTank hotTank() { return hot; }
    public FluidTank coldTank() { return cold; }

    // ---- save + sync

    private void sync() {
        if (!(world instanceof WorldServer)) return;
        PlayerChunkMapEntry e = ((WorldServer) world).getPlayerChunkMap().getEntry(pos.getX() >> 4, pos.getZ() >> 4);
        if (e != null) e.sendPacket(getUpdatePacket());
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        tag.setTag("hot", hot.writeToNBT(new NBTTagCompound()));
        tag.setTag("cold", cold.writeToNBT(new NBTTagCompound()));
        tag.setInteger("capacity", hot.getCapacity());
        tag.setBoolean("formed", formed);
        tag.setInteger("levels", levels);
        tag.setInteger("volume", volume);
        tag.setInteger("base", baseArea);
        tag.setInteger("fills", fills);
        tag.setInteger("louvers", louvers);
        tag.setInteger("valveCount", valves.size());
        tag.setDouble("flow", flowNow);
        if (world != null && !world.isRemote) {
            guiMaxFlow = maxFlow();
            guiError = formed ? "" : error == null ? "" : error;
        }
        tag.setDouble("maxFlow", guiMaxFlow);
        tag.setString("error", guiError);
        tag.setDouble("px", plumeX);
        tag.setDouble("py", plumeY);
        tag.setDouble("pz", plumeZ);
        tag.setDouble("pr", plumeRadius);
        tag.setFloat("activity", activity);
        return tag;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        if (tag.hasKey("capacity")) {
            hot.setCapacity(tag.getInteger("capacity"));
            cold.setCapacity(tag.getInteger("capacity"));
        }
        if (tag.hasKey("hot")) hot.readFromNBT(tag.getCompoundTag("hot"));
        if (tag.hasKey("cold")) cold.readFromNBT(tag.getCompoundTag("cold"));
        formed = tag.getBoolean("formed");      // the server re-validates within 5 s anyway
        levels = tag.getInteger("levels");
        volume = tag.getInteger("volume");
        baseArea = tag.getInteger("base");
        fills = tag.getInteger("fills");
        louvers = tag.getInteger("louvers");
        guiValveCount = tag.getInteger("valveCount");
        flowNow = tag.getDouble("flow");
        guiMaxFlow = tag.getDouble("maxFlow");
        guiError = tag.getString("error");
        plumeX = tag.getDouble("px");
        plumeY = tag.getDouble("py");
        plumeZ = tag.getDouble("pz");
        plumeRadius = tag.getDouble("pr");
        activity = tag.getFloat("activity");
    }

    @Override
    public NBTTagCompound getUpdateTag() { return writeToNBT(new NBTTagCompound()); }

    @Override
    public SPacketUpdateTileEntity getUpdatePacket() { return new SPacketUpdateTileEntity(pos, 0, getUpdateTag()); }

    @Override
    public void onDataPacket(NetworkManager net, SPacketUpdateTileEntity pkt) { readFromNBT(pkt.getNbtCompound()); }

    @Override
    public boolean shouldRefresh(net.minecraft.world.World w, BlockPos p, IBlockState oldState, IBlockState newState) {
        return oldState.getBlock() != newState.getBlock();
    }
}
