package com.jambonbeurre78.mdg.client.render;

import com.jambonbeurre78.mdg.MDG;
import com.jambonbeurre78.mdg.machines.BlockFuelMachine;
import com.jambonbeurre78.mdg.machines.TileFuelMachine;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.client.event.ModelBakeEvent;
import net.minecraftforge.client.event.TextureStitchEvent;
import net.minecraftforge.client.model.IModel;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.client.model.ModelLoaderRegistry;
import org.lwjgl.opengl.GL11;

import java.util.HashMap;
import java.util.Map;

/**
 * The pumpjack's moving parts: the crank turns, the pitman arm drives the walking beam, the horse head's bridle and the
 * polished rod go up and down. Modified for the 1.12.2 port (TESR, parts baked in ModelBakeEvent); based on Mekanism
 * Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public class PumpjackRenderer extends TileEntitySpecialRenderer<TileFuelMachine> {
    private static final double BEAM_X = 10, BEAM_Y = 58, CRANK_X = 25, CRANK_Y = 19, CRANK_R = 4, PITMAN = Math.hypot(4, 37), HEAD_R = 21.5;
    public static final String[] PARTS = {"beam", "crank", "pitman", "rod", "bridle"};
    private static final Map<String, IBakedModel> BAKED = new HashMap<>();

    public static ResourceLocation model(String part) { return new ResourceLocation(MDG.MODID, "block/mmm/oil_pumpjack_anim_" + part); }

    /** the part models are not in any blockstate: stitch their textures and bake them ourselves */
    public static void stitch(TextureStitchEvent.Pre e) {
        for (String p : PARTS) {
            IModel m = ModelLoaderRegistry.getModelOrMissing(model(p));
            for (ResourceLocation t : m.getTextures()) e.getMap().registerSprite(t);
        }
    }

    public static void bake(ModelBakeEvent e) {
        BAKED.clear();
        for (String p : PARTS) {
            IModel m = ModelLoaderRegistry.getModelOrMissing(model(p));
            BAKED.put(p, m.bake(m.getDefaultState(), DefaultVertexFormats.BLOCK, ModelLoader.defaultTextureGetter()));
        }
    }

    @Override
    public void render(TileFuelMachine be, double x, double y, double z, float partial, int destroyStage, float alpha) {
        if (be.getWorld() == null || be.cell() != 0 || !be.spec().pumpsOil()) return;
        IBlockState st = be.getWorld().getBlockState(be.getPos());
        if (!(st.getBlock() instanceof BlockFuelMachine)) return;
        Map<String, Integer> shifts = ((BlockFuelMachine) st.getBlock()).animParts();
        EnumFacing facing = st.getValue(BlockFuelMachine.FACING);
        double crank = be.animAnglePrev + (be.animAngle - be.animAnglePrev) * partial;
        double px = CRANK_X - CRANK_R * Math.sin(crank), py = CRANK_Y + CRANK_R * Math.cos(crank);
        double ex0 = 15, ey0 = -2, le = Math.hypot(ex0, ey0);
        double dx = px - BEAM_X, dy = py - BEAM_Y, ld = Math.hypot(dx, dy);
        double k = Math.max(-1, Math.min(1, (le * le + ld * ld - PITMAN * PITMAN) / (2 * le * ld)));
        double beam = Math.atan2(dy, dx) - Math.atan2(ey0, ex0) + Math.acos(k);
        double ex = BEAM_X + ex0 * Math.cos(beam) - ey0 * Math.sin(beam), ey = BEAM_Y + ex0 * Math.sin(beam) + ey0 * Math.cos(beam);
        double pitman = Math.atan2(ey - py, ex - px) - Math.PI / 2;
        double rod = -HEAD_R * beam;

        Minecraft mc = Minecraft.getMinecraft();
        bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
        RenderHelper.disableStandardItemLighting();
        GlStateManager.shadeModel(Minecraft.isAmbientOcclusionEnabled() ? GL11.GL_SMOOTH : GL11.GL_FLAT);
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder bb = tess.getBuffer();
        for (String part : PARTS) {
            Integer shift = shifts.get(part);
            IBakedModel model = BAKED.get(part);
            if (shift == null || model == null) continue;
            GlStateManager.pushMatrix();
            GlStateManager.translate(x + 0.5, y, z + 0.5);
            GlStateManager.rotate(180f - facing.getHorizontalAngle(), 0, 1, 0);
            GlStateManager.translate(-0.5, 0, -0.5);
            switch (part) {
                case "beam":
                    rotateZ(BEAM_X, BEAM_Y, beam);
                    break;
                case "crank":
                    rotateZ(CRANK_X, CRANK_Y, crank);
                    break;
                case "pitman":
                    GlStateManager.translate(px / 16, py / 16, 0.75);
                    GlStateManager.rotate((float) Math.toDegrees(pitman), 0, 0, 1);
                    GlStateManager.translate(-1.5625, -(56 - PITMAN) / 16, -0.75);
                    break;
                case "rod":
                    GlStateManager.translate(0, rod / 16, 0);
                    break;
                case "bridle":
                    GlStateManager.translate(0, 3.625, 0);
                    GlStateManager.scale(1, (22 - rod) / 22, 1);
                    GlStateManager.translate(0, -3.625, 0);
                    break;
            }
            GlStateManager.translate(0, -shift / 16.0, 0);
            bb.begin(GL11.GL_QUADS, DefaultVertexFormats.BLOCK);
            bb.setTranslation(-be.getPos().getX(), -be.getPos().getY(), -be.getPos().getZ());
            mc.getBlockRendererDispatcher().getBlockModelRenderer().renderModel(be.getWorld(), model, st, be.getPos(), bb, false);
            bb.setTranslation(0, 0, 0);
            tess.draw();
            GlStateManager.popMatrix();
        }
        RenderHelper.enableStandardItemLighting();
    }

    private static void rotateZ(double px, double py, double radians) {
        GlStateManager.translate(px / 16, py / 16, 0.75);
        GlStateManager.rotate((float) Math.toDegrees(radians), 0, 0, 1);
        GlStateManager.translate(-px / 16, -py / 16, -0.75);
    }

    @Override
    public boolean isGlobalRenderer(TileFuelMachine te) { return true; }
}
