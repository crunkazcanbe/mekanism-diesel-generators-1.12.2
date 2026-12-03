package com.jambonbeurre78.mdg.power;

import com.jambonbeurre78.mdg.Config;
import net.minecraft.block.state.IBlockState;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.network.NetworkManager;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ITickable;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.energy.CapabilityEnergy;
import net.minecraftforge.energy.IEnergyStorage;

import javax.annotation.Nullable;
import java.util.*;

/**
 * A switchgear cabinet. Incomers take FE at the back and feed the bus (every cabinet joined side by side, up to a bus
 * tie); feeders (MCC) share what reaches them between up to 4 outgoing feeders, each on its own face; ties pass power
 * across to the next bus. Every breaker meters a 1 s window and trips after 3 / 4 / 5 s above its rating.
 * Modified for the 1.12.2 port: lamps / switch / paint in the tile (were block state). Based on Mekanism Diesel
 * Generators by JambonBeurre78 (Apache-2.0).
 */
public class PowerCabinetTile extends TileEntity implements ITickable {
    public static final int WINDOW = 20, LIVE_TICKS = 10;
    public static final int OPEN = 0, IDLE = 1, ON = 2, OVERLOAD = 3, TRIPPED = 4;
    public static final String[] STATE_KEYS = {"open", "idle", "on", "overload", "tripped"};
    private final int[] rated = new int[4], overload = new int[4], trips = new int[4], faceSel = {8, 8, 8, 8};
    private final boolean[] open = new boolean[4], tripped = new boolean[4];
    private final String[] names = {"", "", "", ""};
    private int count = 4, skin;
    private boolean closed = true;
    private final int[] thisTick = new int[5], clientFlow = new int[5];
    private final int[][] window = new int[5][WINDOW];
    private final long[] windowSum = new long[5];
    private int wpos, syncTimer, viewers;
    public static final int GUI_PANEL = -1;
    private long lastInput = -1000;
    private boolean busy, entering, clientLive;
    private int[] lampsSynced = new int[4];
    private final Port input = new Port(null), fromLeft = new Port(true), fromRight = new Port(false);
    private final IEnergyStorage outFace = new IEnergyStorage() {
        @Override public int receiveEnergy(int max, boolean sim) { return 0; }
        @Override public int extractEnergy(int max, boolean sim) { return 0; }
        @Override public int getEnergyStored() { return 0; }
        @Override public int getMaxEnergyStored() { return 0; }
        @Override public boolean canExtract() { return true; }
        @Override public boolean canReceive() { return false; }
    };

    private interface Taker { int give(int max, boolean simulate); }

    private IBlockState state() { return world.getBlockState(pos); }

    @Nullable
    private CabinetBlock block() { return state().getBlock() instanceof CabinetBlock ? (CabinetBlock) state().getBlock() : null; }

    public CabinetBlock.Kind kind() {
        CabinetBlock b = block();
        return b == null ? CabinetBlock.Kind.GATEWAY : b.kind;
    }

    private boolean isLower() { return !(state().getBlock() instanceof CabinetBlock) || !state().getValue(CabinetBlock.UPPER); }

    public EnumFacing facing() { return state().getBlock() instanceof CabinetBlock ? state().getValue(CabinetBlock.FACING) : EnumFacing.NORTH; }

    public EnumFacing left() { return facing().rotateY(); }

    public EnumFacing right() { return facing().rotateYCCW(); }

    @Nullable
    public PowerCabinetTile main() {
        if (isLower()) return this;
        TileEntity te = world.getTileEntity(pos.down());
        return te instanceof PowerCabinetTile ? (PowerCabinetTile) te : null;
    }

    public boolean closed() { return closed; }

    public int skin() { return skin; }

    public void setSkin(int s) {
        skin = s;
        markDirty();
        sync();
    }

    private boolean feeder() { return kind() == CabinetBlock.Kind.FEEDER; }

