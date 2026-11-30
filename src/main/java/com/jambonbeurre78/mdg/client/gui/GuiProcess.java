package com.jambonbeurre78.mdg.client.gui;

import com.jambonbeurre78.mdg.Config;
import com.jambonbeurre78.mdg.genset.MachineType;
import com.jambonbeurre78.mdg.genset.TileProcessController;
import com.jambonbeurre78.mdg.menu.ContainerProcess;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.resources.I18n;
import net.minecraft.item.ItemStack;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Digester / packaged cooling tower screen. Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0). */
public class GuiProcess extends GuiContainer {
    private static final int GAUGE_W = 18, GAUGE_H = 60, POWER_X = 180;
    private final TileProcessController be;

    public GuiProcess(ContainerProcess c) {
        super(c);
        this.be = c.be;
        this.xSize = 198;
        this.ySize = ContainerProcess.PANEL_HEIGHT + 96;
    }

    private boolean digester() { return be.type() == MachineType.DIGESTER; }

    private FluidTank left() { return digester() ? be.waterTank() : be.hotTank(); }

    private FluidTank right() { return digester() ? be.gasTank() : be.coldTank(); }

    private static String tr(String key, Object... args) { return I18n.format("gui.mekanismdieselgenerators.process." + key, args); }

    @Override
    public void drawScreen(int mx, int my, float partial) {
        drawDefaultBackground();
        super.drawScreen(mx, my, partial);
        renderHoveredToolTip(mx, my);
        int gx = guiLeft + (digester() ? 28 : 8), y = guiTop + 18;
        List<String> tip = new ArrayList<>();
        if (MekGui.in(mx, my, gx, y, GAUGE_W, GAUGE_H)) tankTip(tip, left());
        else if (MekGui.in(mx, my, gx + 20, y, GAUGE_W, GAUGE_H)) tankTip(tip, right());
        else if (MekGui.in(mx, my, guiLeft + POWER_X, y, 10, GAUGE_H)) tip.add(I18n.format("gui.mekanismdieselgenerators.energy", be.energyStored(), be.energyCap()));
        if (!tip.isEmpty()) drawHoveringText(tip, mx, my);
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partial, int mx, int my) {
        RenderHelper.disableStandardItemLighting();
        GlStateManager.disableLighting();
        GlStateManager.color(1, 1, 1, 1);
        int x = guiLeft, y = guiTop;
        MekGui.panel(x, y, xSize, ySize);
        MekGui.playerSlots(x, y, ContainerProcess.PANEL_HEIGHT);
        boolean dig = digester();
        if (dig) {
            MekGui.screen(x + 8, y + 18, 18, 18);
            ItemStack feed = be.feedStack();
            if (!feed.isEmpty()) {
                RenderHelper.enableGUIStandardItemLighting();
                itemRender.renderItemAndEffectIntoGUI(feed, x + 9, y + 19);
                itemRender.renderItemOverlays(fontRenderer, feed, x + 9, y + 19);
                RenderHelper.disableStandardItemLighting();
                GlStateManager.disableLighting();
            }
        }
        int gx = dig ? x + 28 : x + 8, sx = x + 70;
        MekGui.fluidGauge(gx, y + 18, GAUGE_W, GAUGE_H, left().getFluid(), left().getCapacity());
        MekGui.fluidGauge(gx + 20, y + 18, GAUGE_W, GAUGE_H, right().getFluid(), right().getCapacity());
        MekGui.screen(sx, y + 18, 104, GAUGE_H);
        List<String> lines = new ArrayList<>();
        if (dig) {
            lines.add(tr(be.working() ? "running" : be.powered() ? "waiting" : "no_power"));
            lines.add(tr("digester.matter", (int) be.pending()));
            lines.add(tr("digester.rate", String.format(Locale.ROOT, "%.2f", be.rateNow())));
            lines.add(tr("digester.hour", String.format(Locale.ROOT, "%.0f", be.rateNow() * 72)));
        } else {
            lines.add(tr(be.working() ? (be.powered() ? "fan" : "natural") : "idle"));
            lines.add(tr("cooltower.flow", (int) be.rateNow()));
            lines.add(tr("cooltower.hour", String.format(Locale.ROOT, "%.0f", be.rateNow() * 72)));
        }
        int ly = y + 22;
        for (String l : lines) {
            MekGui.screenLine(fontRenderer, l, sx + 4, ly, l.equals(tr("no_power")) ? MekGui.SCREEN_BAD : MekGui.SCREEN_TEXT);
            ly += 10;
        }
        MekGui.powerBar(x + POWER_X, y + 18, 10, GAUGE_H, (double) be.energyStored() / Math.max(1, be.energyCap()));
        double f = dig ? Math.min(1, be.pending() / 4000) : be.rateNow() / Math.max(1, Config.SMALL_TOWER_FLOW);
        fontRenderer.drawString(tr(dig ? "digester.load" : "cooltower.load"), x + 8, y + 84, MekGui.TEXT);
        MekGui.hBar(x + 8, y + 95, 182, 7, f, dig ? 0xFF7FC860 : 0xFF4FA2FF);
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mx, int my) {
        fontRenderer.drawString(I18n.format("machine.mekanismdieselgenerators." + be.type().id()), 8, 6, MekGui.TEXT);
        fontRenderer.drawString(I18n.format("container.inventory"), 8, ContainerProcess.PANEL_HEIGHT + 3, MekGui.TEXT);
    }

    private static void tankTip(List<String> tip, FluidTank tank) {
        FluidStack s = tank.getFluid();
        tip.add(s == null || s.amount <= 0 ? I18n.format("gui.mekanismdieselgenerators.empty")
                : I18n.format("gui.mekanismdieselgenerators.amount", s.getLocalizedName(), s.amount, tank.getCapacity()));
    }
}
