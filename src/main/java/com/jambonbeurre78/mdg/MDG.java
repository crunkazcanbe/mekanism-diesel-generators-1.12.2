package com.jambonbeurre78.mdg;

import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.SidedProxy;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/**
 * Mekanism Diesel Generators, 1.12.2 port.
 * Based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0). Modified for the 1.12.2 port: rewritten for
 * Minecraft 1.12.2 / Forge / Mekanism CE Unofficial.
 */
@Mod(modid = MDG.MODID, name = "Mekanism Diesel Generators", version = "1.4.1-1.12.2", acceptedMinecraftVersions = "[1.12.2]",
        dependencies = "after:mekanism;after:mekanismgenerators;after:jei;after:theoneprobe;after:opencomputers")
public class MDG {
    public static final String MODID = "mekanismdieselgenerators";
    public static final Logger LOG = LogManager.getLogger("MDG");

    @Mod.Instance(MODID)
    public static MDG instance;

    @SidedProxy(clientSide = "com.jambonbeurre78.mdg.client.ClientProxy", serverSide = "com.jambonbeurre78.mdg.CommonProxy")
    public static CommonProxy proxy;

    static {
        net.minecraftforge.fluids.FluidRegistry.enableUniversalBucket();
    }

    @Mod.EventHandler
    public void pre(FMLPreInitializationEvent e) {
        Config.load(new java.io.File(e.getModConfigurationDirectory(), MODID + ".cfg"));
        com.jambonbeurre78.mdg.registry.ModFluids.register();
        proxy.pre(e);
    }

    @Mod.EventHandler
    public void serverStarting(net.minecraftforge.fml.common.event.FMLServerStartingEvent e) {
        e.registerServerCommand(new com.jambonbeurre78.mdg.command.MdgCommand());
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent e) {
        net.minecraftforge.fml.common.network.NetworkRegistry.INSTANCE.registerGuiHandler(this, new GuiHandler());
        if (net.minecraftforge.fml.common.Loader.isModLoaded("theoneprobe"))
            net.minecraftforge.fml.common.event.FMLInterModComms.sendFunctionMessage("theoneprobe", "getTheOneProbe", "com.jambonbeurre78.mdg.compat.TopCompat");
        proxy.init(e);
    }
}
