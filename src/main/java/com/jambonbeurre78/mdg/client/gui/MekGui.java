package com.jambonbeurre78.mdg.client.gui;

import com.jambonbeurre78.mdg.MDG;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.renderer.texture.TextureMap;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.FluidStack;
import org.lwjgl.opengl.GL11;

import javax.annotation.Nullable;

/**
 * Mekanism-look GUI pieces: nine-slice panels and screens, fluid gauges, power bars, buttons and needle dials.
 * Modified for the 1.12.2 port: Gui / Tessellator drawing instead of GuiGraphics.
 * Based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0); textures partly from Mekanism (MIT).
 */
public final class MekGui {
    public static final ResourceLocation BASE = tex("mek/base"), SCREEN = tex("mek/inner_screen"), BUTTON = tex("mek/button");
    public static final ResourceLocation GAUGE = tex("mek/gauge/normal"), GAUGE_TICKS = tex("mek/gauge/standard");
    public static final ResourceLocation BAR = tex("mek/bar/base"), POWER_V = tex("mek/bar/vertical_power");
    public static final int TEXT = 0x404040, SCREEN_TEXT = 0x3CFE9A, SCREEN_WARN = 0xFFB040, SCREEN_BAD = 0xFF5050;

    private MekGui() {}

    public static ResourceLocation tex(String path) { return new ResourceLocation(MDG.MODID, "textures/gui/" + path + ".png"); }

    private static void bind(ResourceLocation t) { Minecraft.getMinecraft().getTextureManager().bindTexture(t); }

    /** draw region (u, v, rw, rh) of a texW x texH texture stretched to w x h */
    public static void blit(ResourceLocation t, int x, int y, int w, int h, float u, float v, int rw, int rh, int texW, int texH) {
        bind(t);
        GlStateManager.color(1, 1, 1, 1);
        GlStateManager.enableBlend();
        Gui.drawScaledCustomSizeModalRect(x, y, u, v, rw, rh, w, h, texW, texH);
    }

    public static void nine(ResourceLocation t, int x, int y, int w, int h, int b, int texW, int texH) {
        nine(t, x, y, w, h, b, 0, 0, texW, texH, texW, texH);
    }

    public static void nine(ResourceLocation t, int x, int y, int w, int h, int b, int u, int v, int regW, int regH, int texW, int texH) {
        int mw = regW - 2 * b, mh = regH - 2 * b, iw = w - 2 * b, ih = h - 2 * b;
        blit(t, x, y, b, b, u, v, b, b, texW, texH);
        blit(t, x + w - b, y, b, b, u + regW - b, v, b, b, texW, texH);
        blit(t, x, y + h - b, b, b, u, v + regH - b, b, b, texW, texH);
        blit(t, x + w - b, y + h - b, b, b, u + regW - b, v + regH - b, b, b, texW, texH);
        if (iw > 0) {
            blit(t, x + b, y, iw, b, u + b, v, mw, b, texW, texH);
            blit(t, x + b, y + h - b, iw, b, u + b, v + regH - b, mw, b, texW, texH);
        }
        if (ih > 0) {
            blit(t, x, y + b, b, ih, u, v + b, b, mh, texW, texH);
            blit(t, x + w - b, y + b, b, ih, u + regW - b, v + b, b, mh, texW, texH);
        }
        if (iw > 0 && ih > 0) blit(t, x + b, y + b, iw, ih, u + b, v + b, mw, mh, texW, texH);
    }

    public static void panel(int x, int y, int w, int h) { nine(BASE, x, y, w, h, 4, 256, 256); }

    public static void screen(int x, int y, int w, int h) { nine(SCREEN, x, y, w, h, 2, 256, 256); }

    public static void fluidGauge(int x, int y, int w, int h, @Nullable FluidStack stack, int capacity) {
        nine(GAUGE, x, y, w, h, 2, 5, 5);
        if (stack != null && stack.amount > 0 && capacity > 0) {
            int inner = h - 2;
            int fill = Math.max(1, (int) Math.round(inner * Math.min(1.0, (double) stack.amount / capacity)));
            fluid(stack, x + 1, y + 1 + inner - fill, w - 2, fill);
        }
        blit(GAUGE_TICKS, x + 1, y + 1, w - 2, h - 2, 0, 0, 16, 58, 16, 58);
    }