    public int ratedOf(int n) { return rated[n] > 0 ? rated[n] : feeder() ? Config.POWER_FEEDER_RATED : Config.POWER_INCOMER_RATED; }

    public double flow(int n) { return world != null && world.isRemote ? clientFlow[n] : windowSum[n] / (double) WINDOW; }

    public boolean live() { return world != null && (world.isRemote ? clientLive : world.getTotalWorldTime() - lastInput <= LIVE_TICKS); }

    public int feederState(int n) {
        if (!feeder()) {
            if (tripped[0]) return TRIPPED;
            if (!closed) return OPEN;
            if (overload[0] > 0) return OVERLOAD;
            return flow(0) <= 0 && !live() ? IDLE : ON;
        }
        if (n >= count || open[n]) return OPEN;
        if (tripped[n]) return TRIPPED;
        if (overload[n] > 0) return OVERLOAD;
        return live() ? ON : IDLE;
    }

    /** lamp n for the model (feeders 1..4; upper half lamps 0, 1; lower 2, 3) */
    public int lamp(int n) { return feeder() ? (world != null && world.isRemote ? lampsSynced[n] : feederState(n)) : 1; }

    @Nullable
    private static IBlockState member(net.minecraft.world.World w, BlockPos lower, EnumFacing facing) {
        if (!w.isBlockLoaded(lower)) return null;
        IBlockState s = w.getBlockState(lower);
        return s.getBlock() instanceof CabinetBlock && !s.getValue(CabinetBlock.UPPER) && s.getValue(CabinetBlock.FACING) == facing ? s : null;
    }

    public boolean joined(EnumFacing d) { return world != null && (d == left() || d == right()) && member(world, pos.offset(d), facing()) != null; }

    public int count() { return feeder() ? count : 1; }

    private int defaultFace(int n) {
        EnumFacing side = (n & 1) == 0 ? left() : right();
        if (!joined(side)) return n == 0 ? 0 : n == 1 ? 1 : n == 2 ? 4 : 5;
        return n == 0 ? 2 : n == 2 ? 6 : n == 1 ? 3 : 7;
    }

    public int faceCode(int n) {
        int c = faceSel[n];
        return c >= 0 && c < 8 && faceFree(c) ? c : defaultFace(n);
    }

    public boolean faceFree(int code) {
        switch (code) {
            case 0: case 4: return !joined(left());
            case 1: case 5: return !joined(right());
            default: return code >= 0 && code < 8;
        }
    }

    public EnumFacing exitFace(int n) {
        switch (faceCode(n)) {
            case 0: case 4: return left();
            case 1: case 5: return right();
            case 2: return EnumFacing.UP;
            case 6: return EnumFacing.DOWN;
            default: return facing().getOpposite();
        }
    }

    public BlockPos exitHalf(int n) { return faceCode(n) < 4 ? pos.up() : pos; }

    public int feederAt(int code) {
        for (int n = 0; n < count(); n++) if (faceCode(n) == code) return n;
        return -1;
    }

    public boolean setFace(int n, int code) {
        if (!feeder() || n < 0 || n > 3 || code < 0 || code > 8) return false;
        int target = code == 8 ? defaultFace(n) : code;
        if (code != 8 && !faceFree(code)) return false;
        int other = feederAt(target);
        if (other >= 0 && other != n) return false;
        faceSel[n] = code;
        markDirty();
        reconnect();
        return true;
    }

    public boolean setCount(int c) {
        if (!feeder() || c < 1 || c > 4) return false;
        count = c;
        markDirty();
        sync();
        reconnect();
        return true;
    }

    private void reconnect() {
        if (world == null || world.isRemote) return;
        world.notifyNeighborsOfStateChange(pos, getBlockType(), true);
        world.notifyNeighborsOfStateChange(pos.up(), getBlockType(), true);
    }

