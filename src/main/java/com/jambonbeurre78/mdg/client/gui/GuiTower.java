package com.jambonbeurre78.mdg.client.gui;

import com.jambonbeurre78.mdg.cooling.TileTowerController;
import com.jambonbeurre78.mdg.menu.ContainerTower;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.resources.I18n;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** The cooling tower screen. Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0). */
public class GuiTower extends GuiContainer {
    private static final int GAUGE_W = 18, GAUGE_H = 60, SCR_X = 50, SCR_W = 140;
    private final TileTowerController be;

    public GuiTower(ContainerTower c) {
        super(c);
        this.be = c.be;
        this.xSize = 198;
        this.ySize = 208;
    }

    private static String tr(String key, Object... args) { return I18n.format("gui.mekanismdieselgenerators.tower." + key, args); }

    @Override
    public void drawScreen(int mx, int my, float partial) {
        drawDefaultBackground();
        super.drawScreen(mx, my, partial);
        renderHoveredToolTip(mx, my);
        List<String> tip = new ArrayList<>();
        if (MekGui.in(mx, my, guiLeft + 8, guiTop + 18, GAUGE_W, GAUGE_H)) tankTip(tip, "hot", be.hotTank());
        else if (MekGui.in(mx, my, guiLeft + 28, guiTop + 18, GAUGE_W, GAUGE_H)) tankTip(tip, "cold", be.coldTank());
        if (!tip.isEmpty()) drawHoveringText(tip, mx, my);
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partial, int mx, int my) {
        RenderHelper.disableStandardItemLighting();
        GlStateManager.disableLighting();
        GlStateManager.color(1, 1, 1, 1);
        int x = guiLeft, y = guiTop;
        MekGui.panel(x, y, xSize, ySize);
        MekGui.playerSlots(x, y, ContainerTower.PANEL_HEIGHT);
        MekGui.fluidGauge(x + 8, y + 18, GAUGE_W, GAUGE_H, be.hotTank().getFluid(), be.hotTank().getCapacity());
        MekGui.fluidGauge(x + 28, y + 18, GAUGE_W, GAUGE_H, be.coldTank().getFluid(), be.coldTank().getCapacity());
        MekGui.screen(x + SCR_X, y + 18, SCR_W, GAUGE_H);
        int ly = y + 22;
        if (!be.isFormed()) {
            MekGui.screenLine(fontRenderer, tr("not_formed"), x + SCR_X + 4, ly, MekGui.SCREEN_BAD);
            if (!be.errorKey().isEmpty())
                MekGui.screenLine(fontRenderer, I18n.format(be.errorKey()).replace("%s", "?"), x + SCR_X + 4, ly + 10, MekGui.SCREEN_WARN);
        } else {
            String[] lines = {tr("formed"), tr("size", be.levels(), be.volume()), tr("base", be.baseArea(), be.louvers()), tr("fill", be.fills(), be.valveCount()),
                    tr("flow", String.format(Locale.ROOT, "%.0f", be.flowNow()), String.format(Locale.ROOT, "%.0f", be.guiMaxFlow())),
                    tr("hourly", String.format(Locale.ROOT, "%.0f", be.flowNow() * 72))};
            for (String l : lines) {
                MekGui.screenLine(fontRenderer, l, x + SCR_X + 4, ly, MekGui.SCREEN_TEXT);
                ly += 9;
            }
        }
        double f = be.guiMaxFlow() > 0 ? be.flowNow() / be.guiMaxFlow() : 0;
        fontRenderer.drawString(tr("load"), x + 8, y + 84, MekGui.TEXT);
        MekGui.hBar(x + 8, y + 95, 182, 7, f, 0xFF4FA2FF);
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mx, int my) {
        fontRenderer.drawString(I18n.format("tile.mekanismdieselgenerators.cooling_tower_controller.name"), 8, 6, MekGui.TEXT);
        fontRenderer.drawString(I18n.format("container.inventory"), 8, ContainerTower.PANEL_HEIGHT + 3, MekGui.TEXT);
    }

    private static void tankTip(List<String> tip, String key, FluidTank tank) {
        FluidStack s = tank.getFluid();
        tip.add(I18n.format("gui.mekanismdieselgenerators.tower.tank." + key));
        tip.add(s == null || s.amount <= 0 ? I18n.format("gui.mekanismdieselgenerators.empty")
                : I18n.format("gui.mekanismdieselgenerators.amount", s.getLocalizedName(), s.amount, tank.getCapacity()));
    }
}
