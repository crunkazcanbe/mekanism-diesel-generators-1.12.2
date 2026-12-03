package com.jambonbeurre78.mdg.compat.create;

import com.jambonbeurre78.mdg.MDG;
import com.jambonbeurre78.mdg.genset.MachineType;
import com.jambonbeurre78.mdg.genset.Multiblock;
import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.GameRegistry;
import net.minecraftforge.registries.IForgeRegistry;
import nl.melonstudios.create.event.RegisterStressValuesEvent;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Optional Create Legacy+ integration (modid "create"): only touched when that mod is loaded. Drive ends for every
 * shaft-driven process unit (formed in place of the 'K' cell), W22 motors and generators 1-3, the starting-air
 * compressor. Compiled against tools/create-api-stub only; no Create code ships with MDG.
 * New in the 1.12.2 port (upstream compat/create/CreateCompat); based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public final class CreateCompat {
    private CreateCompat() {}

    public static final Map<MachineType, DriveEndBlock> DRIVE_ENDS = new EnumMap<>(MachineType.class);
    public static final List<Block> WITH_ITEMS = new ArrayList<>();
    public static final List<Block> ALL = new ArrayList<>();

    public static void registerBlocks(IForgeRegistry<Block> r) {
        for (MachineType t : MachineType.values()) {
            if (!t.shaftInput() && !t.shaftOutput() && !t.isMotor()) continue;
            DriveEndBlock b = new DriveEndBlock(t);
            DRIVE_ENDS.put(t, b);
            ALL.add(b);
        }
        for (int i = 1; i <= 3; i++) {
            WITH_ITEMS.add(new SmallMotorBlock("small_motor_" + i, i, false));
            WITH_ITEMS.add(new SmallMotorBlock("small_generator_" + i, i, true));
        }
        WITH_ITEMS.add(new KineticBlock("air_compressor", false, true) {
            @Override
            public TileEntity createTileEntity(net.minecraft.world.World world, net.minecraft.block.state.IBlockState state) { return new AirCompressorTile(); }
        });
        for (String pump : new String[]{"end_suction_pump", "shaft_pump"})
            WITH_ITEMS.add(new KineticBlock(pump, true, true) {
                @Override
                public TileEntity createTileEntity(net.minecraft.world.World world, net.minecraft.block.state.IBlockState state) { return new AuxPumpTile(); }
            });
        WITH_ITEMS.add(new TrainEngineBlock());
        WITH_ITEMS.add(new TrainExhaustBlock());
        ALL.addAll(WITH_ITEMS);
        ALL.forEach(r::register);
        GameRegistry.registerTileEntity(DriveEndTile.class, new ResourceLocation(MDG.MODID, "create_drive_end"));
        GameRegistry.registerTileEntity(MotorDriveTile.class, new ResourceLocation(MDG.MODID, "motor_drive_end"));
        GameRegistry.registerTileEntity(EngineDriveTile.class, new ResourceLocation(MDG.MODID, "engine_drive_end"));
        GameRegistry.registerTileEntity(SmallMotorTile.class, new ResourceLocation(MDG.MODID, "small_motor"));
        GameRegistry.registerTileEntity(SmallGeneratorTile.class, new ResourceLocation(MDG.MODID, "small_generator"));
        GameRegistry.registerTileEntity(AirCompressorTile.class, new ResourceLocation(MDG.MODID, "air_compressor"));
        GameRegistry.registerTileEntity(AuxPumpTile.class, new ResourceLocation(MDG.MODID, "aux_pump"));
        Multiblock.driveEnd = (type, facing) -> {
            DriveEndBlock b = DRIVE_ENDS.get(type);
            return b == null ? null : b.getDefaultState().withProperty(KineticBlock.FACING, facing);
        };
        MinecraftForge.EVENT_BUS.register(CreateCompat.class);
    }

    /** /mdg status line for our kinetic tiles, null for anything else */
    @javax.annotation.Nullable
    public static String status(TileEntity te) {
        if (te instanceof EngineDriveTile) return ((EngineDriveTile) te).status();
        if (te instanceof SmallMotorTile) return ((SmallMotorTile) te).status();
        if (te instanceof AuxPumpTile) return ((AuxPumpTile) te).status();
        return null;
    }

    public static void registerItems(List<Item> all) {
        for (Block b : WITH_ITEMS) all.add(new ItemBlock(b).setRegistryName(b.getRegistryName()));
    }

    @SubscribeEvent
    public static void stress(RegisterStressValuesEvent e) {
        for (DriveEndBlock b : DRIVE_ENDS.values()) {
            if (b.type.shaftOutput()) e.registerCapacity(b, EngineDriveTile.capacitySu(b.type) / Math.max(1, com.jambonbeurre78.mdg.Config.MOTOR_RPM));
            else if (b.type.isMotor()) e.registerCapacity(b, MotorDriveTile.capacitySu(b.type) / Math.max(1, com.jambonbeurre78.mdg.Config.MOTOR_RPM));
            else e.registerStress(b, com.jambonbeurre78.mdg.process.TileRefineryUnit.shaftImpact(b.type));
        }
        for (Block b : WITH_ITEMS) {
            if (b instanceof SmallMotorBlock && ((SmallMotorBlock) b).generator) e.registerStress(b, SmallMotorTile.CAPACITY_SU[((SmallMotorBlock) b).size - 1] / 256f);
            else if (b instanceof SmallMotorBlock) e.registerCapacity(b, SmallMotorTile.CAPACITY_SU[((SmallMotorBlock) b).size - 1] * 1.15f / 64f);
            else if (b instanceof KineticBlock) e.registerStress(b, b.getRegistryName().getPath().endsWith("_pump") ? AuxPumpTile.impact(b.getRegistryName().getPath()) : 8f);
        }
    }
}