    @Nullable
    public IEnergyStorage energy(@Nullable EnumFacing side) {
        PowerCabinetTile m = main();
        return m != null && side != null ? m.face(!isLower(), side) : null;
    }

    @Nullable
    private IEnergyStorage face(boolean upper, EnumFacing side) {
        EnumFacing back = facing().getOpposite();
        switch (kind()) {
            case FEEDER:
                for (int n = 0; n < count; n++) if (faceCode(n) < 4 == upper && exitFace(n) == side) return outFace;
                return side == back ? input : null;
            case INCOMER:
                if (side == back) return input;
                return (side == left() || side == right()) && !joined(side) ? outFace : null;
            case TIE:
                if (joined(side)) return null;
                return side == left() ? fromLeft : side == right() ? fromRight : null;
            default:
                return null;
        }
    }

    private static int share(int max, boolean simulate, List<Taker> takers) {
        if (max <= 0 || takers.isEmpty()) return 0;
        int[] want = new int[takers.size()];
        int cnt = 0;
        for (int j = 0; j < want.length; j++) if ((want[j] = Math.max(0, takers.get(j).give(max, true))) > 0) cnt++;
        if (cnt == 0) return 0;
        int[] give = new int[want.length];
        int left = max, each = Math.max(1, max / cnt);
        for (int j = 0; j < want.length; j++) {
            give[j] = Math.min(want[j], Math.min(each, left));
            left -= give[j];
        }
        for (int j = 0; j < want.length && left > 0; j++) {
            int extra = Math.min(want[j] - give[j], left);
            give[j] += extra;
            left -= extra;
        }
        int total = 0;
        for (int j = 0; j < want.length; j++) if (give[j] > 0) total += simulate ? give[j] : Math.max(0, Math.min(give[j], takers.get(j).give(give[j], false)));
        return total;
    }

    private static int busPush(net.minecraft.world.World w, BlockPos start, EnumFacing facing, int max, boolean simulate, Set<BlockPos> seen) {
        if (max <= 0) return 0;
        List<BlockPos> members = new ArrayList<>(), ties = new ArrayList<>();
        List<EnumFacing> tieSides = new ArrayList<>();
        members.add(start);
        for (EnumFacing d : new EnumFacing[]{facing.rotateY(), facing.rotateYCCW()}) {
            BlockPos p = start;
            for (int i = 0; i < 64; i++) {
                p = p.offset(d);
                if (seen.contains(p)) break;
                IBlockState s = member(w, p, facing);
                if (s == null) break;
                if (((CabinetBlock) s.getBlock()).kind == CabinetBlock.Kind.TIE) {
                    ties.add(p);
                    tieSides.add(d.getOpposite());
                    break;
                }
                members.add(p);
            }
        }
        Set<BlockPos> path = new HashSet<>(seen);
        path.addAll(members);
        path.addAll(ties);
        List<Taker> takers = new ArrayList<>();
        for (BlockPos p : members) {
            TileEntity te = w.getTileEntity(p);
            if (!(te instanceof PowerCabinetTile)) continue;
            PowerCabinetTile c = (PowerCabinetTile) te;
            if (c.kind() == CabinetBlock.Kind.FEEDER) takers.add(c::feed);
            else if (c.kind() == CabinetBlock.Kind.INCOMER) takers.add((a, sim) -> c.push(a, sim, new int[]{0, 1, 2, 3}));
        }
        for (int i = 0; i < ties.size(); i++) {
            TileEntity te = w.getTileEntity(ties.get(i));
            if (!(te instanceof PowerCabinetTile) || !((PowerCabinetTile) te).passing()) continue;
            PowerCabinetTile t = (PowerCabinetTile) te;
            EnumFacing other = tieSides.get(i).getOpposite();
            takers.add((a, sim) -> {
                int g = t.across(other, a, sim, path);
                if (!sim) t.meter(0, g);
                return g;
            });
        }
        return share(max, simulate, takers);
    }

