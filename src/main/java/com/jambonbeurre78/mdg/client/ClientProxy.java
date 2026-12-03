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
        com.jambonbeurre78.mdg.client.render.LazyCellModel.stitch(e.getMap());
    }

    /** all formed parts draw through one lazily baking model (LazyCellModel) */
    public static final ModelResourceLocation CONNECTORS = new ModelResourceLocation(MDG.MODID + ":formed_cells", "connectors");
    public static final ModelResourceLocation CELLS = new ModelResourceLocation(MDG.MODID + ":formed_cells", "normal");

    @SubscribeEvent
    public static void bake(net.minecraftforge.client.event.ModelBakeEvent e) {
        com.jambonbeurre78.mdg.client.render.PumpjackRenderer.bake(e);
        e.getModelRegistry().putObject(CELLS, new com.jambonbeurre78.mdg.client.render.LazyCellModel());
        e.getModelRegistry().putObject(CONNECTORS, new com.jambonbeurre78.mdg.client.render.LazyMultipartModel());
    }

    @SubscribeEvent
    public static void models(ModelRegistryEvent e) {
        net.minecraftforge.fml.client.registry.ClientRegistry.bindTileEntitySpecialRenderer(com.jambonbeurre78.mdg.genset.TileGensetController.class,
                new com.jambonbeurre78.mdg.client.render.FanRenderer());
        net.minecraftforge.fml.client.registry.ClientRegistry.bindTileEntitySpecialRenderer(com.jambonbeurre78.mdg.machines.TileFuelMachine.class,
                new com.jambonbeurre78.mdg.client.render.PumpjackRenderer());
        for (com.jambonbeurre78.mdg.genset.FormedPartBlock b : com.jambonbeurre78.mdg.registry.ModBlocks.allParts())
            ModelLoader.setCustomStateMapper(b, new net.minecraft.client.renderer.block.statemap.StateMapperBase() {
                @Override
                protected ModelResourceLocation getModelResourceLocation(net.minecraft.block.state.IBlockState state) { return CELLS; }
            });
        for (com.jambonbeurre78.mdg.pipe.ConnectorBlock b : com.jambonbeurre78.mdg.registry.ModBlocks.CONNECTORS)
            ModelLoader.setCustomStateMapper(b, new net.minecraft.client.renderer.block.statemap.StateMapperBase() {
                @Override
                protected ModelResourceLocation getModelResourceLocation(net.minecraft.block.state.IBlockState state) { return CONNECTORS; }
            });
        for (com.jambonbeurre78.mdg.power.CabinetBlock b : com.jambonbeurre78.mdg.registry.ModBlocks.CABINETS)
            ModelLoader.setCustomStateMapper(b, new net.minecraft.client.renderer.block.statemap.StateMapperBase() {
                @Override
                protected ModelResourceLocation getModelResourceLocation(net.minecraft.block.state.IBlockState state) { return CONNECTORS; }
            });
        for (com.jambonbeurre78.mdg.hv.HvConnectorBlock b : new com.jambonbeurre78.mdg.hv.HvConnectorBlock[]{com.jambonbeurre78.mdg.registry.ModBlocks.HV_CONNECTOR, com.jambonbeurre78.mdg.registry.ModBlocks.HV_BUSHING})
            ModelLoader.setCustomStateMapper(b, new net.minecraft.client.renderer.block.statemap.StateMapperBase() {
                @Override
                protected ModelResourceLocation getModelResourceLocation(net.minecraft.block.state.IBlockState state) {
                    return new ModelResourceLocation(MDG.MODID + ":hv_line_connector", "axis=" + state.getValue(com.jambonbeurre78.mdg.hv.HvConnectorBlock.AXIS).getName()
                            + ",kind=" + state.getValue(b.kind).getName());
                }
            });
        if (net.minecraftforge.fml.common.Loader.isModLoaded("create")) {
            CreateModels.register();
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(com.jambonbeurre78.mdg.compat.create.TrainEngineClient.class);
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(com.jambonbeurre78.mdg.compat.create.MdgPonders.class);
        }
        for (Item i : ModItems.ALL) ModelLoader.setCustomModelResourceLocation(i, 0, new ModelResourceLocation(i.getRegistryName(), "inventory"));
    }
}
