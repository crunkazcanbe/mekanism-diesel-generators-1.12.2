package com.jambonbeurre78.mdg.machines;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.jambonbeurre78.mdg.GuiHandler;
import com.jambonbeurre78.mdg.MDG;
import com.jambonbeurre78.mdg.genset.MachineData;
import com.jambonbeurre78.mdg.genset.Multiblock;
import com.jambonbeurre78.mdg.genset.TileFormedPart;
import com.jambonbeurre78.mdg.registry.ModTab;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.EnumPushReaction;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.properties.PropertyInteger;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.resources.I18n;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.*;
import net.minecraft.util.math.*;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;

/**
 * A fuel machine (refinery, oil press, biodiesel reactor, oil blender, pumpjack): one item that places a whole
 * footprint of cells (cell 0 = the machine, the rest its body and ports); break any cell and the machine comes off.
 * Modified for the 1.12.2 port: facing in meta, cell index in the tile (as the gensets); based on Mekanism Diesel
 * Generators by JambonBeurre78 (Apache-2.0).
 */
public class BlockFuelMachine extends Block {
    public static final PropertyDirection FACING = PropertyDirection.create("facing", EnumFacing.Plane.HORIZONTAL);
    public static final PropertyInteger CELL = PropertyInteger.create("cell", 0, 63);
    private static boolean busy;
    private final String id;
    private List<BlockPos> cells;
    private List<List<AxisAlignedBB>[]> shapes;
    private Map<String, Integer> anim = Collections.emptyMap();

