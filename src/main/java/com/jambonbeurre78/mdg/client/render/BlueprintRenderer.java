package com.jambonbeurre78.mdg.client.render;

import com.jambonbeurre78.mdg.MDG;
import com.jambonbeurre78.mdg.genset.*;
import com.jambonbeurre78.mdg.item.BlueprintItem;
import com.jambonbeurre78.mdg.registry.ModBlocks;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderGlobal;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.block.model.IBakedModel;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.client.resources.I18n;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.text.TextFormatting;
import net.minecraft.world.World;
import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import net.minecraftforge.fml.relauncher.Side;
import org.lwjgl.opengl.GL11;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.Map;

/**
 * The projected machine of the blueprint in hand: a see-through ghost of each missing construction block, red frames on
 * cells with something in the way, a frame round the whole machine, and the cell you look at named in the action bar.
 * Modified for the 1.12.2 port (RenderWorldLastEvent, ghost quads drawn with alpha); based on Mekanism Diesel
 * Generators by JambonBeurre78 (Apache-2.0).
 */
@Mod.EventBusSubscriber(modid = MDG.MODID, value = Side.CLIENT)
public final class BlueprintRenderer {
    private static final float GHOST_ALPHA = 0.45f;
    @Nullable
    private static String hovered, shown;
    private static int shownTicks;

    private BlueprintRenderer() {}