    private int feed(int max, boolean simulate) {
        int got = push(max, simulate, new int[]{0, 1, 2, 3});
        if (!simulate && world != null) {
            lastInput = world.getTotalWorldTime();
            meter(4, got);
        }
        return got;
    }

    private boolean passing() { return closed && !tripped[0]; }

    private int across(EnumFacing to, int max, boolean simulate, Set<BlockPos> seen) {
        if (world == null) return 0;
        if (joined(to)) {
            Set<BlockPos> path = new HashSet<>(seen);
            path.add(pos);
            return busPush(world, pos.offset(to), facing(), max, simulate, path);
        }
        return push(max, simulate, to == left() ? new int[]{0, 2} : new int[]{1, 3});
    }

    private void meter(int slot, int fe) { if (fe > 0) thisTick[slot] += fe; }

    private boolean passes(int out) { return !feeder() || out < count && !open[out] && !tripped[out]; }

    @Nullable
    private IEnergyStorage target(int out) {
        EnumFacing d;
        BlockPos half;
        if (feeder()) {
            d = exitFace(out);
            half = exitHalf(out);
        } else {
            d = (out & 1) == 0 ? left() : right();
            if (joined(d)) return null;
            half = out < 2 ? pos.up() : pos;
        }
        BlockPos np = half.offset(d);
        if (!world.isBlockLoaded(np)) return null;
        TileEntity te = world.getTileEntity(np);
        if (te == null || !te.hasCapability(CapabilityEnergy.ENERGY, d.getOpposite())) return null;
        IEnergyStorage s = te.getCapability(CapabilityEnergy.ENERGY, d.getOpposite());
        return s != null && s.canReceive() ? s : null;
    }

    private int push(int max, boolean simulate, int[] outs) {
        if (max <= 0 || busy) return 0;
        busy = true;
        try {
            List<Taker> takers = new ArrayList<>();
            for (int out : outs) {
                if (!passes(out)) continue;
                IEnergyStorage t = target(out);
                if (t == null) continue;
                takers.add((a, sim) -> {
                    int got = t.receiveEnergy(a, sim);
                    if (!sim && feeder()) meter(out, got);
                    return got;
                });
            }
            return share(max, simulate, takers);
        } finally {
            busy = false;
        }
    }

    @Override
    public void update() {
        if (world.isRemote || !isLower() || kind() == CabinetBlock.Kind.GATEWAY) return;
        boolean feeder = feeder();
        int slots = feeder ? 4 : 1, tripAfter = feeder ? 60 : kind() == CabinetBlock.Kind.TIE ? 80 : 100;
        boolean changed = false;
        for (int n = 0; n < 5; n++) {
            int f = thisTick[n];
            thisTick[n] = 0;
            windowSum[n] += f - window[n][wpos];
            window[n][wpos] = f;
            if (n >= slots) continue;
            if (f > ratedOf(n)) {
                if (++overload[n] >= tripAfter) {
                    tripped[n] = true;
                    trips[n]++;
                    overload[n] = 0;
                    changed = true;
                    if (!feeder) closed = false;
                }
            } else if (overload[n] > 0) overload[n]--;
        }
        wpos = (wpos + 1) % WINDOW;
        if (changed) {
            markDirty();
            sync();
        }
        if (feeder) {
            boolean lampsChanged = false;
            for (int n = 0; n < 4; n++) {
                int s = feederState(n);
                if (lampsSynced[n] != s) {
                    lampsSynced[n] = s;
                    lampsChanged = true;
                }
            }
            if (lampsChanged) sync();
        }
        if (++syncTimer >= (viewers > 0 ? 5 : 20)) {
            syncTimer = 0;
            sync();
        }
    }

    private void sync() {
        if (world == null || world.isRemote) return;
        world.notifyBlockUpdate(pos, state(), state(), 2);
        TileEntity up = world.getTileEntity(pos.up());
        if (up instanceof PowerCabinetTile) world.notifyBlockUpdate(pos.up(), world.getBlockState(pos.up()), world.getBlockState(pos.up()), 2);
    }