    public BlockFuelMachine(String id) {
        super(Material.IRON);
        this.id = id;
        setRegistryName(MDG.MODID, id);
        setTranslationKey(MDG.MODID + "." + id);
        setHardness(3.5f);
        setResistance(6f);
        setSoundType(SoundType.METAL);
        setHarvestLevel("pickaxe", 1);
        setLightOpacity(0);
        setCreativeTab(ModTab.INSTANCE);
        setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH).withProperty(CELL, 0));
    }

    public String id() { return id; }

    @SuppressWarnings("unchecked")
    private synchronized void load() {
        if (cells != null) return;
        List<BlockPos> c = new ArrayList<>();
        List<List<AxisAlignedBB>[]> s = new ArrayList<>();
        String path = "/data/mekanismdieselgenerators/fuel_machines/" + id + ".json";
        try (InputStream in = BlockFuelMachine.class.getResourceAsStream(path)) {
            JsonObject json = new JsonParser().parse(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            JsonArray cs = json.getAsJsonArray("cells"), ss = json.getAsJsonArray("shapes");
            for (int i = 0; i < cs.size(); i++) {
                JsonArray a = cs.get(i).getAsJsonArray();
                c.add(new BlockPos(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt()));
                List<int[]> boxes = new ArrayList<>();
                for (JsonElement b : ss.get(i).getAsJsonArray()) {
                    JsonArray bb = b.getAsJsonArray();
                    int[] box = new int[6];
                    for (int k = 0; k < 6; k++) box[k] = bb.get(k).getAsInt();
                    boxes.add(box);
                }
                List<AxisAlignedBB>[] byFacing = new List[4];
                for (EnumFacing f : EnumFacing.HORIZONTALS) byFacing[f.getHorizontalIndex()] = MachineData.shape(boxes, f);
                s.add(byFacing);
            }
            if (json.has("anim")) {
                Map<String, Integer> a = new LinkedHashMap<>();
                for (Map.Entry<String, JsonElement> en : json.getAsJsonObject("anim").entrySet()) a.put(en.getKey(), en.getValue().getAsInt());
                anim = a;
            }
        } catch (Exception e) {
            throw new IllegalStateException("Missing fuel machine data " + path, e);
        }
        shapes = s;
        cells = c;
    }

    public Map<String, Integer> animParts() {
        load();
        return anim;
    }

    public List<BlockPos> cells() {
        load();
        return cells;
    }

    public BlockPos cellPos(BlockPos main, EnumFacing facing, int cell) { return Multiblock.toWorld(main, facing, cells().get(cell)); }

    public static int cellIndex(IBlockAccess world, BlockPos pos) {
        TileEntity te = world.getTileEntity(pos);
        return te instanceof TileFormedPart ? ((TileFormedPart) te).cell() : 0;
    }

    public BlockPos mainPos(IBlockAccess world, BlockPos pos, IBlockState state) {
        int cell = cellIndex(world, pos);
        return cell <= 0 || cell >= cells().size() ? pos : Multiblock.origin(pos, state.getValue(FACING), cells().get(cell));
    }

    @Nullable
    public TileFuelMachine machine(IBlockAccess world, BlockPos pos, IBlockState state) {
        BlockPos m = mainPos(world, pos, state);
        if (world instanceof World && !((World) world).isBlockLoaded(m)) return null;
        TileEntity te = world.getTileEntity(m);
        return te instanceof TileFuelMachine ? (TileFuelMachine) te : null;
    }

    // ---- state

    @Override
    protected BlockStateContainer createBlockState() { return new BlockStateContainer(this, FACING, CELL); }

    @Override
    public IBlockState getStateFromMeta(int meta) { return getDefaultState().withProperty(FACING, EnumFacing.byHorizontalIndex(meta & 3)); }

    @Override
    public int getMetaFromState(IBlockState state) { return state.getValue(FACING).getHorizontalIndex(); }

    @Override
    public IBlockState getActualState(IBlockState state, IBlockAccess world, BlockPos pos) {
        return state.withProperty(CELL, Math.min(63, Math.max(0, cellIndex(world, pos))));
    }

    @Override
    public boolean hasTileEntity(IBlockState state) { return true; }

    @Override
    public TileEntity createTileEntity(World world, IBlockState state) {
        Integer pending = TileFormedPart.PENDING.get();
        return pending == null || pending == 0 ? new TileFuelMachine() : new TileFuelPart();
    }

    // ---- placing: room for the whole footprint, then the other cells

    public boolean hasRoom(World world, BlockPos main, EnumFacing facing) {
        for (int i = 1; i < cells().size(); i++) {
            BlockPos p = cellPos(main, facing, i);
            if (!world.getBlockState(p).getBlock().isReplaceable(world, p) || !world.getWorldBorder().contains(p) || p.getY() < 0 || p.getY() > 255) return false;
        }
        return true;
    }

    @Override
    public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing face, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
        return getDefaultState().withProperty(FACING, placer.getHorizontalFacing().getOpposite());
    }

    @Override
    public void onBlockPlacedBy(World world, BlockPos pos, IBlockState state, EntityLivingBase placer, ItemStack stack) {
        if (world.isRemote) return;
        EnumFacing facing = state.getValue(FACING);
        busy = true;
        try {
            for (int i = 1; i < cells().size(); i++) {
                TileFormedPart.PENDING.set(i);
                try {
                    world.setBlockState(cellPos(pos, facing, i), state, 3);
                } finally {
                    TileFormedPart.PENDING.remove();
                }
            }
        } finally {
            busy = false;
        }
    }

    /** the item: checks the footprint before placing */
    public static class ItemFuelMachine extends net.minecraft.item.ItemBlock {
        public ItemFuelMachine(BlockFuelMachine b) {
            super(b);
            setRegistryName(b.getRegistryName());
        }

        @Override
        public boolean placeBlockAt(ItemStack stack, EntityPlayer player, World world, BlockPos pos, EnumFacing side, float hx, float hy, float hz, IBlockState newState) {
            BlockFuelMachine b = (BlockFuelMachine) this.block;
            if (!b.hasRoom(world, pos, newState.getValue(FACING))) {
                if (!world.isRemote) player.sendStatusMessage(new TextComponentTranslation("message.mekanismdieselgenerators.fuel_machine.no_room"), true);
                return false;
            }
            return super.placeBlockAt(stack, player, world, pos, side, hx, hy, hz, newState);
        }

        @SideOnly(Side.CLIENT)
        @Override
        public void addInformation(ItemStack stack, @Nullable World world, List<String> tip, ITooltipFlag flag) {
            tip.add(net.minecraft.util.text.TextFormatting.GRAY + I18n.format("tile.mekanismdieselgenerators." + ((BlockFuelMachine) this.block).id + ".desc.name"));
        }
    }

    // ---- breaking any cell takes the machine off (one item back)

    @Override
    public void breakBlock(World world, BlockPos pos, IBlockState state) {
        if (!busy && !world.isRemote) {
            int cell = cellIndex(world, pos);
            EnumFacing facing = state.getValue(FACING);
            BlockPos main = cell <= 0 ? pos : Multiblock.origin(pos, facing, cells().get(Math.min(cell, cells().size() - 1)));
            TileEntity te = world.getTileEntity(main);
            if (te instanceof TileFuelMachine) ((TileFuelMachine) te).dropContents();
            busy = true;
            try {
                for (int i = 0; i < cells().size(); i++) {
                    BlockPos p = cellPos(main, facing, i);
                    if (p.equals(pos)) continue;
                    IBlockState s = world.getBlockState(p);
                    if (s.getBlock() == this && s.getValue(FACING) == facing && cellIndex(world, p) == i) world.setBlockState(p, Blocks.AIR.getDefaultState(), 3);
                }
            } finally {
                busy = false;
            }
        }
        super.breakBlock(world, pos, state);
    }

    @Override
    public Item getItemDropped(IBlockState state, Random rand, int fortune) { return net.minecraft.init.Items.AIR; }

    @Override
    public void harvestBlock(World world, EntityPlayer player, BlockPos pos, IBlockState state, @Nullable TileEntity te, ItemStack tool) {
        player.addStat(net.minecraft.stats.StatList.getBlockStats(this));
        player.addExhaustion(0.005f);
        spawnAsEntity(world, pos, new ItemStack(this));
    }

    @Override
    public ItemStack getPickBlock(IBlockState state, RayTraceResult target, World world, BlockPos pos, EntityPlayer player) { return new ItemStack(this); }

    // ---- shape

    @Nullable
    private List<AxisAlignedBB> shape(IBlockAccess world, BlockPos pos, IBlockState state) {
        load();
        int cell = cellIndex(world, pos);
        if (cell < 0 || cell >= shapes.size()) return null;
        List<AxisAlignedBB> v = shapes.get(cell)[state.getValue(FACING).getHorizontalIndex()];
        return v.isEmpty() ? null : v;
    }

    @Override
    public void addCollisionBoxToList(IBlockState state, World world, BlockPos pos, AxisAlignedBB box, List<AxisAlignedBB> out, @Nullable Entity e, boolean actual) {
        List<AxisAlignedBB> s = shape(world, pos, state);
        if (s == null) addCollisionBoxToList(pos, box, out, FULL_BLOCK_AABB);
        else for (AxisAlignedBB b : s) addCollisionBoxToList(pos, box, out, b);
    }

    @Nullable
    @Override
    public RayTraceResult collisionRayTrace(IBlockState state, World world, BlockPos pos, Vec3d start, Vec3d end) {
        List<AxisAlignedBB> s = shape(world, pos, state);
        if (s == null) return rayTrace(pos, start, end, FULL_BLOCK_AABB);
        RayTraceResult best = null;
        for (AxisAlignedBB b : s) {
            RayTraceResult r = rayTrace(pos, start, end, b);
            if (r != null && (best == null || r.hitVec.squareDistanceTo(start) < best.hitVec.squareDistanceTo(start))) best = r;
        }
        return best;
    }

    @Override
    public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    public boolean isFullCube(IBlockState state) { return false; }

    @Override
    public BlockRenderLayer getRenderLayer() { return BlockRenderLayer.CUTOUT; }

    @Override
    public BlockFaceShape getBlockFaceShape(IBlockAccess w, IBlockState s, BlockPos p, EnumFacing f) { return BlockFaceShape.UNDEFINED; }

    @Override
    public EnumPushReaction getPushReaction(IBlockState state) { return EnumPushReaction.BLOCK; }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
        TileFuelMachine be = machine(world, pos, state);
        if (be == null) return false;
        ItemStack held = player.getHeldItem(hand);
        if (!held.isEmpty() && net.minecraftforge.fluids.FluidUtil.getFluidHandler(held) != null) {
            if (!world.isRemote) net.minecraftforge.fluids.FluidUtil.interactWithFluidHandler(player, hand, be.handFluid());
            return true;
        }
        if (!world.isRemote) player.openGui(MDG.instance, GuiHandler.FUEL, world, be.getPos().getX(), be.getPos().getY(), be.getPos().getZ());
        return true;
    }
}
