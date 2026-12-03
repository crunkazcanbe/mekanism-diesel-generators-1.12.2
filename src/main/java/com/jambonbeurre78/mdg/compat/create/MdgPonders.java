package com.jambonbeurre78.mdg.compat.create;

import com.jambonbeurre78.mdg.MDG;
import com.jambonbeurre78.mdg.util.StateParse;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import nl.melonstudios.ponder.PonderContainer;
import nl.melonstudios.ponder.PonderRegistrar;
import nl.melonstudios.ponder.event.RegisterPondersEvent;
import nl.melonstudios.ponder.plan.PonderPlan;
import nl.melonstudios.ponder.plan.PonderPlanBuilder;
import nl.melonstudios.ponder.scene.IPonderSceneProvider;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Ponder scenes (Create Legacy+'s bundled Ponder, W on an item): W22 motor, W22 generator, starting-air compressor,
 * locomotive engine. Static scenes with step-by-step tooltips (text in the lang file: title.ponder.* / tooltip.ponder.*).
 * 1.12.2 counterpart of upstream compat/ponder/MdgPonderScenes (different Ponder API); based on Mekanism Diesel
 * Generators by JambonBeurre78 (Apache-2.0).
 */
@SideOnly(Side.CLIENT)
public final class MdgPonders {
    private MdgPonders() {}

    private static IBlockState s(String state) {
        IBlockState st = StateParse.parse(state.contains(":") ? state : MDG.MODID + ":" + state);
        return st == null ? Blocks.STONE.getDefaultState() : st;
    }

    /** a 7 x 7 floor of smooth stone */
    private static IPonderSceneProvider floor() {
        Map<BlockPos, IBlockState> m = new HashMap<>();
        for (int x = 0; x < 7; x++) for (int z = 0; z < 7; z++) m.put(new BlockPos(x, 0, z), (x + z) % 2 == 0 ? Blocks.STONE.getDefaultState() : Blocks.STONE.getStateFromMeta(6));
        return IPonderSceneProvider.of(m);
    }

    private static PonderContainer scene(String name, Consumer<PonderPlanBuilder> body) {
        return new PonderContainer(PonderPlan.withBuilder(MDG.MODID + "." + name, b -> {
            b.setInitialScene("floor");
            b.setInitialSubject("tile." + MDG.MODID + "." + name + ".name");
            b.setInitialOffset(-3, -1, -3);
            body.accept(b);
        })).addSceneProvider("floor", floor());
    }

    @SubscribeEvent
    public static void register(RegisterPondersEvent e) {
        PonderRegistrar r = e.getRegistrar();
        for (net.minecraft.block.Block b : CreateCompat.WITH_ITEMS) {
            String id = b.getRegistryName().getPath();
            switch (id) {
                case "small_motor_1":
                    r.register(b, scene(id, p -> {
                        p.pause(10);
                        p.setBlock(new BlockPos(3, 1, 3), s(id + "[facing=east]"));
                        p.addTooltip(60, 3.5f, 2f, 3.5f, "", "");
                        p.pause(60);
                        for (int x = 4; x < 7; x++) p.setBlock(new BlockPos(x, 1, 3), s("create:shaft[axis=x]"));
                        p.addTooltip(60, 5.5f, 1.8f, 3.5f, "", "");
                        p.pause(60);
                        for (int x = 0; x < 3; x++) p.setBlock(new BlockPos(x, 1, 3), s("power_cable_copper_2x"));
                        p.addTooltip(60, 1.5f, 1.8f, 3.5f, "", "");
                        p.pause(60);
                        p.setBlock(new BlockPos(3, 1, 4), Blocks.LEVER.getStateFromMeta(5));
                        p.addTooltip(60, 3.5f, 1.6f, 4.5f, "", "");
                        p.pause(60);
                    }));
                    break;
                case "small_generator_1":
                    r.register(b, scene(id, p -> {
                        p.pause(10);
                        p.setBlock(new BlockPos(3, 1, 3), s(id + "[facing=west]"));
                        for (int x = 0; x < 3; x++) p.setBlock(new BlockPos(x, 1, 3), s("create:shaft[axis=x]"));
                        p.addTooltip(60, 3.5f, 2f, 3.5f, "", "");
                        p.pause(60);
                        for (int x = 4; x < 7; x++) p.setBlock(new BlockPos(x, 1, 3), s("power_cable_copper_2x"));
                        p.addTooltip(60, 5.5f, 1.8f, 3.5f, "", "");
                        p.pause(60);
                    }));
                    break;
                case "air_compressor":
                    r.register(b, scene(id, p -> {
                        p.pause(10);
                        p.setBlock(new BlockPos(3, 1, 3), s(id + "[facing=west]"));
                        for (int x = 0; x < 3; x++) p.setBlock(new BlockPos(x, 1, 3), s("create:shaft[axis=x]"));
                        p.addTooltip(60, 3.5f, 2f, 3.5f, "", "");
                        p.pause(60);
                        for (int x = 4; x < 7; x++) p.setBlock(new BlockPos(x, 1, 3), s("normal_steel_fluid_pipe"));
                        p.addTooltip(60, 5.5f, 1.8f, 3.5f, "", "");
                        p.pause(60);
                    }));
                    break;
                case "train_engine":
                    r.register(b, scene(id, p -> {
                        p.pause(10);
                        for (int x = 1; x < 6; x++) p.setBlock(new BlockPos(x, 1, 3), Blocks.PLANKS.getDefaultState());
                        p.setBlock(new BlockPos(3, 2, 3), s(id + "[engine=v12,facing=west]"));
                        p.addTooltip(60, 3.5f, 3f, 3.5f, "", "");
                        p.pause(60);
                        p.setBlock(new BlockPos(4, 2, 3), s("train_exhaust"));
                        p.addTooltip(60, 4.5f, 3f, 3.5f, "", "");
                        p.pause(60);
                        p.addTooltip(60, 3.5f, 3f, 3.5f, "", "");
                        p.pause(60);
                    }));
                    break;
                default:
            }
        }
    }
}
