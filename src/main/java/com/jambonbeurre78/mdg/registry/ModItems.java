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
        ALL.add(new com.jambonbeurre78.mdg.machines.BlockPortableGenset.ItemPortable(ModBlocks.PORTABLE_GENSET));
        for (com.jambonbeurre78.mdg.machines.BlockFuelMachine b : ModBlocks.FUEL_MACHINES) ALL.add(new com.jambonbeurre78.mdg.machines.BlockFuelMachine.ItemFuelMachine(b));
        for (net.minecraft.block.Block b : ModBlocks.WITH_ITEMS) ALL.add(new ItemBlock(b).setRegistryName(b.getRegistryName()));
        for (ConstructionBlock b : ModBlocks.constructionBlocks()) ALL.add(new ItemBlock(b).setRegistryName(b.getRegistryName()));
        ALL.forEach(e.getRegistry()::register);
    }
}