    public int trips(int n) { return trips[n]; }

    public String name(int n) { return names[n]; }

    public boolean isFeeder() { return feeder(); }

    public void addViewer() {
        viewers++;
        sync();
    }

    public void removeViewer() { viewers = Math.max(0, viewers - 1); }

    /** screen buttons (container button packet): 10+n open/close, 20+n reset, 30/31 count -/+, 40+n / 50+n rating halve / double, 60+n next exit face */
    public void button(int id) {
        int n = id % 10 & 3;
        if (id >= 10 && id < 14) {
            if (!feeder()) {
                if (tripped[0]) reset(0);
                else setClosed(!closed);
            } else if (tripped[n]) reset(n);
            else setOpen(n, !open[n]);
        } else if (id >= 20 && id < 24) reset(n);
        else if (id == 30 || id == 31) setCount(count + (id == 30 ? -1 : 1));
        else if (id >= 40 && id < 44) setRated(n, Math.max(100, ratedOf(n) / 2));
        else if (id >= 50 && id < 54) setRated(n, (int) Math.min(Integer.MAX_VALUE / 2, ratedOf(n) * 2L));
        else if (id >= 60 && id < 64) {
            for (int k = 1; k <= 9; k++) if (setFace(n, (faceSel[n] + k) % 9)) break;
        }
        sync();
    }

    public void setClosed(boolean c) {
        if (!c || !tripped[0] || feeder()) {
            closed = c;
            markDirty();
            sync();
        }
    }

    public void setOpen(int n, boolean o) {
        if (open[n] == o) return;
        open[n] = o;
        overload[n] = 0;
        markDirty();
        sync();
    }

    public void reset(int n) {
        if (!feeder()) {
            tripped[0] = false;
            overload[0] = 0;
            closed = true;
        } else if (tripped[n] || open[n]) {
            tripped[n] = false;
            open[n] = false;
            overload[n] = 0;
        }
        markDirty();
        sync();
    }

    public void setRated(int n, int fe) {
        rated[n] = Math.max(0, fe);
        markDirty();
    }

    public void setName(int n, String name) {
        String t = name == null ? "" : name.trim();
        names[n] = t.length() > 24 ? t.substring(0, 24) : t;
        markDirty();
    }

    public ITextComponent use(EnumFacing face, double y, boolean sneak) {
        if (kind() == CabinetBlock.Kind.FEEDER) {
            if (face == facing() && !sneak) {
                int n = 3 - Math.max(0, Math.min(3, (int) Math.floor((y - 4) / 6)));
                if (!tripped[n] && !open[n]) setOpen(n, true);
                else reset(n);
                return new TextComponentTranslation("message.mekanismdieselgenerators.feeder", n + 1,
                        new TextComponentTranslation("status.mekanismdieselgenerators.feeder." + STATE_KEYS[open[n] ? 0 : 2]));
            }
            ITextComponent line = new TextComponentString("");
            for (int n = 0; n < 4; n++) {
                if (n > 0) line.appendText(" | ");
                line.appendSibling(new TextComponentTranslation("message.mekanismdieselgenerators.feeder_line", n + 1,
                        new TextComponentTranslation("status.mekanismdieselgenerators.feeder." + STATE_KEYS[feederState(n)]), String.format(Locale.ROOT, "%.0f", flow(n))));
            }
            return line;
        }
        if (!face.getAxis().isVertical() && !sneak) {
            if (tripped[0]) reset(0);
            else setClosed(!closed);
            return new TextComponentTranslation("message.mekanismdieselgenerators.switch",
                    new TextComponentTranslation("status.mekanismdieselgenerators.switch." + (closed ? "closed" : "open")));
        }
        return new TextComponentTranslation("message.mekanismdieselgenerators.switch_status",
                new TextComponentTranslation("status.mekanismdieselgenerators.switch." + (tripped[0] ? "tripped" : closed ? "closed" : "open")), String.format(Locale.ROOT, "%.0f", flow(0)));
    }

