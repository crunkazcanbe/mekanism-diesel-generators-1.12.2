package com.jambonbeurre78.mdg.client.render;

import com.jambonbeurre78.mdg.genset.FormedPartBlock;
import com.jambonbeurre78.mdg.genset.MachineData;
import com.jambonbeurre78.mdg.genset.Multiblock;
import com.jambonbeurre78.mdg.genset.TileGensetController;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.tileentity.TileEntitySpecialRenderer;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.Rotation;
import net.minecraft.util.math.BlockPos;
import org.lwjgl.opengl.GL11;

/**
 * The radiator fans of the gensets, turning with the engine: four blades and a hub, coloured per machine.
 * Modified for the 1.12.2 port (TESR, untextured quads); based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public class FanRenderer extends TileEntitySpecialRenderer<TileGensetController> {
    @Override
    public void render(TileGensetController be, double x, double y, double z, float partial, int destroyStage, float alpha) {
        if (be.getWorld() == null || be.type() == null) return;
        MachineData data = MachineData.get(be.type());
        if (data.fans.isEmpty()) return;
        IBlockState st = be.getWorld().getBlockState(be.getPos());
        if (!(st.getBlock() instanceof FormedPartBlock)) return;
        EnumFacing facing = st.getValue(FormedPartBlock.FACING);
        Rotation rot = Multiblock.rotation(facing);
        BlockPos origin = Multiblock.origin(be.getPos(), facing, data.controller);
        float angle = be.fanAngle(partial);
        GlStateManager.disableTexture2D();
        GlStateManager.disableLighting();
        GlStateManager.enableCull();
        for (MachineData.Fan f : data.fans) {
            double[] p = rotate(rot, f.x - 0.5, f.y - 0.5, f.z - 0.5);
            double wx = origin.getX() + p[0] + 0.5, wy = origin.getY() + p[1] + 0.5, wz = origin.getZ() + p[2] + 0.5;
            int light = be.getWorld().getCombinedLight(new BlockPos(wx, wy, wz), 0);
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, light & 0xFFFF, light >> 16);
            GlStateManager.pushMatrix();
            GlStateManager.translate(x + wx - be.getPos().getX(), y + wy - be.getPos().getY(), z + wz - be.getPos().getZ());
            GlStateManager.rotate(yaw(rot), 0, 1, 0);
            if (f.axis == EnumFacing.Axis.X) GlStateManager.rotate(90, 0, 1, 0);
            else if (f.axis == EnumFacing.Axis.Y) GlStateManager.rotate(90, 1, 0, 0);
            GlStateManager.rotate(angle, 0, 0, 1);
            float r = (f.rgb >> 16 & 255) / 255f, g = (f.rgb >> 8 & 255) / 255f, b = (f.rgb & 255) / 255f;
            float R = (float) f.radius, w = (float) f.width / 2, t = 0.03125f, h = (float) f.hub / 2;
            for (int k = 0; k < 4; k++) {
                GlStateManager.pushMatrix();
                GlStateManager.rotate(45f * k, 0, 0, 1);
                GlStateManager.rotate(12f, 0, 1, 0);          // blade pitch
                box(-w, -R, -t, w, R, t, r, g, b);
                GlStateManager.popMatrix();
            }
            box(-h, -h, -0.15625f, h, h, 0.15625f, r * 0.75f, g * 0.75f, b * 0.75f);
            GlStateManager.popMatrix();
        }
        GlStateManager.enableLighting();
        GlStateManager.enableTexture2D();
    }

    private static float yaw(Rotation rot) {
        switch (rot) {
            case CLOCKWISE_90: return -90;
            case CLOCKWISE_180: return 180;
            case COUNTERCLOCKWISE_90: return 90;
            default: return 0;
        }
    }

    private static double[] rotate(Rotation rot, double x, double y, double z) {
        switch (rot) {
            case CLOCKWISE_90: return new double[]{-z, y, x};
            case CLOCKWISE_180: return new double[]{-x, y, -z};
            case COUNTERCLOCKWISE_90: return new double[]{z, y, -x};
            default: return new double[]{x, y, z};
        }
    }

    private static void box(float x0, float y0, float z0, float x1, float y1, float z1, float r, float g, float b) {
        Tessellator t = Tessellator.getInstance();
        BufferBuilder bb = t.getBuffer();
        bb.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_COLOR);
        quad(bb, x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0, r * 0.8f, g * 0.8f, b * 0.8f);
        quad(bb, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, r * 0.8f, g * 0.8f, b * 0.8f);
        quad(bb, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, r, g, b);
        quad(bb, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, r * 0.5f, g * 0.5f, b * 0.5f);
        quad(bb, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, r * 0.6f, g * 0.6f, b * 0.6f);
        quad(bb, x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1, r * 0.6f, g * 0.6f, b * 0.6f);
        t.draw();
    }

    private static void quad(BufferBuilder bb, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz,
                             float r, float g, float b) {
        bb.pos(ax, ay, az).color(r, g, b, 1f).endVertex();
        bb.pos(bx, by, bz).color(r, g, b, 1f).endVertex();
        bb.pos(cx, cy, cz).color(r, g, b, 1f).endVertex();
        bb.pos(dx, dy, dz).color(r, g, b, 1f).endVertex();
    }

    @Override
    public boolean isGlobalRenderer(TileGensetController te) { return true; }
}
