package com.jambonbeurre78.mdg.client.gui;

import com.jambonbeurre78.mdg.menu.ContainerViewer;
import com.jambonbeurre78.mdg.process.RefineryUnit;
import com.jambonbeurre78.mdg.process.TileRefineryUnit;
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

/** Refinery / offshore unit screen (upstream ProcessScreen.renderUnit): one gauge per tank, item windows, energy, status, throughput.
 *  Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0). */
public class GuiRefineryUnit extends GuiContainer {
    public static final int PANEL = 144;
    private static final int GAUGE_H = 40, SCR_Y = 66, SCR_H = 44, BAR_Y = 128;
    private final TileRefineryUnit be;

    public GuiRefineryUnit(ContainerViewer c) {
        super(c);
        this.be = (TileRefineryUnit) c.be;
        this.xSize = 198;
        this.ySize = PANEL + 96;
    }

    private static String tr(String key, Object... args) { return I18n.format("gui.mekanismdieselgenerators.process." + key, args); }

    /** {slot index, x} for every shown column; shared tanks show once. */
    private List<int[]> columns() {
        List<int[]> out = new ArrayList<>();
        RefineryUnit u = be.unit();
        FluidTank[] t = be.tanks();
        int n = 0;
        for (int i = 0; i < u.slots().size(); i++) if (u.slots().get(i).isItem() || i == 0 || t[i] != t[0]) n++;
        int step = Math.min(20, 166 / Math.max(1, n)), gx = guiLeft + 8;
        for (int i = 0; i < u.slots().size(); i++) {
            if (!u.slots().get(i).isItem() && i > 0 && t[i] == t[0]) continue;
            out.add(new int[]{i, gx, step - 2});
            gx += step;
        }
        return out;
    }

    private boolean usesEnergy() { return be.unit().fe() > 0 || be.energyMode(); }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partial, int mx, int my) {
        if (be.unit() == null) return;
        RenderHelper.disableStandardItemLighting();
        GlStateManager.disableLighting();
        GlStateManager.color(1, 1, 1, 1);
        int x = guiLeft, y = guiTop;
        MekGui.panel(x, y, xSize, ySize);
        MekGui.playerSlots(x, y, PANEL);
        RefineryUnit u = be.unit();
        FluidTank[] tanks = be.tanks();
        for (int[] c : columns()) {
            RefineryUnit.Slot sl = u.slots().get(c[0]);
            if (sl.isItem()) {
                MekGui.screen(c[1], y + 18 + GAUGE_H - 18, 18, 18);
                ItemStack it = sl.input() ? be.itemIn() : be.itemOut();
                if (!it.isEmpty()) {
                    RenderHelper.enableGUIStandardItemLighting();
                    itemRender.renderItemAndEffectIntoGUI(it, c[1] + 1, y + 18 + GAUGE_H - 17);
                    itemRender.renderItemOverlays(fontRenderer, it, c[1] + 1, y + 18 + GAUGE_H - 17);
                    RenderHelper.disableStandardItemLighting();
                    GlStateManager.disableLighting();
                }
            } else {
                MekGui.fluidGauge(c[1], y + 18, c[2], GAUGE_H, tanks[c[0]].getFluid(), tanks[c[0]].getCapacity());
            }
            fontRenderer.drawString(sl.input() ? "▶" : "◀", c[1] + c[2] / 2 - 3, y + 18 + GAUGE_H + 1, sl.input() ? 0x2E7D32 : 0xB71C1C);
        }
        if (usesEnergy()) MekGui.powerBar(x + 180, y + 18, 10, GAUGE_H, (double) be.energyStored() / Math.max(1, be.energyCap()));
        MekGui.screen(x + 8, y + SCR_Y, 182, SCR_H);
        List<String> lines = new ArrayList<>();
        boolean bad = !be.working() && !be.powered();
        lines.add(be.shaftStalled() ? tr("separator.stalled") : be.working() ? tr("unit.running") : be.powered() ? tr("unit.waiting")
                : u.shaft() ? tr("separator.no_shaft") : tr("no_power"));
        if (u.shaft())
            lines.add(be.energyMode() ? tr("unit.fe_mode", u.energyModeFe() + u.fe())
                    : tr("separator.speed", Math.round(be.shaftRpm())) + "   " + tr("separator.torque",
                    Math.round(TileRefineryUnit.shaftImpact(be.type()) * be.shaftRpm() * (be.working() ? 1 : 0.1))));
        else if (u.fe() > 0) lines.add(tr("unit.energy", u.fe()));
        if (be.feMade() > 0) lines.add(tr("unit.fe_made", be.feMade()));
        lines.add(tr("separator.flow", (int) be.rateNow()) + "   " + tr("separator.hour", String.format(Locale.ROOT, "%.0f", be.rateNow() * 72)));
        int ly = y + SCR_Y + 4;
        for (int i = 0; i < lines.size() && i < 4; i++) {
            MekGui.screenLine(fontRenderer, lines.get(i), x + 12, ly, i == 0 && (bad || be.shaftStalled()) ? MekGui.SCREEN_BAD : MekGui.SCREEN_TEXT);
            ly += 10;
        }
        fontRenderer.drawString(tr("unit.load"), x + 8, y + BAR_Y - 11, MekGui.TEXT);
        MekGui.hBar(x + 8, y + BAR_Y, 182, 7, be.rateNow() / Math.max(1, u.flow()), 0xFFF07F20);
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mx, int my) {
        fontRenderer.drawString(I18n.format("machine.mekanismdieselgenerators." + be.type().id()), 8, 6, MekGui.TEXT);
        fontRenderer.drawString(I18n.format("container.inventory"), 8, PANEL + 3, MekGui.TEXT);
    }

    @Override
    public void drawScreen(int mx, int my, float partial) {
        drawDefaultBackground();
        super.drawScreen(mx, my, partial);
        renderHoveredToolTip(mx, my);
        if (be.unit() == null) return;
        List<String> tip = new ArrayList<>();
        FluidTank[] tanks = be.tanks();
        for (int[] c : columns()) {
            if (!MekGui.in(mx, my, c[1], guiTop + 18, c[2], GAUGE_H)) continue;
            RefineryUnit.Slot sl = be.unit().slots().get(c[0]);
            tip.add(tr(sl.input() ? "unit.in" : "unit.out", tr("slot." + sl.key())));
            if (sl.isItem()) {
                ItemStack it = sl.input() ? be.itemIn() : be.itemOut();
                tip.add(it.isEmpty() ? I18n.format("gui.mekanismdieselgenerators.empty") : it.getCount() + " x " + it.getDisplayName());
            } else {
                FluidStack s = tanks[c[0]].getFluid();
                tip.add(s == null || s.amount <= 0 ? I18n.format("gui.mekanismdieselgenerators.empty")
                        : I18n.format("gui.mekanismdieselgenerators.amount", s.getLocalizedName(), s.amount, tanks[c[0]].getCapacity()));
            }
        }
        if (usesEnergy() && MekGui.in(mx, my, guiLeft + 180, guiTop + 18, 10, GAUGE_H))
            tip.add(I18n.format("gui.mekanismdieselgenerators.energy", be.energyStored(), be.energyCap()));
        if (!tip.isEmpty()) drawHoveringText(tip, mx, my);
    }
}
