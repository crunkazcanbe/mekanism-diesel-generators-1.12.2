package com.jambonbeurre78.mdg.worldgen;

import com.jambonbeurre78.mdg.Config;
import com.jambonbeurre78.mdg.MDG;
import com.jambonbeurre78.mdg.machines.OilDeposit;
import com.jambonbeurre78.mdg.genset.Multiblock;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.WorldServer;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.IChunkProvider;
import net.minecraft.world.gen.IChunkGenerator;
import net.minecraft.world.gen.structure.StructureBoundingBox;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraftforge.common.BiomeDictionary;
import net.minecraftforge.common.BiomeDictionary.Type;
import net.minecraftforge.fml.common.IWorldGenerator;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import javax.annotation.Nullable;
import java.util.*;

/**
 * Generated offshore platforms and refinery sites (upstream 1.5.0) for 1.12.2 worlds, OTG / BOP / Biome Bundle included:
 * <ul>
 * <li>Where: one candidate per region (spacing x spacing chunks, random offset kept off the region edge, like the
 * original's random_spread), decided from the seed and the biome provider only (no chunk is generated to decide).
 * Platform: deep ocean (BiomeDictionary OCEAN, base height below -1.4) with oil under it (OilDeposit). Refinery:
 * plains, savanna, desert, badlands, taiga, snowy plains, forest (BiomeDictionary types), no ocean / river / beach /
 * mountain in its 25 probes.</li>
 * <li>How: an IWorldGenerator (OTG and vanilla call it while populating) only notes that a chunk touched a site; the
 * server tick builds those chunk columns afterwards, a few milliseconds per tick (Config worldgenMsPerTick), only
 * when the chunk and its neighbours are loaded; the to-do list is saved with the world. Nothing ever loads a chunk.</li>
 * <li>The refinery's ground height is taken once, from the first of its chunks to be generated.</li>
 * <li>Hill plants (HillPlantGen, opt-in) use the same to-do list and tick budget.</li>
 * </ul>
 * New in the 1.12.2 port (the original uses 1.18+ structure sets); based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
@Mod.EventBusSubscriber(modid = MDG.MODID)
public final class SiteGen implements IWorldGenerator {
    public static final SiteGen INSTANCE = new SiteGen();
    private static final long SALT_RIG = 1584272310L, SALT_REFINERY = 1771203911L;

    private SiteGen() {}

    // ---- the plan (deterministic per seed)

    /** a site candidate of a region: centre block x, z */
    @Nullable
    static int[] candidate(long seed, Sites.Kind kind, int rx, int rz) {
        int spacing = kind.offshore() ? Config.RIG_SPACING : Config.REFINERY_SPACING, sep = Math.min(spacing - 1, kind.offshore() ? 24 : 24);
        Random r = new Random(rx * 341873128712L + rz * 132897987541L + seed + (kind.offshore() ? SALT_RIG : SALT_REFINERY));
        int cx = rx * spacing + r.nextInt(spacing - sep), cz = rz * spacing + r.nextInt(spacing - sep);
        return new int[]{cx * 16 + 8, cz * 16 + 8};
    }

    private static boolean deepOcean(Biome b) { return BiomeDictionary.hasType(b, Type.OCEAN) && b.getBaseHeight() <= -1.4f; }

    private static boolean land(Biome b) {
        if (BiomeDictionary.hasType(b, Type.OCEAN) || BiomeDictionary.hasType(b, Type.RIVER) || BiomeDictionary.hasType(b, Type.BEACH)
                || BiomeDictionary.hasType(b, Type.MOUNTAIN) || BiomeDictionary.hasType(b, Type.SWAMP) || BiomeDictionary.hasType(b, Type.JUNGLE)
                || BiomeDictionary.hasType(b, Type.NETHER) || BiomeDictionary.hasType(b, Type.END) || BiomeDictionary.hasType(b, Type.MUSHROOM)) return false;
        return BiomeDictionary.hasType(b, Type.PLAINS) || BiomeDictionary.hasType(b, Type.SAVANNA) || BiomeDictionary.hasType(b, Type.SANDY)
                || BiomeDictionary.hasType(b, Type.MESA) || BiomeDictionary.hasType(b, Type.CONIFEROUS) || BiomeDictionary.hasType(b, Type.FOREST)
                || BiomeDictionary.hasType(b, Type.SNOWY) && !BiomeDictionary.hasType(b, Type.HILLS);
    }

    /** does the candidate pass (biomes, oil)? only the biome provider is asked */
    static boolean accepts(World world, Sites.Kind kind, int x, int z) {
        if (world.provider.getDimension() != 0) return false;
        int hx = kind.sx / 2, hz = kind.sz / 2, bad = 0;
        if (kind.offshore()) {
            int[][] probes = {{0, 0}, {-hx, -hz}, {hx, -hz}, {-hx, hz}, {hx, hz}};
            for (int[] p : probes) if (!deepOcean(world.getBiomeProvider().getBiome(new BlockPos(x + p[0], 0, z + p[1])))) return false;
            ChunkPos drive = new ChunkPos(new BlockPos(x - hx + 19, 0, z - hz + 11));
            return OilDeposit.richness(world.getSeed(), drive, OilDeposit.basin(world.getBiomeProvider().getBiome(new BlockPos(x - hx + 19, 0, z - hz + 11)))) > 0;
        }
        for (int i = 0; i < 5; i++)
            for (int k = 0; k < 5; k++) {
                Biome b = world.getBiomeProvider().getBiome(new BlockPos(x - hx + i * kind.sx / 4, 0, z - hz + k * kind.sz / 4));
                if (!land(b) && (i == 2 && k == 2 || ++bad > 2)) return false;
            }
        return true;
    }

    // ---- saved state: accepted sites (kind, centre, origin once known) and the chunks still to build

    public static final class Data extends WorldSavedData {
        static final String NAME = MDG.MODID + "_sites";
        final Map<Long, NBTTagCompound> sites = new HashMap<>();       // key: kind << 60 ^ region key
        final LinkedHashSet<Long> pending = new LinkedHashSet<>();     // chunk keys
        final Map<Long, List<Long>> chunkSites = new HashMap<>();      // chunk -> site keys

        public Data(String name) { super(name); }

        @Override
        public void readFromNBT(NBTTagCompound tag) {
            NBTTagList l = tag.getTagList("Sites", 10);
            for (int i = 0; i < l.tagCount(); i++) sites.put(l.getCompoundTagAt(i).getLong("K"), l.getCompoundTagAt(i));
            NBTTagList p = tag.getTagList("Pending", 10);
            for (int i = 0; i < p.tagCount(); i++) {
                NBTTagCompound c = p.getCompoundTagAt(i);
                long ck = c.getLong("C");
                pending.add(ck);
                List<Long> ks = new ArrayList<>();
                for (long k : longs(c.getTagList("S", 4))) ks.add(k);
                chunkSites.put(ck, ks);
            }
        }

        private static long[] longs(NBTTagList l) {
            long[] a = new long[l.tagCount()];
            for (int i = 0; i < a.length; i++) a[i] = ((net.minecraft.nbt.NBTTagLong) l.get(i)).getLong();
            return a;
        }

        @Override
        public NBTTagCompound writeToNBT(NBTTagCompound tag) {
            NBTTagList l = new NBTTagList();
            for (NBTTagCompound c : sites.values()) l.appendTag(c);
            tag.setTag("Sites", l);
            NBTTagList p = new NBTTagList();
            for (long ck : pending) {
                NBTTagCompound c = new NBTTagCompound();
                c.setLong("C", ck);
                NBTTagList s = new NBTTagList();
                for (long k : chunkSites.getOrDefault(ck, Collections.emptyList())) s.appendTag(new net.minecraft.nbt.NBTTagLong(k));
                c.setTag("S", s);
                p.appendTag(c);
            }
            tag.setTag("Pending", p);
            return tag;
        }
    }

    public static Data data(World world) {
        Data d = (Data) world.getPerWorldStorage().getOrLoadData(Data.class, Data.NAME);
        if (d == null) {
            d = new Data(Data.NAME);
            world.getPerWorldStorage().setData(Data.NAME, d);
        }
        return d;
    }

    private static long siteKey(Sites.Kind kind, int rx, int rz) { return (long) kind.ordinal() << 60 ^ ChunkPos.asLong(rx, rz) & 0x0FFFFFFFFFFFFFFFL; }

    // ---- population: note the chunk

    private static final Map<Long, Boolean> VERDICT = Collections.synchronizedMap(new LinkedHashMap<Long, Boolean>() {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, Boolean> e) { return size() > 1024; }
    });

    @Override
    public void generate(Random random, int chunkX, int chunkZ, World world, IChunkGenerator gen, IChunkProvider provider) {
        if (world.isRemote || world.provider.getDimension() != 0 || !world.getWorldInfo().isMapFeaturesEnabled()) return;
        if (!Config.WORLDGEN_RIG && !Config.WORLDGEN_REFINERY && !Config.HILL_PLANT) return;
        // the population area of a chunk (vanilla convention: +8)
        int bx = chunkX * 16 + 8, bz = chunkZ * 16 + 8;
        List<Long> touching = new ArrayList<>();
        for (Sites.Kind kind : new Sites.Kind[]{Sites.Kind.OFFSHORE, Sites.Kind.REFINERY}) {
            if (kind.offshore() ? !Config.WORLDGEN_RIG : !Config.WORLDGEN_REFINERY) continue;
            int spacing = kind.offshore() ? Config.RIG_SPACING : Config.REFINERY_SPACING;
            int rx0 = Math.floorDiv(chunkX, spacing), rz0 = Math.floorDiv(chunkZ, spacing);
            for (int rx = rx0 - 1; rx <= rx0 + 1; rx++) {
                for (int rz = rz0 - 1; rz <= rz0 + 1; rz++) {
                    int[] c = candidate(world.getSeed(), kind, rx, rz);
                    int m = kind.offshore() ? 1 : Sites.SKIRT + 1, hx = kind.sx / 2 + m, hz = kind.sz / 2 + m;
                    if (bx + 15 < c[0] - hx || bx > c[0] + hx || bz + 15 < c[1] - hz || bz > c[1] + hz) continue;
                    long key = siteKey(kind, rx, rz);
                    Boolean ok = VERDICT.get(key);
                    if (ok == null) VERDICT.put(key, ok = accepts(world, kind, c[0], c[1]));
                    if (!ok) continue;
                    Data d = data(world);
                    if (!d.sites.containsKey(key)) {
                        NBTTagCompound s = new NBTTagCompound();
                        s.setLong("K", key);
                        s.setInteger("Kind", kind.ordinal());
                        s.setInteger("X", c[0]);
                        s.setInteger("Z", c[1]);
                        s.setBoolean("Red", kind.offshore() && new Random(key).nextBoolean());
                        d.sites.put(key, s);
                        d.markDirty();
                        MDG.LOG.info("generated {} at {} {}", kind.prefix, c[0], c[1]);
                        if (!kind.offshore()) HvGen.siteAccepted(world, c[0], c[1]);
                    }
                    touching.add(key);
                }
            }
        }
        if (Config.HILL_PLANT) HillPlantGen.touching(world, chunkX, chunkZ, data(world), touching);
        if (touching.isEmpty()) return;
        Data d = data(world);
        long ck = ChunkPos.asLong(chunkX, chunkZ);
        d.pending.add(ck);
        d.chunkSites.put(ck, touching);
        d.markDirty();
    }

    // ---- building, a little each tick

    @SubscribeEvent
    public static void tick(TickEvent.WorldTickEvent e) {
        if (e.phase != TickEvent.Phase.END || e.world.isRemote || e.world.provider.getDimension() != 0) return;
        Data d = data(e.world);
        if (d.pending.isEmpty()) return;
        long end = System.nanoTime() + Config.WORLDGEN_MS_PER_TICK * 1_000_000L;
        int tried = 0;
        Iterator<Long> it = d.pending.iterator();
        List<Long> later = new ArrayList<>();
        while (it.hasNext() && System.nanoTime() < end && tried++ < 64) {
            long ck = it.next();
            int cx = (int) ck, cz = (int) (ck >> 32);
            BlockPos centre = new BlockPos(cx * 16 + 16, 64, cz * 16 + 16);
            it.remove();
            if (!e.world.isAreaLoaded(centre, 24)) {      // the chunk and its neighbours, or later: to the back, so a site left half built does not hold up the next one
                later.add(ck);
                continue;
            }
            long t0 = System.nanoTime();
            for (long key : d.chunkSites.getOrDefault(ck, Collections.emptyList())) {
                NBTTagCompound s = d.sites.get(key);
                if (s != null) build(e.world, s, cx, cz, d);
            }
            long ms = (System.nanoTime() - t0) / 1_000_000;
            if (ms > 100) MDG.LOG.info("site chunk {} {} took {} ms", cx, cz, ms);
            d.chunkSites.remove(ck);
            d.markDirty();
        }
        d.pending.addAll(later);
    }

    private static void build(World world, NBTTagCompound s, int cx, int cz, Data d) {
        if (s.getBoolean("Hill")) {
            HillPlantGen.build(world, s, cx, cz, d);
            return;
        }
        Sites.Kind kind = Sites.Kind.values()[s.getInteger("Kind")];
        if (kind == Sites.Kind.OFFSHORE && s.getBoolean("Red")) kind = Sites.Kind.OFFSHORE_RED;
        int x = s.getInteger("X"), z = s.getInteger("Z");
        if (!s.hasKey("Y")) {
            int y = world.getSeaLevel() - Sites.OFFSHORE_SEA_Y;
            if (kind == Sites.Kind.REFINERY) {
                int sum = 0;
                for (int i = 0; i < 4; i++) sum += world.getHeight(cx * 16 + 8 + (i & 1) * 8, cz * 16 + 8 + (i >> 1) * 8) - 1;
                y = Math.max(world.getSeaLevel() + 1, Math.min(world.getSeaLevel() + 6, sum / 4));      // low and flat: the earthworks blend it in
            }
            s.setInteger("Y", y);
            d.markDirty();
        }
        BlockPos origin = kind.offshore() ? Sites.origin(kind, world, x, z, 0) : new BlockPos(x - kind.sx / 2, s.getInteger("Y"), z - kind.sz / 2);
        StructureBoundingBox clip = new StructureBoundingBox(cx * 16 + 8, com.jambonbeurre78.mdg.util.WorldHeights.minY(world), cz * 16 + 8, cx * 16 + 23, com.jambonbeurre78.mdg.util.WorldHeights.topY(world), cz * 16 + 23);
        final Sites.Kind k = kind;
        Multiblock.quietly(() -> Sites.place(world, k, origin, clip));
        for (int fx = clip.minX >> 4; fx <= clip.maxX >> 4; fx++)
            for (int fz = clip.minZ >> 4; fz <= clip.maxZ >> 4; fz++) FastSet.finish(world, fx, fz);
    }

    /** /mdg locate: the nearest accepted candidate (biome provider only) within maxRegions regions */
    @Nullable
    public static BlockPos locate(World world, Sites.Kind kind, BlockPos from, int maxRegions) { return locate(world, kind, from, maxRegions, false); }

    /** redOnly: the nearest platform that generates in the red colour */
    @Nullable
    public static BlockPos locate(World world, Sites.Kind kind, BlockPos from, int maxRegions, boolean redOnly) {
        int spacing = kind.offshore() ? Config.RIG_SPACING : Config.REFINERY_SPACING;
        int rx0 = Math.floorDiv(from.getX() >> 4, spacing), rz0 = Math.floorDiv(from.getZ() >> 4, spacing);
        BlockPos best = null;
        double bestD = Double.MAX_VALUE;
        for (int r = 0; r <= maxRegions; r++) {
            for (int rx = rx0 - r; rx <= rx0 + r; rx++) {
                for (int rz = rz0 - r; rz <= rz0 + r; rz++) {
                    if (Math.max(Math.abs(rx - rx0), Math.abs(rz - rz0)) != r) continue;
                    int[] c = candidate(world.getSeed(), kind, rx, rz);
                    if (redOnly && !(kind.offshore() && new Random(siteKey(kind, rx, rz)).nextBoolean())) continue;
                    if (!accepts(world, kind, c[0], c[1])) continue;
                    double dd = from.distanceSq(c[0], from.getY(), c[1]);
                    if (dd < bestD) {
                        bestD = dd;
                        best = new BlockPos(c[0], world.getSeaLevel(), c[1]);
                    }
                }
            }
            if (best != null) return best;
        }
        return null;
    }

    /** the generated (or /mdg spawn) refinery / platform whose box holds p: {kind, origin}, or null (/mdg dangling) */
    @Nullable
    public static Object[] siteAt(World world, BlockPos p) {
        for (NBTTagCompound s : data(world).sites.values()) {
            if (s.getBoolean("Hill") || !s.hasKey("Y") && s.getInteger("Kind") == Sites.Kind.REFINERY.ordinal()) continue;
            Sites.Kind kind = Sites.Kind.values()[s.getInteger("Kind")];
            if (kind == Sites.Kind.OFFSHORE && s.getBoolean("Red")) kind = Sites.Kind.OFFSHORE_RED;
            BlockPos origin = kind.offshore() ? Sites.origin(kind, world, s.getInteger("X"), s.getInteger("Z"), 0) : new BlockPos(s.getInteger("X") - kind.sx / 2, s.getInteger("Y"), s.getInteger("Z") - kind.sz / 2);
            if (Sites.box(kind, origin).isVecInside(p)) return new Object[]{kind, origin};
        }
        return null;
    }

    /** /mdg spawn: the whole site at once, centred on pos (loads chunks: for testing) */
    public static int spawnNow(WorldServer world, Sites.Kind kind, BlockPos centre) {
        int y = kind.offshore() ? 0 : world.getHeight(centre.getX(), centre.getZ()) - 1;
        BlockPos origin = Sites.origin(kind, world, centre.getX(), centre.getZ(), y);
        StructureBoundingBox box = Sites.box(kind, origin);
        int[] n = {0};
        // every chunk loaded first, then one chunk column at a time as natural generation builds it (one call over the
        // whole box generated chunks while it wrote into them: motors / pumps got a second, stale tile that kept their
        // Create shafts stopped - the W50 oil loop pumps among them)
        for (int x = box.minX >> 4; x <= box.maxX >> 4; x++)
            for (int z = box.minZ >> 4; z <= box.maxZ >> 4; z++) world.getChunk(x, z);
        for (int x = box.minX >> 4; x <= box.maxX >> 4; x++)
            for (int z = box.minZ >> 4; z <= box.maxZ >> 4; z++) {
                StructureBoundingBox col = new StructureBoundingBox(Math.max(box.minX, x << 4), box.minY, Math.max(box.minZ, z << 4),
                        Math.min(box.maxX, (x << 4) + 15), box.maxY, Math.min(box.maxZ, (z << 4) + 15));
                Multiblock.quietly(() -> n[0] += Sites.place(world, kind, origin, col));
            }
        Data d = data(world);      // noted (never built again: no chunk lists it), so /mdg dangling finds its template
        NBTTagCompound s = new NBTTagCompound();
        long key = 1L << 59 ^ origin.toLong();
        s.setLong("K", key);
        s.setInteger("Kind", kind == Sites.Kind.OFFSHORE_RED ? Sites.Kind.OFFSHORE.ordinal() : kind.ordinal());
        s.setBoolean("Red", kind == Sites.Kind.OFFSHORE_RED);
        s.setInteger("X", origin.getX() + kind.sx / 2);
        s.setInteger("Z", origin.getZ() + kind.sz / 2);
        s.setInteger("Y", origin.getY());
        d.sites.put(key, s);
        d.markDirty();
        for (int x = box.minX >> 4; x <= box.maxX >> 4; x++)
            for (int z = box.minZ >> 4; z <= box.maxZ >> 4; z++) FastSet.finish(world, x, z);
        return n[0];
    }
}