    public void signals(Map<String, Double> m) {
        m.put("LIVE", live() ? 1.0 : 0.0);
        if (feeder()) {
            double total = 0;
            for (int n = 0; n < 4; n++) {
                String k = "F" + (n + 1) + "_";
                m.put(k + "CLOSED", !open[n] && !tripped[n] ? 1.0 : 0.0);
                m.put(k + "TRIPPED", tripped[n] ? 1.0 : 0.0);
                m.put(k + "OVERLOAD", overload[n] > 0 && !tripped[n] ? 1.0 : 0.0);
                m.put(k + "FE_T", flow(n));
                m.put(k + "RATED", (double) ratedOf(n));
                m.put(k + "TRIPS", (double) trips[n]);
                m.put(k + "FACE", (double) faceCode(n));
                total += flow(n);
            }
            m.put("FEEDERS", (double) count);
            m.put("FE_T", total);
        } else {
            m.put("CLOSED", closed ? 1.0 : 0.0);
            m.put("TRIPPED", tripped[0] ? 1.0 : 0.0);
            m.put("OVERLOAD", overload[0] > 0 && !tripped[0] ? 1.0 : 0.0);
            m.put("RATED", (double) ratedOf(0));
            m.put("TRIPS", (double) trips[0]);
            m.put("FE_T", flow(0));
        }
    }

    /** OPEN / CLOSE / RESET (feeder n or 0 = all), RATEDn, FEEDERS, FACEn (OpenComputers / PLC) */
    public boolean command(String key, double value) {
        if (!feeder()) {
            switch (key) {
                case "OPEN": setClosed(false); return true;
                case "CLOSE": setClosed(true); return true;
                case "RESET": reset(0); return true;
                case "RATED": setRated(0, (int) Math.min(Integer.MAX_VALUE, Math.round(value))); return true;
                default: return false;
            }
        }
        if (key.length() == 6 && key.startsWith("RATED") && key.charAt(5) >= '1' && key.charAt(5) <= '4') {
            setRated(key.charAt(5) - '1', (int) Math.min(Integer.MAX_VALUE, Math.round(value)));
            return true;
        }
        if (key.equals("FEEDERS")) {
            setCount((int) Math.round(value));
            return true;
        }
        if (key.length() == 5 && key.startsWith("FACE") && key.charAt(4) >= '1' && key.charAt(4) <= '4') {
            setFace(key.charAt(4) - '1', (int) Math.round(value));
            return true;
        }
        if (!key.equals("OPEN") && !key.equals("CLOSE") && !key.equals("RESET")) return false;
        int v = (int) Math.round(value);
        if (v < 0 || v > 4) return true;
        for (int n = 0; n < 4; n++) {
            if (v != 0 && v != n + 1) continue;
            if (key.equals("OPEN")) setOpen(n, true);
            else if (key.equals("CLOSE")) {
                if (!tripped[n]) setOpen(n, false);
            } else reset(n);
        }
        return true;
    }

    @Override
    public boolean hasCapability(Capability<?> cap, @Nullable EnumFacing side) {
        return cap == CapabilityEnergy.ENERGY ? energy(side) != null : super.hasCapability(cap, side);
    }

    @Nullable
    @Override
    public <T> T getCapability(Capability<T> cap, @Nullable EnumFacing side) {
        if (cap != CapabilityEnergy.ENERGY) return super.getCapability(cap, side);
        IEnergyStorage e = energy(side);
        return e == null ? null : CapabilityEnergy.ENERGY.cast(e);
    }

