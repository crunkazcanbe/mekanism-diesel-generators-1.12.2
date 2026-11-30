package com.jambonbeurre78.mdg.registry;

import com.jambonbeurre78.mdg.MDG;
import com.jambonbeurre78.mdg.genset.ConstructionBlock;
import com.jambonbeurre78.mdg.genset.FormedPartBlock;
import com.jambonbeurre78.mdg.genset.MachineType;
import com.jambonbeurre78.mdg.genset.TileFormedPart;
import net.minecraft.block.Block;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.registry.GameRegistry;

import java.util.*;

/**
 * The 21 construction blocks (one per pattern symbol) and the 38 formed-part blocks (one per machine module).
 * Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
@Mod.EventBusSubscriber(modid = MDG.MODID)
public final class ModBlocks {
    private static final Map<Character, ConstructionBlock> CONSTRUCTION = new LinkedHashMap<>();
    private static final Map<String, FormedPartBlock> PARTS = new LinkedHashMap<>();
    /** blocks with a plain item (exhaust, later machines) */
    public static final List<Block> WITH_ITEMS = new ArrayList<>();
    public static final List<com.jambonbeurre78.mdg.machines.BlockFuelMachine> FUEL_MACHINES = new ArrayList<>();
    public static com.jambonbeurre78.mdg.machines.BlockPortableGenset PORTABLE_GENSET;
    public static Block TOWER_CASING, TOWER_VALVE, TOWER_CONTROLLER, TOWER_LOUVER, TOWER_FILL;

    private ModBlocks() {}

    private static final String[][] SYMBOLS = {
            {"F", "genset_frame"}, {"E", "engine_casing"}, {"C", "cylinder_block"}, {"R", "radiator_core"}, {"G", "generator_winding"},
            {"T", "turbo_casing"}, {"A", "air_intake"}, {"D", "fuel_tank_block"}, {"P", "control_panel"}, {"L", "port_fuel"},
            {"W", "port_fe"}, {"B", "port_cold"}, {"H", "port_hot"}, {"V", "port_steam"}, {"S", "petrol_cylinder_block"},
            {"I", "port_item"}, {"Y", "port_gasout"}, {"Q", "port_fluid"}, {"N", "port_fein"}, {"O", "port_oil"}, {"K", "drive_end"}
    };

    @SubscribeEvent
    public static void register(RegistryEvent.Register<Block> e) {
        for (String[] s : SYMBOLS) CONSTRUCTION.put(s[0].charAt(0), new ConstructionBlock(s[0].charAt(0), s[1]));
        for (MachineType type : MachineType.values())
            for (MachineType.ModuleDef m : type.modules) PARTS.put(type.id() + "/" + m.name(), new FormedPartBlock(type, m));
        WITH_ITEMS.add(new com.jambonbeurre78.mdg.exhaust.ExhaustPipeBlock("exhaust_pipe", false));
        WITH_ITEMS.add(new com.jambonbeurre78.mdg.exhaust.ExhaustPipeBlock("exhaust_pipe_insulated", true));
        WITH_ITEMS.add(new com.jambonbeurre78.mdg.exhaust.ExhaustStackBlock());
        WITH_ITEMS.add(new com.jambonbeurre78.mdg.exhaust.ExhaustOutletBlock());
        WITH_ITEMS.add(new com.jambonbeurre78.mdg.exhaust.ExhaustInlineBlock(com.jambonbeurre78.mdg.exhaust.ExhaustInlineBlock.Kind.BULKHEAD));
        WITH_ITEMS.add(new com.jambonbeurre78.mdg.exhaust.ExhaustInlineBlock(com.jambonbeurre78.mdg.exhaust.ExhaustInlineBlock.Kind.SILENCER));
        WITH_ITEMS.add(TOWER_CASING = com.jambonbeurre78.mdg.cooling.TowerBlocks.plain("cooling_tower_casing", false));
        WITH_ITEMS.add(TOWER_VALVE = new com.jambonbeurre78.mdg.cooling.TowerBlocks.Valve());
        WITH_ITEMS.add(TOWER_CONTROLLER = new com.jambonbeurre78.mdg.cooling.TowerBlocks.Controller());
        WITH_ITEMS.add(TOWER_LOUVER = com.jambonbeurre78.mdg.cooling.TowerBlocks.plain("cooling_tower_louver", false));
        WITH_ITEMS.add(TOWER_FILL = com.jambonbeurre78.mdg.cooling.TowerBlocks.plain("cooling_tower_fill", true));
        WITH_ITEMS.add(new com.jambonbeurre78.mdg.machines.BlockLoadBank());
        WITH_ITEMS.add(new com.jambonbeurre78.mdg.machines.BlockFacingMachine("block_heater", com.jambonbeurre78.mdg.machines.TileBlockHeater::new));
        WITH_ITEMS.add(new com.jambonbeurre78.mdg.machines.BlockFacingMachine("heat_exchanger", com.jambonbeurre78.mdg.machines.TileHeatExchanger::new));
        WITH_ITEMS.forEach(e.getRegistry()::register);
        for (String id : new String[]{"refinery", "oil_press", "biodiesel_reactor", "oil_blender", "oil_pumpjack"})
            FUEL_MACHINES.add(new com.jambonbeurre78.mdg.machines.BlockFuelMachine(id));
        FUEL_MACHINES.forEach(e.getRegistry()::register);
        e.getRegistry().register(PORTABLE_GENSET = new com.jambonbeurre78.mdg.machines.BlockPortableGenset());
        GameRegistry.registerTileEntity(com.jambonbeurre78.mdg.machines.TilePortableGenset.class, new ResourceLocation(MDG.MODID, "portable_genset"));
        GameRegistry.registerTileEntity(com.jambonbeurre78.mdg.machines.TilePortableGenset.Aux.class, new ResourceLocation(MDG.MODID, "portable_genset_aux"));
        GameRegistry.registerTileEntity(com.jambonbeurre78.mdg.machines.BlockLoadBank.Tile.class, new ResourceLocation(MDG.MODID, "load_bank"));
        GameRegistry.registerTileEntity(com.jambonbeurre78.mdg.machines.TileFuelMachine.class, new ResourceLocation(MDG.MODID, "fuel_machine"));
        GameRegistry.registerTileEntity(com.jambonbeurre78.mdg.machines.TileFuelPart.class, new ResourceLocation(MDG.MODID, "fuel_part"));
        GameRegistry.registerTileEntity(com.jambonbeurre78.mdg.machines.TileBlockHeater.class, new ResourceLocation(MDG.MODID, "block_heater"));
        GameRegistry.registerTileEntity(com.jambonbeurre78.mdg.machines.TileHeatExchanger.class, new ResourceLocation(MDG.MODID, "heat_exchanger"));
        GameRegistry.registerTileEntity(com.jambonbeurre78.mdg.cooling.TileTowerController.class, new ResourceLocation(MDG.MODID, "tower_controller"));
        GameRegistry.registerTileEntity(com.jambonbeurre78.mdg.cooling.TileTowerValve.class, new ResourceLocation(MDG.MODID, "tower_valve"));
        CONSTRUCTION.values().forEach(e.getRegistry()::register);
        PARTS.values().forEach(e.getRegistry()::register);
        GameRegistry.registerTileEntity(TileFormedPart.class, new ResourceLocation(MDG.MODID, "formed_part"));
        GameRegistry.registerTileEntity(com.jambonbeurre78.mdg.genset.TileProcessController.class, new ResourceLocation(MDG.MODID, "process_controller"));
        GameRegistry.registerTileEntity(com.jambonbeurre78.mdg.genset.TileGensetController.class, new ResourceLocation(MDG.MODID, "genset_controller"));
    }

    public static Block construction(char symbol) { return CONSTRUCTION.get(symbol); }

    public static Collection<ConstructionBlock> constructionBlocks() { return Collections.unmodifiableCollection(CONSTRUCTION.values()); }

    public static FormedPartBlock part(MachineType type, String module) { return PARTS.get(type.id() + "/" + module); }

    public static Collection<FormedPartBlock> allParts() { return Collections.unmodifiableCollection(PARTS.values()); }
}
