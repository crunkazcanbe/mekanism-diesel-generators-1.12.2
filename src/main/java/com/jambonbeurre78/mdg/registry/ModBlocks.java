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
    public static final List<com.jambonbeurre78.mdg.pipe.ConnectorBlock> CONNECTORS = new ArrayList<>();
    public static Block LIGHT_SOURCE, INDUSTRIAL_CASING, OFFSHORE_STEEL;
    public static com.jambonbeurre78.mdg.hv.HvConnectorBlock HV_CONNECTOR, HV_BUSHING;
    public static final List<com.jambonbeurre78.mdg.hv.HvTransformerBlock> HV_TERMINALS = new ArrayList<>();
    public static final List<com.jambonbeurre78.mdg.power.CabinetBlock> CABINETS = new ArrayList<>();
    public static Block TOWER_CASING, TOWER_VALVE, TOWER_CONTROLLER, TOWER_LOUVER, TOWER_FILL;

    private ModBlocks() {}

    private static final String[][] SYMBOLS = {
            {"F", "genset_frame"}, {"E", "engine_casing"}, {"C", "cylinder_block"}, {"R", "radiator_core"}, {"G", "generator_winding"},
            {"T", "turbo_casing"}, {"A", "air_intake"}, {"D", "fuel_tank_block"}, {"P", "control_panel"}, {"L", "port_fuel"},
            {"W", "port_fe"}, {"B", "port_cold"}, {"H", "port_hot"}, {"V", "port_steam"}, {"S", "petrol_cylinder_block"},
            {"I", "port_item"}, {"Y", "port_gasout"}, {"Q", "port_fluid"}, {"N", "port_fein"}, {"O", "port_oil"}, {"K", "drive_end"},
            {"1", "controller_power"}, {"2", "controller_process"}, {"3", "controller_storage"}, {"4", "controller_utilities"},
            {"5", "controller_offshore"}, {"6", "controller_motor"}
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
        // upstream 1.5.0: industrial lights
        WITH_ITEMS.add(new com.jambonbeurre78.mdg.lights.LightBlock.Neon("neon_light", 0, 0, 5, 16, 5.5, 11));
        WITH_ITEMS.add(new com.jambonbeurre78.mdg.lights.LightBlock.Mounted("cage_lamp", 5, 0, 5, 11, 11, 11));
        WITH_ITEMS.add(new com.jambonbeurre78.mdg.lights.LightBlock.Flood("floodlight"));
        WITH_ITEMS.add(new com.jambonbeurre78.mdg.lights.LightBlock.Mounted("bulkhead_light", 3, 0, 4, 13, 4, 12));
        WITH_ITEMS.add(new com.jambonbeurre78.mdg.lights.LightBlock.Area("area_lamp"));
        e.getRegistry().register(LIGHT_SOURCE = new com.jambonbeurre78.mdg.lights.LightBlock.Source());
        GameRegistry.registerTileEntity(com.jambonbeurre78.mdg.lights.LightTile.class, new ResourceLocation(MDG.MODID, "light"));
        // upstream 1.5.0: fluid pipes (5 sizes x 3 metals) and power cables (5 metals x 5 sizes)
        String[] sizes = {"tiny", "small", "normal", "large", "huge"}, metals = {"iron", "copper", "steel"};
        float[] sizeShare = {1 / 24f, 1 / 12f, 0.25f, 0.5f, 1f}, metalShare = {0.25f, 0.5f, 1f};
        int[] px = {4, 6, 8, 10, 12};
        for (int i = 0; i < 5; i++)
            for (int j = 0; j < 3; j++)
                CONNECTORS.add(new com.jambonbeurre78.mdg.pipe.FluidPipeBlock(sizes[i] + "_" + metals[j] + "_fluid_pipe", sizeShare[i] * metalShare[j], px[i], j == 2));
        String[] cm = {"tin", "copper", "gold", "aluminium", "platinum"}, cs = {"1x", "2x", "4x", "8x", "16x"};
        int[] volts = {32, 128, 512, 2048, 8192}, amps = {1, 2, 4, 8, 16};
        for (int i = 0; i < 5; i++)
            for (int j = 0; j < 5; j++)
                CONNECTORS.add(new com.jambonbeurre78.mdg.cable.PowerCableBlock("power_cable_" + cm[i] + "_" + cs[j], volts[i], amps[j], px[j]));
        CONNECTORS.add(new com.jambonbeurre78.mdg.pipe.ItemTubeBlock());
        WITH_ITEMS.addAll(CONNECTORS);
        GameRegistry.registerTileEntity(com.jambonbeurre78.mdg.pipe.ItemTubeTile.class, new ResourceLocation(MDG.MODID, "item_tube"));
        GameRegistry.registerTileEntity(com.jambonbeurre78.mdg.pipe.FluidPipeTile.class, new ResourceLocation(MDG.MODID, "fluid_pipe"));
        GameRegistry.registerTileEntity(com.jambonbeurre78.mdg.cable.PowerCableTile.class, new ResourceLocation(MDG.MODID, "power_cable"));
        // upstream 1.5.0: HV grid + switchgear
        com.jambonbeurre78.mdg.hv.HvConnectorBlock.Kind[] K = com.jambonbeurre78.mdg.hv.HvConnectorBlock.Kind.values();
        e.getRegistry().register(HV_CONNECTOR = new com.jambonbeurre78.mdg.hv.HvConnectorBlock("hv_line_connector", K[0], K[1], K[2], K[3], K[4]));
        e.getRegistry().register(HV_BUSHING = new com.jambonbeurre78.mdg.hv.HvConnectorBlock("hv_bushing", K[5], K[6], K[7], K[8]));
        for (String dir : new String[]{"up", "down"})
            for (String size : new String[]{"small", "large"})
                HV_TERMINALS.add(new com.jambonbeurre78.mdg.hv.HvTransformerBlock("hv_step_" + dir + "_" + size, dir.equals("up"), size.equals("large")));
        WITH_ITEMS.addAll(HV_TERMINALS);
        GameRegistry.registerTileEntity(com.jambonbeurre78.mdg.hv.HvTransformerTile.class, new ResourceLocation(MDG.MODID, "hv_transformer"));
        CABINETS.add(new com.jambonbeurre78.mdg.power.CabinetBlock("distribution_cabinet", com.jambonbeurre78.mdg.power.CabinetBlock.Kind.FEEDER));
        CABINETS.add(new com.jambonbeurre78.mdg.power.CabinetBlock("switchboard_incomer", com.jambonbeurre78.mdg.power.CabinetBlock.Kind.INCOMER));
        CABINETS.add(new com.jambonbeurre78.mdg.power.CabinetBlock("switchboard_tie", com.jambonbeurre78.mdg.power.CabinetBlock.Kind.TIE));
        CABINETS.add(new com.jambonbeurre78.mdg.power.CabinetBlock("distribution_gateway", com.jambonbeurre78.mdg.power.CabinetBlock.Kind.GATEWAY));
        WITH_ITEMS.addAll(CABINETS);
        GameRegistry.registerTileEntity(com.jambonbeurre78.mdg.power.PowerCabinetTile.class, new ResourceLocation(MDG.MODID, "power_cabinet"));
        WITH_ITEMS.add(INDUSTRIAL_CASING = new com.jambonbeurre78.mdg.skin.IndustrialCasingBlock());
        WITH_ITEMS.add(OFFSHORE_STEEL = new Block(net.minecraft.block.material.Material.IRON).setHardness(5f).setResistance(6f)
                .setRegistryName(MDG.MODID, "offshore_steel_block").setTranslationKey(MDG.MODID + ".offshore_steel_block").setCreativeTab(ModTab.INSTANCE));
        WITH_ITEMS.add(new com.jambonbeurre78.mdg.deco.FlareTipBlock());
        WITH_ITEMS.add(new com.jambonbeurre78.mdg.deco.PipeSupportBlock());
        WITH_ITEMS.forEach(e.getRegistry()::register);
        if (net.minecraftforge.fml.common.Loader.isModLoaded("create")) com.jambonbeurre78.mdg.compat.create.CreateCompat.registerBlocks(e.getRegistry());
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
        GameRegistry.registerTileEntity(com.jambonbeurre78.mdg.process.TileRefineryUnit.class, new ResourceLocation(MDG.MODID, "refinery_unit"));
        GameRegistry.registerTileEntity(com.jambonbeurre78.mdg.genset.TileGensetController.class, new ResourceLocation(MDG.MODID, "genset_controller"));
    }

    public static Block construction(char symbol) { return CONSTRUCTION.get(symbol); }

    public static Collection<ConstructionBlock> constructionBlocks() { return Collections.unmodifiableCollection(CONSTRUCTION.values()); }

    public static com.jambonbeurre78.mdg.hv.HvConnectorBlock hvConnector(com.jambonbeurre78.mdg.hv.HvConnectorBlock.Kind k) { return k.bushing() ? HV_BUSHING : HV_CONNECTOR; }

    public static Block hvTerminal(boolean up, boolean large) { return HV_TERMINALS.get((up ? 0 : 2) + (large ? 1 : 0)); }

    public static FormedPartBlock part(MachineType type, String module) { return PARTS.get(type.id() + "/" + module); }

    public static Collection<FormedPartBlock> allParts() { return Collections.unmodifiableCollection(PARTS.values()); }
}