    /** the fluid's still texture, tiled bottom-up, tinted with its colour */
    public static void fluid(FluidStack stack, int x, int y, int w, int h) {
        if (stack == null || stack.amount <= 0 || w <= 0 || h <= 0) return;
        ResourceLocation still = stack.getFluid().getStill(stack);
        if (still == null) return;
        Minecraft mc = Minecraft.getMinecraft();
        TextureAtlasSprite sprite = mc.getTextureMapBlocks().getAtlasSprite(still.toString());
        int color = stack.getFluid().getColor(stack);
        float r = (color >> 16 & 255) / 255f, g = (color >> 8 & 255) / 255f, b = (color & 255) / 255f, a = (color >>> 24 & 255) / 255f;
        if (a == 0) a = 1;
        mc.getTextureManager().bindTexture(TextureMap.LOCATION_BLOCKS_TEXTURE);
        GlStateManager.enableBlend();
        Tessellator tess = Tessellator.getInstance();
        BufferBuilder bb = tess.getBuffer();
        bb.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION_TEX_COLOR);      // tint per vertex: glColor is not honoured by every renderer
        int bottom = y + h;
        for (int done = 0; done < h; done += 16) {
            int th = Math.min(16, h - done);
            int y1 = bottom - done, y0 = y1 - th;
            float v0 = sprite.getInterpolatedV(16 - th), v1 = sprite.getMaxV();
            for (int across = 0; across < w; across += 16) {
                int tw = Math.min(16, w - across);
                int x0 = x + across, x1 = x0 + tw;
                float u0 = sprite.getMinU(), u1 = sprite.getInterpolatedU(tw);
                bb.pos(x0, y1, 0).tex(u0, v1).color(r, g, b, a).endVertex();
                bb.pos(x1, y1, 0).tex(u1, v1).color(r, g, b, a).endVertex();
                bb.pos(x1, y0, 0).tex(u1, v0).color(r, g, b, a).endVertex();
                bb.pos(x0, y0, 0).tex(u0, v0).color(r, g, b, a).endVertex();
            }
        }
        tess.draw();
        GlStateManager.color(1, 1, 1, 1);
    }

    public static void powerBar(int x, int y, int w, int h, double fraction) {
        nine(BAR, x, y, w, h, 2, 5, 5);
        int inner = h - 2;
        int fill = (int) Math.round(inner * Math.max(0, Math.min(1, fraction)));
        if (fill > 0) blit(POWER_V, x + 1, y + 1 + inner - fill, w - 2, fill, 0, 52f - 52f * fill / inner, 4, 52 * fill / inner, 4, 52);
    }

    public static void hBar(int x, int y, int w, int h, double fraction, int argb) {
        nine(BAR, x, y, w, h, 2, 5, 5);
        int fill = (int) Math.round((w - 2) * Math.max(0, Math.min(1, fraction)));
        if (fill > 0) Gui.drawRect(x + 1, y + 1, x + 1 + fill, y + h - 1, argb);
    }

    public static void button(FontRenderer font, int x, int y, int w, int h, String label, boolean hovered, boolean active) {
        int row = !active ? 0 : hovered ? 2 : 1;
        nine(BUTTON, x, y, w, h, 2, 0, row * 20, 200, 20, 200, 60);
        font.drawStringWithShadow(label, x + w / 2f - font.getStringWidth(label) / 2f, y + (h - 8) / 2f, active ? 0xFFFFFF : 0xA0A0A0);
    }

    public static void iconButton(int x, int y, int size, ResourceLocation icon, boolean hovered) {
        nine(BUTTON, x, y, size, size, 2, 0, (hovered ? 2 : 1) * 20, 200, 20, 200, 60);
        blit(icon, x + (size - 18) / 2, y + (size - 18) / 2, 18, 18, 0, 0, 18, 18, 18, 18);
    }

    public static void dial(FontRenderer font, ResourceLocation face, int x, int y, int size, double fraction, String value, String unit) {
        blit(face, x, y, size, size, 0, 0, 64, 64, 64, 64);
        double f = Math.max(0, Math.min(1.05, fraction));
        double a = Math.toRadians(225 - 270 * f);
        double cx = x + size / 2.0, cy = y + size / 2.0, len = size * 0.38;
        int steps = (int) (len * 2);
        for (int i = 2; i <= steps; i++) {
            double t = (double) i / steps * len;
            int px = (int) Math.round(cx + t * Math.cos(a)), py = (int) Math.round(cy - t * Math.sin(a));
            Gui.drawRect(px, py, px + 1, py + 1, 0xFFFF5040);
        }
        Gui.drawRect((int) cx - 1, (int) cy - 1, (int) cx + 2, (int) cy + 2, 0xFF8B8B8B);
        GlStateManager.pushMatrix();
        GlStateManager.translate(cx, y + size * 0.66, 0);
        GlStateManager.scale(0.6f, 0.6f, 1);
        font.drawString(value, -font.getStringWidth(value) / 2, 0, SCREEN_TEXT);
        font.drawString(unit, -font.getStringWidth(unit) / 2, 10, 0x8B8B8B);
        GlStateManager.popMatrix();
    }

    public static void screenLine(FontRenderer font, String text, int x, int y, int color) {
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, 0);
        GlStateManager.scale(0.75f, 0.75f, 1);
        font.drawString(text, 0, 0, color);
        GlStateManager.popMatrix();
    }

    public static boolean in(int mx, int my, int x, int y, int w, int h) { return mx >= x && my >= y && mx < x + w && my < y + h; }

    public static void slot(int x, int y) {
        Gui.drawRect(x, y, x + 18, y + 18, 0xFF8B8B8B);
        Gui.drawRect(x, y, x + 17, y + 1, 0xFF373737);
        Gui.drawRect(x, y, x + 1, y + 17, 0xFF373737);
        Gui.drawRect(x + 1, y + 17, x + 18, y + 18, 0xFFFFFFFF);
        Gui.drawRect(x + 17, y + 1, x + 18, y + 18, 0xFFFFFFFF);
    }

    public static void playerSlots(int left, int top, int panelHeight) {
        int y0 = top + panelHeight + 14, x0 = left + 19;
        for (int row = 0; row < 3; row++) for (int col = 0; col < 9; col++) slot(x0 + col * 18 - 1, y0 + row * 18 - 1);
        for (int col = 0; col < 9; col++) slot(x0 + col * 18 - 1, y0 + 58 - 1);
    }
}
