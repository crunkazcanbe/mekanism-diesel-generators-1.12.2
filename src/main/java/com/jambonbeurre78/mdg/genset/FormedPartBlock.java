package com.jambonbeurre78.mdg.genset;

import com.jambonbeurre78.mdg.MDG;
import com.jambonbeurre78.mdg.registry.ModBlocks;
import net.minecraft.block.Block;
import net.minecraft.block.SoundType;
import net.minecraft.block.material.EnumPushReaction;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyDirection;
import net.minecraft.block.properties.PropertyInteger;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.stats.StatList;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.NonNullList;
import net.minecraft.util.math.*;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;

import com.jambonbeurre78.mdg.registry.ModFluids;
import net.minecraft.init.SoundEvents;
import net.minecraft.util.EnumHand;
import net.minecraft.util.SoundCategory;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;

import javax.annotation.Nullable;
import java.util.Locale;
import java.util.List;
import java.util.Random;

/**
 * One block per machine module (genset6_engine6, ...): every cell of an assembled machine is one of these, showing that
 * cell's piece of the big model. Facing in metadata, cell index in the tile (TileFormedPart). Breaking any part takes
 * the whole machine back apart into its construction blocks.
 * Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public class FormedPartBlock extends Block implements com.jambonbeurre78.mdg.exhaust.ExhaustConnectable {
    public static final PropertyDirection FACING = PropertyDirection.create("facing", EnumFacing.Plane.HORIZONTAL);
    /** the cell index, for the model only (extended state; 1.12.2 port: a listed 0..N property would blow up the state tables) */
    public static final net.minecraftforge.common.property.IUnlistedProperty<Integer> CELL = new net.minecraftforge.common.property.IUnlistedProperty<Integer>() {
        @Override public String getName() { return "cell"; }
        @Override public boolean isValid(Integer v) { return v != null; }
        @Override public Class<Integer> getType() { return Integer.class; }
        @Override public String valueToString(Integer v) { return String.valueOf(v); }
    };
    public final MachineType type;
    public final MachineType.ModuleDef module;

    public FormedPartBlock(MachineType type, MachineType.ModuleDef module) {
        super(Material.IRON);
        this.type = type;
        this.module = module;
        String name = type.id() + "_" + module.name();
        setRegistryName(MDG.MODID, name);
        setTranslationKey(MDG.MODID + "." + name);
        setHardness(4f);
        setResistance(8f);
        setSoundType(SoundType.METAL);
        setHarvestLevel("pickaxe", 1);
        setLightOpacity(0);
        setDefaultState(this.blockState.getBaseState().withProperty(FACING, EnumFacing.NORTH));
    }

    @Override
    protected BlockStateContainer createBlockState() {
        return new net.minecraftforge.common.property.ExtendedBlockState(this, new net.minecraft.block.properties.IProperty[]{FACING},
                new net.minecraftforge.common.property.IUnlistedProperty[]{CELL});
    }

    // ---- state: facing in meta, cell from the tile

    @Override
    public IBlockState getStateFromMeta(int meta) { return getDefaultState().withProperty(FACING, EnumFacing.byHorizontalIndex(meta & 3)); }

    @Override
    public int getMetaFromState(IBlockState state) { return state.getValue(FACING).getHorizontalIndex(); }

    @Override
    public IBlockState getExtendedState(IBlockState state, IBlockAccess world, BlockPos pos) {
        return state instanceof net.minecraftforge.common.property.IExtendedBlockState
                ? ((net.minecraftforge.common.property.IExtendedBlockState) state).withProperty(CELL, cellIndex(world, pos)) : state;
    }

    /** the cell index at pos, or -1 if its tile is not there (yet) */
    public static int cellIndex(IBlockAccess world, BlockPos pos) {
        TileEntity te = world.getTileEntity(pos);      // Forge: ChunkCache never creates tiles off-thread
        return te instanceof TileFormedPart ? ((TileFormedPart) te).cell() : -1;
    }

    @Nullable
    public MachineData.Cell cellAt(IBlockAccess world, BlockPos pos) {
        int c = cellIndex(world, pos);
        return c < 0 ? null : MachineData.get(this.type).cell(this.module.name(), c);
    }

    @Nullable
    public BlockPos controllerPos(IBlockAccess world, BlockPos pos, IBlockState state) {
        MachineData.Cell c = cellAt(world, pos);
        if (c == null) return null;
        EnumFacing facing = state.getValue(FACING);
        return Multiblock.toWorld(Multiblock.origin(pos, facing, c.local), facing, MachineData.get(this.type).controller);
    }

    @Override
    public boolean hasTileEntity(IBlockState state) { return true; }

    @Override
    public TileEntity createTileEntity(World world, IBlockState state) {
        Integer pending = TileFormedPart.PENDING.get();
        MachineData data = MachineData.get(this.type);
        MachineData.Cell c = pending == null ? null : data.cell(this.module.name(), pending);
        if (c != null && c.local.equals(data.controller))
            return this.type.refineryUnit() || this.type == MachineType.SEPARATOR ? new com.jambonbeurre78.mdg.process.TileRefineryUnit(this.type)
                    : this.type.isProcess() ? new TileProcessController(this.type) : new TileGensetController(this.type);
        return new TileFormedPart();
    }

    @Nullable
    public TileGensetController controller(IBlockAccess world, BlockPos pos, IBlockState state) {
        BlockPos p = controllerPos(world, pos, state);
        if (p == null || world instanceof World && !((World) world).isBlockLoaded(p)) return null;
        TileEntity te = world.getTileEntity(p);
        return te instanceof TileGensetController ? (TileGensetController) te : null;
    }

    // ---- using the machine: right-click opens the engine screen, sneak + right-click prints its status

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
        if (this.type.refineryUnit() || this.type == MachineType.SEPARATOR) {
            BlockPos cp = controllerPos(world, pos, state);
            TileEntity te = cp == null ? null : world.getTileEntity(cp);
            if (!(te instanceof com.jambonbeurre78.mdg.process.TileRefineryUnit)) return false;
            com.jambonbeurre78.mdg.process.TileRefineryUnit ru = (com.jambonbeurre78.mdg.process.TileRefineryUnit) te;
            ItemStack held = player.getHeldItem(hand);
            if (!held.isEmpty() && FluidUtil.getFluidHandler(held) != null) {
                if (!world.isRemote) {
                    for (int i = 0; i < MachineData.get(this.type).ports.size(); i++) {
                        net.minecraftforge.fluids.capability.IFluidHandler h = ru.fluidPort(i);
                        if (h != null && FluidUtil.interactWithFluidHandler(player, hand, h)) break;
                    }
                }
                return true;
            }
            if (world.isRemote) return true;
            if (player.isSneaking()) for (ITextComponent line : ru.statusLines()) player.sendMessage(line);
            else player.openGui(com.jambonbeurre78.mdg.MDG.instance, com.jambonbeurre78.mdg.GuiHandler.UNIT, world, cp.getX(), cp.getY(), cp.getZ());
            return true;
        }
        if (this.type.isProcess()) {
            BlockPos cp = controllerPos(world, pos, state);
            TileEntity te = cp == null ? null : world.getTileEntity(cp);
            if (!(te instanceof TileProcessController)) return false;
            TileProcessController pc = (TileProcessController) te;
            ItemStack held = player.getHeldItem(hand);
            if (!held.isEmpty() && FluidUtil.getFluidHandler(held) != null) {
                if (!world.isRemote) FluidUtil.interactWithFluidHandler(player, hand, this.type == MachineType.DIGESTER ? pc.fluidIn : this.type.isMotor() ? pc.coldIn : pc.hotIn);
                return true;
            }
            if (!held.isEmpty() && this.type == MachineType.DIGESTER && TileProcessController.compostChance(held) > 0) {
                if (!world.isRemote) player.setHeldItem(hand, pc.items().insertItem(0, held, false));
                return true;
            }
            if (world.isRemote) return true;
            if (player.isSneaking()) for (ITextComponent line : ((TileProcessController) te).statusLines()) player.sendMessage(line);
            else player.openGui(com.jambonbeurre78.mdg.MDG.instance, com.jambonbeurre78.mdg.GuiHandler.PROCESS, world, cp.getX(), cp.getY(), cp.getZ());
            return true;
        }
        TileGensetController be = controller(world, pos, state);
        if (be == null) return false;
        ItemStack stack = player.getHeldItem(hand);
        if (!stack.isEmpty() && be.maintenance().accepts(stack)) {
            if (!world.isRemote) {
                Maintenance.Part broken = be.maintenance().broken();
                boolean part = broken != null && stack.getItem() == broken.item();
                if (be.service(stack)) {
                    if (!player.capabilities.isCreativeMode) stack.shrink(1);
                    world.playSound(null, pos, part ? SoundEvents.BLOCK_ANVIL_USE : SoundEvents.ITEM_BUCKET_EMPTY, SoundCategory.BLOCKS, 1f, 1f);
                    player.sendStatusMessage(new TextComponentTranslation(part ? "message.mekanismdieselgenerators.repaired" : "message.mekanismdieselgenerators.oil",
                            String.format(Locale.ROOT, "%.0f", be.maintenance().oil() * 100)), true);
                } else {
                    player.sendStatusMessage(new TextComponentTranslation("message.mekanismdieselgenerators.oil_full"), true);
                }
            }
            return true;
        }
        if (!stack.isEmpty() && FluidUtil.getFluidHandler(stack) != null) {
            // a bucket / tank item: water goes to the cooling circuit, anything else into the fuel port
            FluidStack inside = FluidUtil.getFluidContained(stack);
            boolean water = inside != null && ModFluids.isWater(inside.getFluid());
            if (!world.isRemote) FluidUtil.interactWithFluidHandler(player, hand, water ? be.coldPort : be.fuelPort);
            return true;
        }
        if (world.isRemote) return true;
        if (player.isSneaking()) for (ITextComponent line : be.statusLines()) player.sendMessage(line);
        else player.openGui(com.jambonbeurre78.mdg.MDG.instance, com.jambonbeurre78.mdg.GuiHandler.GENSET, world, be.getPos().getX(), be.getPos().getY(), be.getPos().getZ());
        return true;
    }

    @Override
    public boolean connectsExhaust(IBlockAccess world, BlockPos pos, IBlockState state, EnumFacing side) {
        if (side != EnumFacing.UP) return false;
        MachineData.Cell c = cellAt(world, pos);
        return c != null && c.local.equals(MachineData.get(this.type).outlet);
    }

    @Override
    public boolean hasComparatorInputOverride(IBlockState state) { return true; }

    @Override
    public int getComparatorInputOverride(IBlockState state, World world, BlockPos pos) {
        MachineData.Cell c = cellAt(world, pos);
        if (c == null || !ControllerCategory.isController(c.symbol)) return 0;
        TileGensetController be = controller(world, pos, state);
        return be == null ? 0 : be.comparatorLevel();
    }

    // ---- looks and shape: air cells are invisible and walk-through; the rest are full cubes (as the original without
    // per-cell shapes in its layout data)

    private boolean airCell(IBlockAccess world, BlockPos pos) {
        MachineData.Cell c = cellAt(world, pos);
        return c != null && (c.airCell() || !c.hasModel);
    }

    @Override
    public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    public boolean isFullCube(IBlockState state) { return false; }

    @Override
    public BlockRenderLayer getRenderLayer() { return BlockRenderLayer.CUTOUT; }

    @Override
    public BlockFaceShape getBlockFaceShape(IBlockAccess world, IBlockState state, BlockPos pos, EnumFacing face) { return BlockFaceShape.UNDEFINED; }

    @Override
    public boolean shouldSideBeRendered(IBlockState state, IBlockAccess world, BlockPos pos, EnumFacing side) { return true; }

    @Nullable
    @Override
    public AxisAlignedBB getCollisionBoundingBox(IBlockState state, IBlockAccess world, BlockPos pos) {
        return airCell(world, pos) ? NULL_AABB : FULL_BLOCK_AABB;
    }

    @Override
    public void addCollisionBoxToList(IBlockState state, World world, BlockPos pos, AxisAlignedBB box, List<AxisAlignedBB> out, @Nullable Entity entity, boolean actual) {
        MachineData.Cell c = cellAt(world, pos);
        if (c == null || c.airCell() || !c.hasModel) return;
        List<AxisAlignedBB> s = MachineData.get(this.type).shape(c, state.getValue(FACING));
        if (s == null) addCollisionBoxToList(pos, box, out, FULL_BLOCK_AABB);
        else for (AxisAlignedBB b : s) addCollisionBoxToList(pos, box, out, b);
    }

    @Nullable
    @Override
    public RayTraceResult collisionRayTrace(IBlockState state, World world, BlockPos pos, Vec3d start, Vec3d end) {
        MachineData.Cell c = cellAt(world, pos);
        if (c != null && (c.airCell() || !c.hasModel)) return null;      // look straight through the empty spots
        List<AxisAlignedBB> s = c == null ? null : MachineData.get(this.type).shape(c, state.getValue(FACING));
        if (s == null) return rayTrace(pos, start, end, FULL_BLOCK_AABB);
        RayTraceResult best = null;
        for (AxisAlignedBB b : s) {
            RayTraceResult r = rayTrace(pos, start, end, b);
            if (r != null && (best == null || r.hitVec.squareDistanceTo(start) < best.hitVec.squareDistanceTo(start))) best = r;
        }
        return best;
    }

    /** ladder spots in the layout (none in the shipped data yet): climb like the original */
    @Override
    public void onEntityCollision(World world, BlockPos pos, IBlockState state, Entity entity) {
        if (!(entity instanceof EntityLivingBase) || (entity instanceof EntityPlayer && ((EntityPlayer) entity).isSpectator())) return;
        MachineData.Cell c = cellAt(world, pos);
        List<AxisAlignedBB> ladder = c == null ? null : MachineData.get(this.type).ladder(c, state.getValue(FACING));
        if (ladder == null) return;
        AxisAlignedBB box = entity.getEntityBoundingBox().grow(0.06, 0, 0.06).offset(-pos.getX(), -pos.getY(), -pos.getZ());
        boolean touching = false;
        for (AxisAlignedBB part : ladder) touching |= part.intersects(box);
        if (!touching) return;
        entity.fallDistance = 0;
        double vy = Math.max(entity.motionY, -0.15);
        if (entity.collidedHorizontally) vy = 0.2;
        else if (entity.isSneaking() && vy < 0) vy = 0;
        entity.motionX = MathHelper.clamp(entity.motionX, -0.15, 0.15);
        entity.motionY = vy;
        entity.motionZ = MathHelper.clamp(entity.motionZ, -0.15, 0.15);
    }

    @Override
    public EnumPushReaction getPushReaction(IBlockState state) { return EnumPushReaction.BLOCK; }

    // ---- drops: the construction block this cell was built from

    @Override
    public Item getItemDropped(IBlockState state, Random rand, int fortune) { return net.minecraft.init.Items.AIR; }

    @Override
    public void getDrops(NonNullList<ItemStack> drops, IBlockAccess world, BlockPos pos, IBlockState state, int fortune) {
        ItemStack s = constructionStack(cellAt(world, pos));      // explosions: the tile is still there
        if (!s.isEmpty()) drops.add(s);
    }

    @Override
    public void harvestBlock(World world, EntityPlayer player, BlockPos pos, IBlockState state, @Nullable TileEntity te, ItemStack tool) {
        player.addStat(StatList.getBlockStats(this));
        player.addExhaustion(0.005f);
        if (te instanceof TileFormedPart) {
            ItemStack s = constructionStack(MachineData.get(this.type).cell(this.module.name(), ((TileFormedPart) te).cell()));
            if (!s.isEmpty()) spawnAsEntity(world, pos, s);
        }
    }

    @Override
    public ItemStack getPickBlock(IBlockState state, RayTraceResult target, World world, BlockPos pos, EntityPlayer player) {
        return constructionStack(cellAt(world, pos));
    }

    private static ItemStack constructionStack(@Nullable MachineData.Cell c) {
        if (c == null || c.airCell()) return ItemStack.EMPTY;
        Block b = ModBlocks.construction(c.symbol);
        return b == null ? ItemStack.EMPTY : new ItemStack(b);
    }

    // ---- break one part, the machine comes apart

    @Override
    public void breakBlock(World world, BlockPos pos, IBlockState state) {
        int c = cellIndex(world, pos);
        if (c >= 0) Multiblock.disassemble(world, pos, this, state.getValue(FACING), c);
        super.breakBlock(world, pos, state);
    }
}