    @SubscribeEvent
    public static void render(RenderWorldLastEvent event) {
        Minecraft mc = Minecraft.getMinecraft();
        EntityPlayer player = mc.player;
        hovered = null;
        if (player == null || mc.world == null) return;
        ItemStack stack = player.getHeldItemMainhand();
        if (!(stack.getItem() instanceof BlueprintItem)) stack = player.getHeldItemOffhand();
        if (!(stack.getItem() instanceof BlueprintItem)) return;
        BlueprintItem.Anchor anchor = BlueprintItem.anchor(stack);
        if (anchor == null || anchor.origin.distanceSq(player.getPosition()) > 96 * 96) return;
        MachineData data = MachineData.get(BlueprintItem.machine(stack));
        World world = mc.world;
        float pt = event.getPartialTicks();
        double cx = player.lastTickPosX + (player.posX - player.lastTickPosX) * pt;
        double cy = player.lastTickPosY + (player.posY - player.lastTickPosY) * pt;
        double cz = player.lastTickPosZ + (player.posZ - player.lastTickPosZ) * pt;

        Map<BlockPos, IBlockState> ghosts = new HashMap<>(), wrong = new HashMap<>();
        AxisAlignedBB box = null;
        for (MachineData.Cell c : data.cells) {
            BlockPos p = Multiblock.toWorld(anchor.origin, anchor.facing, c.local);
            box = box == null ? new AxisAlignedBB(p) : box.union(new AxisAlignedBB(p));
            IBlockState now = world.getBlockState(p);
            if (now.getBlock() instanceof FormedPartBlock) continue;
            boolean replaceable = now.getBlock().isReplaceable(world, p);
            if (c.airCell()) {
                if (!now.getBlock().isAir(now, world, p) && !replaceable) wrong.put(p, net.minecraft.init.Blocks.AIR.getDefaultState());
            } else if (!(now.getBlock() instanceof ConstructionBlock && ((ConstructionBlock) now.getBlock()).symbol == c.symbol)) {
                IBlockState want = ModBlocks.construction(c.symbol).getDefaultState();
                if (replaceable) ghosts.put(p, want);
                else wrong.put(p, want);
            }
        }

        GlStateManager.pushMatrix();
        GlStateManager.translate(-cx, -cy, -cz);
        mc.getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ZERO);
        GlStateManager.disableLighting();
        GlStateManager.depthMask(false);
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder bb = tess.getBuffer();
        bb.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);
        for (Map.Entry<BlockPos, IBlockState> e : ghosts.entrySet()) ghost(bb, mc, e.getKey(), e.getValue());
        tess.draw();
        GlStateManager.depthMask(true);
        GlStateManager.disableTexture2D();
        GL11.glLineWidth(2f);
        for (BlockPos p : wrong.keySet()) RenderGlobal.drawSelectionBoundingBox(new AxisAlignedBB(p).grow(0.004), 1f, 0.2f, 0.2f, 1f);
        BlockPos aimed = aimedCell(mc, world, ghosts, wrong, pt);
        if (aimed != null) RenderGlobal.drawSelectionBoundingBox(new AxisAlignedBB(aimed).grow(0.01), 1f, 0.85f, 0.1f, 1f);
        if (box != null) RenderGlobal.drawSelectionBoundingBox(box.grow(0.02), 0.85f, 0.92f, 1f, 0.8f);
        GlStateManager.enableTexture2D();
        GlStateManager.enableLighting();
        GlStateManager.disableBlend();
        GlStateManager.popMatrix();

        if (aimed != null) {
            if (ghosts.containsKey(aimed)) {
                hovered = I18n.format("message.mekanismdieselgenerators.blueprint.here", I18n.format(ghosts.get(aimed).getBlock().getTranslationKey() + ".name"));
            } else {
                IBlockState need = wrong.get(aimed);
                hovered = TextFormatting.RED + (need.getBlock() == net.minecraft.init.Blocks.AIR ? I18n.format("message.mekanismdieselgenerators.blueprint.empty")
                        : I18n.format("message.mekanismdieselgenerators.blueprint.wrong", I18n.format(need.getBlock().getTranslationKey() + ".name")));
            }
        }
    }

    /** the block model's quads, slightly shrunk, see-through */
    private static void ghost(BufferBuilder bb, Minecraft mc, BlockPos p, IBlockState state) {
        IBakedModel model = mc.getBlockRendererDispatcher().getModelForState(state);
        int stride = DefaultVertexFormats.BLOCK.getIntegerSize();
        for (EnumFacing side : new EnumFacing[]{null, EnumFacing.DOWN, EnumFacing.UP, EnumFacing.NORTH, EnumFacing.SOUTH, EnumFacing.WEST, EnumFacing.EAST}) {
            for (BakedQuad q : model.getQuads(state, side, 0)) {
                int[] v = q.getVertexData();
                for (int i = 0; i < 4; i++) {
                    int o = i * stride;
                    double x = Float.intBitsToFloat(v[o]), y = Float.intBitsToFloat(v[o + 1]), z = Float.intBitsToFloat(v[o + 2]);
                    float u = Float.intBitsToFloat(v[o + 4]), w = Float.intBitsToFloat(v[o + 5]);
                    x = 0.5 + (x - 0.5) * 0.998;
                    y = 0.5 + (y - 0.5) * 0.998;
                    z = 0.5 + (z - 0.5) * 0.998;
                    bb.pos(p.getX() + x, p.getY() + y, p.getZ() + z).tex(u, w).color(1f, 1f, 1f, GHOST_ALPHA).endVertex();
                }
            }
        }
    }

    @Nullable
    private static BlockPos aimedCell(Minecraft mc, World world, Map<BlockPos, IBlockState> ghosts, Map<BlockPos, IBlockState> wrong, float pt) {
        if (ghosts.isEmpty() && wrong.isEmpty()) return null;
        Vec3d eye = mc.player.getPositionEyes(pt), look = mc.player.getLook(pt);
        BlockPos last = null;
        for (double t = 0; t <= 12; t += 0.05) {
            BlockPos p = new BlockPos(eye.add(look.scale(t)));
            if (p.equals(last)) continue;
            last = p;
            if (ghosts.containsKey(p) || wrong.containsKey(p)) return p;
            IBlockState s = world.getBlockState(p);
            if (!s.getBlock().isAir(s, world, p) && !s.getBlock().isReplaceable(world, p)) return null;
        }
        return null;
    }

    /** the looked-at cell's name in the action bar, refreshed every 2 s */
    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        String h = hovered;
        if (h != null && (!h.equals(shown) || ++shownTicks >= 40)) {
            Minecraft.getMinecraft().ingameGUI.setOverlayMessage(h, false);
            shownTicks = 0;
        }
        shown = h;
    }
}
