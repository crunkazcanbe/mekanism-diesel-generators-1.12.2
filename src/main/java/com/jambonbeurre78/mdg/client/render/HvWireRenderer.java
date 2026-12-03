package com.jambonbeurre78.mdg.client.render;

import com.jambonbeurre78.mdg.MDG;
import com.jambonbeurre78.mdg.hv.HvConnectorBlock;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.entity.Entity;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.network.FMLNetworkEvent;
import net.minecraftforge.fml.relauncher.Side;
import org.lwjgl.opengl.GL11;

import java.util.*;

/**
 * Draws the HV wires the server sent (ModNetwork.HvSync): a thin square tube along a sagging curve (sag = span / 20)
 * between the connectors' attach points, up to 160 blocks away.
 * Modified for the 1.12.2 port: RenderWorldLastEvent + Tessellator. Based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
@Mod.EventBusSubscriber(modid = MDG.MODID, value = Side.CLIENT)
public final class HvWireRenderer {
    private static final ResourceLocation TEX = new ResourceLocation(MDG.MODID, "textures/item/hv_wire_cable.png");
    private static final float HALF = 0.05f;
    private static final Map<Long, Wire> WIRES = new HashMap<>();

    private HvWireRenderer() {}

    private static final class Wire {
        final BlockPos a, b;
        boolean built;
        int n, light;
        float[] ring;
        AxisAlignedBB box;
        Vec3d mid, pa;

        Wire(BlockPos a, BlockPos b) {
            this.a = a;
            this.b = b;
        }
    }

    private static long key(BlockPos a, BlockPos b) {
        long x = a.toLong(), y = b.toLong();
        return x < y ? x * 31 + y : y * 31 + x;
    }

    public static void apply(int mode, List<BlockPos> pairs) {
        if (mode == 0) WIRES.clear();
        for (int i = 0; i + 1 < pairs.size(); i += 2) {
            BlockPos a = pairs.get(i), b = pairs.get(i + 1);
            if (mode == 2) WIRES.remove(key(a, b));
            else WIRES.put(key(a, b), new Wire(a, b));
        }
    }

    public static int total() { return WIRES.size(); }

    @SubscribeEvent
    public static void loggedOut(FMLNetworkEvent.ClientDisconnectionFromServerEvent e) { WIRES.clear(); }

    private static boolean build(Wire w, World world) {
        if (!world.isBlockLoaded(w.a) || !world.isBlockLoaded(w.b)) return false;
        IBlockState sa = world.getBlockState(w.a), sb = world.getBlockState(w.b);
        if (!(sa.getBlock() instanceof HvConnectorBlock) || !(sb.getBlock() instanceof HvConnectorBlock)) return false;
        Vec3d pa = HvConnectorBlock.attach(w.a, sa), pb = HvConnectorBlock.attach(w.b, sb);
        double dx = pb.x - pa.x, dy = pb.y - pa.y, dz = pb.z - pa.z;
        double span = Math.sqrt(dx * dx + dz * dz), sag = span / 20, len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        int n = Math.max(6, Math.min(20, (int) Math.round(len / 2.5)));
        w.n = n;
        w.ring = new float[(n + 1) * 12];
        double ux = -dz, uz = dx, ul = Math.sqrt(ux * ux + uz * uz);
        if (ul < 1e-6) {
            ux = 1;
            uz = 0;
            ul = 1;
        }
        ux /= ul;
        uz /= ul;
        double ddx = dx / len, ddy = dy / len, ddz = dz / len;
        double vx = ddy * uz, vy = ddz * ux - ddx * uz, vz = -ddy * ux, vl = Math.sqrt(vx * vx + vy * vy + vz * vz);
        vx /= vl;
        vy /= vl;
        vz /= vl;
        double[][] corner = {{1, 1}, {-1, 1}, {-1, -1}, {1, -1}};
        double minX = 1e9, minY = 1e9, minZ = 1e9, maxX = -1e9, maxY = -1e9, maxZ = -1e9;
        for (int i = 0; i <= n; i++) {
            double t = (double) i / n, px = dx * t, py = dy * t - 4 * sag * t * (1 - t), pz = dz * t;
            for (int k = 0; k < 4; k++) {
                double cu = corner[k][0], cv = corner[k][1];
                float x = (float) (px + (ux * cu + vx * cv) * HALF), y = (float) (py + vy * cv * HALF), z = (float) (pz + (uz * cu + vz * cv) * HALF);
                int o = i * 12 + k * 3;
                w.ring[o] = x;
                w.ring[o + 1] = y;
                w.ring[o + 2] = z;
                minX = Math.min(minX, x); minY = Math.min(minY, y); minZ = Math.min(minZ, z);
                maxX = Math.max(maxX, x); maxY = Math.max(maxY, y); maxZ = Math.max(maxZ, z);
            }
        }
        w.pa = pa;
        w.box = new AxisAlignedBB(pa.x + minX - 0.2, pa.y + minY - 0.2, pa.z + minZ - 0.2, pa.x + maxX + 0.2, pa.y + maxY + 0.2, pa.z + maxZ + 0.2);
        w.mid = new Vec3d(pa.x + dx / 2, pa.y + dy / 2 - sag, pa.z + dz / 2);
        w.light = world.getCombinedLight(new BlockPos(w.mid), 0);
        w.built = true;
        return true;
    }

    @SubscribeEvent
    public static void render(RenderWorldLastEvent e) {
        if (WIRES.isEmpty()) return;
        Minecraft mc = Minecraft.getMinecraft();
        Entity cam = mc.getRenderViewEntity();
        if (mc.world == null || cam == null) return;
        float pt = e.getPartialTicks();
        double cx = cam.lastTickPosX + (cam.posX - cam.lastTickPosX) * pt, cy = cam.lastTickPosY + (cam.posY - cam.lastTickPosY) * pt,
                cz = cam.lastTickPosZ + (cam.posZ - cam.lastTickPosZ) * pt;
        Frustum frustum = new Frustum();
        frustum.setPosition(cx, cy, cz);
        mc.getTextureManager().bindTexture(TEX);
        GlStateManager.disableCull();
        GlStateManager.enableTexture2D();
        GlStateManager.color(1, 1, 1, 1);
        Tessellator tes = Tessellator.getInstance();
        BufferBuilder bb = tes.getBuffer();
        for (Wire w : WIRES.values()) {
            double ddx = w.a.getX() + 0.5 - cx, ddz = w.a.getZ() + 0.5 - cz;
            if (ddx * ddx + ddz * ddz > 240 * 240) continue;
            if (!w.built && !build(w, mc.world)) continue;
            double mx = w.mid.x - cx, mz = w.mid.z - cz;
            if (mx * mx + mz * mz > 160 * 160 || !frustum.isBoundingBoxInFrustum(w.box)) continue;
            if (!(mc.world.getBlockState(w.a).getBlock() instanceof HvConnectorBlock) || !(mc.world.getBlockState(w.b).getBlock() instanceof HvConnectorBlock)) {
                w.built = false;
                continue;
            }
            OpenGlHelper.setLightmapTextureCoords(OpenGlHelper.lightmapTexUnit, w.light & 0xFFFF, w.light >> 16);
            double ox = w.pa.x - cx, oy = w.pa.y - cy, oz = w.pa.z - cz;
            bb.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX);
            float[] r = w.ring;
            for (int s = 0; s < w.n; s++) {
                for (int k = 0; k < 4; k++) {
                    int o0 = s * 12 + k * 3, o1 = s * 12 + (k + 1 & 3) * 3, p0 = o0 + 12, p1 = o1 + 12;
                    bb.pos(ox + r[o0], oy + r[o0 + 1], oz + r[o0 + 2]).tex(0, 0).endVertex();
                    bb.pos(ox + r[p0], oy + r[p0 + 1], oz + r[p0 + 2]).tex(1, 0).endVertex();
                    bb.pos(ox + r[p1], oy + r[p1 + 1], oz + r[p1 + 2]).tex(1, 1).endVertex();
                    bb.pos(ox + r[o1], oy + r[o1 + 1], oz + r[o1 + 2]).tex(0, 1).endVertex();
                }
            }
            tes.draw();
        }
        GlStateManager.enableCull();
    }
}
