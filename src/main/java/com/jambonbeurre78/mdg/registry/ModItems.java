package com.jambonbeurre78.mdg.registry;

import com.jambonbeurre78.mdg.MDG;
import com.jambonbeurre78.mdg.genset.ConstructionBlock;
import com.jambonbeurre78.mdg.genset.WrenchItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemBlock;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import java.util.ArrayList;
import java.util.List;

/** Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0). */
@Mod.EventBusSubscriber(modid = MDG.MODID)
public final class ModItems {
    /** every item that needs an inventory model */
    public static final List<Item> ALL = new ArrayList<>();
    public static Item HV_WIRE;
    public static Item BLUEPRINT, EAR_DEFENDERS, WRENCH, ENGINE_PISTON, CONNECTING_ROD, FUEL_PUMP, WATER_PUMP, ENGINE_OIL, PRESS_CAKE;

    private ModItems() {}

    private static Item simple(String name, int stack) {
        return new Item().setRegistryName(MDG.MODID, name).setTranslationKey(MDG.MODID + "." + name).setMaxStackSize(stack).setCreativeTab(ModTab.INSTANCE);
    }

    @SubscribeEvent
    public static void register(RegistryEvent.Register<Item> e) {
        ALL.add(WRENCH = new WrenchItem());
        ALL.add(BLUEPRINT = new com.jambonbeurre78.mdg.item.BlueprintItem());
        ALL.add(ENGINE_PISTON = simple("engine_piston", 64));
        ALL.add(CONNECTING_ROD = simple("connecting_rod", 64));
        ALL.add(FUEL_PUMP = simple("fuel_pump", 64));
        ALL.add(WATER_PUMP = simple("water_pump", 64));
        ALL.add(ENGINE_OIL = simple("engine_oil", 16));
        ALL.add(PRESS_CAKE = simple("press_cake", 64));
        ALL.add(EAR_DEFENDERS = new com.jambonbeurre78.mdg.item.EarDefendersItem());
        ALL.add(new com.jambonbeurre78.mdg.item.GuideItem());
        ALL.add(new com.jambonbeurre78.mdg.machines.BlockPortableGenset.ItemPortable(ModBlocks.PORTABLE_GENSET));
        for (com.jambonbeurre78.mdg.machines.BlockFuelMachine b : ModBlocks.FUEL_MACHINES) ALL.add(new com.jambonbeurre78.mdg.machines.BlockFuelMachine.ItemFuelMachine(b));
        for (net.minecraft.block.Block b : ModBlocks.WITH_ITEMS) ALL.add(new ItemBlock(b).setRegistryName(b.getRegistryName()));
        for (ConstructionBlock b : ModBlocks.constructionBlocks()) ALL.add(new ItemBlock(b).setRegistryName(b.getRegistryName()));
        ALL.add(HV_WIRE = new com.jambonbeurre78.mdg.hv.HvWireItem());
        for (String n : new String[]{"petroleum_coke", "sulfur", "sulfur_granules", "oily_sludge"}) ALL.add(simple(n, 64));
        ALL.add(new com.jambonbeurre78.mdg.hv.HvConnectorItem(ModBlocks.HV_CONNECTOR, "hv_pin", com.jambonbeurre78.mdg.hv.HvConnectorBlock.Kind.PIN));
        ALL.add(new com.jambonbeurre78.mdg.hv.HvConnectorItem(ModBlocks.HV_CONNECTOR, "hv_hang", com.jambonbeurre78.mdg.hv.HvConnectorBlock.Kind.HANG_BOT));
        ALL.add(new com.jambonbeurre78.mdg.hv.HvConnectorItem(ModBlocks.HV_CONNECTOR, "hv_earth", com.jambonbeurre78.mdg.hv.HvConnectorBlock.Kind.EARTH));
        String[][] kits = {{"hv_pylon_kit_small", "small_distribution_pole", "-1", "0"}, {"hv_pylon_kit_medium", "medium_lattice_tower", "-1", "0"},
                {"hv_pylon_kit_large", "large_hv_tower", "-1", "1"}, {"hv_pylon_kit_xl", "xl_hv_tower", "-1", "1"},
                {"hv_transformer_kit_up_small", "step_up_transformer", "1", "0"}, {"hv_transformer_kit_up_large", "step_up_transformer", "1", "1"},
                {"hv_transformer_kit_down_small", "step_down_transformer", "0", "0"}, {"hv_transformer_kit_down_large", "step_down_transformer", "0", "1"}};
        for (String[] k : kits) ALL.add(new com.jambonbeurre78.mdg.hv.HvKitItem(k[0], k[1], Integer.parseInt(k[2]), k[3].equals("1")));
        if (net.minecraftforge.fml.common.Loader.isModLoaded("create")) com.jambonbeurre78.mdg.compat.create.CreateCompat.registerItems(ALL);
        ALL.forEach(e.getRegistry()::register);
    }
}