    @Override
    public NBTTagCompound writeToNBT(NBTTagCompound tag) {
        super.writeToNBT(tag);
        int o = 0, t = 0;
        for (int n = 0; n < 4; n++) {
            if (open[n]) o |= 1 << n;
            if (tripped[n]) t |= 1 << n;
            if (!names[n].isEmpty()) tag.setString("Name" + n, names[n]);
        }
        tag.setInteger("Open", o);
        tag.setInteger("Tripped", t);
        tag.setIntArray("Rated", rated);
        tag.setIntArray("Faces", faceSel);
        tag.setInteger("Count", count);
        tag.setIntArray("Trips", trips);
        tag.setBoolean("Closed", closed);
        tag.setInteger("Skin", skin);
        return tag;
    }

    @Override
    public void readFromNBT(NBTTagCompound tag) {
        super.readFromNBT(tag);
        int o = tag.getInteger("Open"), t = tag.getInteger("Tripped");
        int[] r = tag.getIntArray("Rated"), tr = tag.getIntArray("Trips"), fs = tag.getIntArray("Faces");
        count = tag.hasKey("Count") ? Math.max(1, Math.min(4, tag.getInteger("Count"))) : 4;
        for (int n = 0; n < 4; n++) {
            open[n] = (o >> n & 1) != 0;
            tripped[n] = (t >> n & 1) != 0;
            rated[n] = n < r.length ? r[n] : 0;
            trips[n] = n < tr.length ? tr[n] : 0;
            faceSel[n] = n < fs.length ? fs[n] : 8;
            names[n] = tag.getString("Name" + n);
        }
        closed = !tag.hasKey("Closed") || tag.getBoolean("Closed");
        skin = tag.getInteger("Skin");
        int[] f = tag.getIntArray("Flow");
        for (int n = 0; n < 5 && n < f.length; n++) clientFlow[n] = f[n];
        int[] l = tag.getIntArray("Lamps");
        for (int n = 0; n < 4 && n < l.length; n++) lampsSynced[n] = l[n];
        clientLive = tag.getBoolean("Live");
    }

    @Override
    public NBTTagCompound getUpdateTag() {
        NBTTagCompound tag = writeToNBT(new NBTTagCompound());
        int[] f = new int[5];
        for (int n = 0; n < 5; n++) f[n] = (int) Math.round(flow(n));
        tag.setIntArray("Flow", f);
        tag.setIntArray("Lamps", lampsSynced.clone());
        tag.setBoolean("Live", live());
        return tag;
    }

    @Override
    public SPacketUpdateTileEntity getUpdatePacket() { return new SPacketUpdateTileEntity(pos, 0, getUpdateTag()); }

    @Override
    public void onDataPacket(NetworkManager net, SPacketUpdateTileEntity pkt) {
        readFromNBT(pkt.getNbtCompound());
        world.markBlockRangeForRenderUpdate(pos, pos.up());
    }

    private final class Port implements IEnergyStorage {
        @Nullable
        private final Boolean tieLeft;

        Port(@Nullable Boolean tieLeft) { this.tieLeft = tieLeft; }

        @Override
        public int receiveEnergy(int max, boolean simulate) {
            if (world == null || entering) return 0;
            if (!simulate) lastInput = world.getTotalWorldTime();
            entering = true;
            try {
                if (tieLeft == null && kind() != CabinetBlock.Kind.INCOMER) return busPush(world, pos, facing(), max, simulate, Collections.emptySet());
                if (!passing()) return 0;
                int got = tieLeft != null ? across(tieLeft ? right() : left(), max, simulate, Collections.singleton(pos))
                        : busPush(world, pos, facing(), max, simulate, Collections.emptySet());
                if (!simulate) meter(0, got);
                return got;
            } finally {
                entering = false;
            }
        }

        @Override
        public int extractEnergy(int max, boolean simulate) { return 0; }

        @Override
        public int getEnergyStored() { return 0; }

        @Override
        public int getMaxEnergyStored() { return Integer.MAX_VALUE; }

        @Override
        public boolean canExtract() { return false; }

        @Override
        public boolean canReceive() { return true; }
    }
}
