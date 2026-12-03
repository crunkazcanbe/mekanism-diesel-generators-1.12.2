package com.jambonbeurre78.mdg.compat.create;

import com.jambonbeurre78.mdg.MDG;
import com.jambonbeurre78.mdg.genset.MachineType;
import com.jambonbeurre78.mdg.registry.ModTab;
import net.minecraft.block.Block;
import net.minecraft.block.BlockHorizontal;
import net.minecraft.block.material.Material;
import net.minecraft.block.properties.PropertyEnum;
import net.minecraft.block.state.BlockFaceShape;
import net.minecraft.block.state.BlockStateContainer;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.util.ITooltipFlag;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.BlockRenderLayer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.EnumHand;
import net.minecraft.util.IStringSerializable;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentTranslation;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.IBlockAccess;
import net.minecraft.world.World;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Locale;

/**
 * Locomotive engine (Create trains): a block for a carriage; while the train exists it plays the chosen genset's
 * start / notch sounds from the train's speed and acceleration and smokes (TrainEngineClient). Right click: next engine.
 * 1.12.2 port of upstream compat/create/TrainEngineBlock; based on Mekanism
 * Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public class TrainEngineBlock extends Block {
    public enum Engine implements IStringSerializable {
        V16(MachineType.GENSET), V12(MachineType.GENSET12), V8(MachineType.GENSET8), I6(MachineType.GENSET6), TDI(MachineType.TDI);

        public final MachineType type;

        Engine(MachineType type) { this.type = type; }

        @Override
        public String getName() { return name().toLowerCase(Locale.ROOT); }

        Engine next() { return values()[(ordinal() + 1) % values().length]; }
    }

    public static final PropertyEnum<Engine> ENGINE = PropertyEnum.create("engine", Engine.class);
    public TrainEngineBlock() {
        super(Material.IRON);
        setRegistryName(MDG.MODID, "train_engine");
        setTranslationKey(MDG.MODID + ".train_engine");
        setHardness(3f);
        setCreativeTab(ModTab.INSTANCE);
        setDefaultState(blockState.getBaseState().withProperty(BlockHorizontal.FACING, EnumFacing.SOUTH).withProperty(ENGINE, Engine.V16));
    }

    @Override
    protected BlockStateContainer createBlockState() {
        return new BlockStateContainer(this, BlockHorizontal.FACING, ENGINE);
    }

    @Override
    public IBlockState getStateFromMeta(int meta) {
        return getDefaultState().withProperty(BlockHorizontal.FACING, EnumFacing.byHorizontalIndex(meta & 1)).withProperty(ENGINE, Engine.values()[(meta >> 1) % Engine.values().length]);
    }

    @Override
    public int getMetaFromState(IBlockState s) {
        return s.getValue(BlockHorizontal.FACING).getHorizontalIndex() & 1 | s.getValue(ENGINE).ordinal() << 1;
    }

    @Override
    public IBlockState getStateForPlacement(World world, BlockPos pos, EnumFacing face, float hx, float hy, float hz, int meta, EntityLivingBase placer, EnumHand hand) {
        return getDefaultState().withProperty(BlockHorizontal.FACING, axisFacing(placer.getHorizontalFacing()));
    }

    /** 16 metadata values: 5 engines x 2 facings (south / west, the block is symmetric front to back) */
    private static EnumFacing axisFacing(EnumFacing f) { return f.getHorizontalIndex() >= 2 ? f.getOpposite() : f; }

    @Override
    public IBlockState withRotation(IBlockState s, net.minecraft.util.Rotation rot) {
        return s.withProperty(BlockHorizontal.FACING, axisFacing(rot.rotate(s.getValue(BlockHorizontal.FACING))));
    }

    @Override
    public boolean onBlockActivated(World world, BlockPos pos, IBlockState state, EntityPlayer player, EnumHand hand, EnumFacing side, float hx, float hy, float hz) {
        if (!world.isRemote) {
            Engine e = state.getValue(ENGINE).next();
            world.setBlockState(pos, state.withProperty(ENGINE, e), 3);
            player.sendStatusMessage(new TextComponentTranslation("message.mekanismdieselgenerators.train_engine",
                    new TextComponentTranslation("machine.mekanismdieselgenerators." + e.type.id())), true);
        }
        return true;
    }

    @Override
    @SideOnly(Side.CLIENT)
    public void addInformation(ItemStack stack, @Nullable World world, List<String> tooltip, ITooltipFlag flag) {
        tooltip.add(TextFormatting.GRAY + I18n.format("tooltip.mekanismdieselgenerators." + getRegistryName().getPath()));
    }

    @Override
    public boolean isOpaqueCube(IBlockState state) { return false; }

    @Override
    public boolean isFullCube(IBlockState state) { return false; }

    @Override
    public BlockRenderLayer getRenderLayer() { return BlockRenderLayer.CUTOUT; }

    @Override
    public BlockFaceShape getBlockFaceShape(IBlockAccess world, IBlockState state, BlockPos pos, EnumFacing face) { return BlockFaceShape.UNDEFINED; }
}
