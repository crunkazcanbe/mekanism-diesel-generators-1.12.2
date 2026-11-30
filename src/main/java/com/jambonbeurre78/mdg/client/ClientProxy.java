package com.jambonbeurre78.mdg.client;

import com.jambonbeurre78.mdg.CommonProxy;
import com.jambonbeurre78.mdg.MDG;
import com.jambonbeurre78.mdg.registry.ModItems;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraft.item.Item;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;

/** Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0). */
@Mod.EventBusSubscriber(modid = MDG.MODID, value = Side.CLIENT)
public class ClientProxy extends CommonProxy {
    /** our fluids' grey ripple textures must be on the block atlas (the GUI gauges draw them from there) */
    @SubscribeEvent
    public static void stitch(net.minecraftforge.client.event.TextureStitchEvent.Pre e) {
        e.getMap().registerSprite(new net.minecraft.util.ResourceLocation(MDG.MODID, "blocks/fluid_still"));
        e.getMap().registerSprite(new net.minecraft.util.ResourceLocation(MDG.MODID, "blocks/fluid_flow"));
        com.jambonbeurre78.mdg.client.render.PumpjackRenderer.stitch(e);
    }

    @SubscribeEvent
    public static void bake(net.minecraftforge.client.event.ModelBakeEvent e) {
        com.jambonbeurre78.mdg.client.render.PumpjackRenderer.bake(e);
    }

    @SubscribeEvent
    public static void models(ModelRegistryEvent e) {
        net.minecraftforge.fml.client.registry.ClientRegistry.bindTileEntitySpecialRenderer(com.jambonbeurre78.mdg.genset.TileGensetController.class,
                new com.jambonbeurre78.mdg.client.render.FanRenderer());
        net.minecraftforge.fml.client.registry.ClientRegistry.bindTileEntitySpecialRenderer(com.jambonbeurre78.mdg.machines.TileFuelMachine.class,
                new com.jambonbeurre78.mdg.client.render.PumpjackRenderer());
        for (Item i : ModItems.ALL) ModelLoader.setCustomModelResourceLocation(i, 0, new ModelResourceLocation(i.getRegistryName(), "inventory"));
    }
}
