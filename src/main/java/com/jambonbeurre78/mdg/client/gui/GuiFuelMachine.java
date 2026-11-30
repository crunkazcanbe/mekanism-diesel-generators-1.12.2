package com.jambonbeurre78.mdg.client.gui;

import com.jambonbeurre78.mdg.machines.FuelSpec;
import com.jambonbeurre78.mdg.machines.TileFuelMachine;
import com.jambonbeurre78.mdg.menu.ContainerFuelMachine;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.resources.I18n;
import net.minecraft.init.SoundEvents;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fluids.FluidStack;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Fuel machine screen: input gauges / slot, a screen with the recipe and status, output gauges / slot, energy and
 * progress; a port setup panel (the machine seen from above, click a port to cycle input / an output / off, right-click
 * back) and an upgrades panel (Mekanism speed + energy upgrades).
 * Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public class GuiFuelMachine extends GuiContainer {
    private static final String K = "gui.mekanismdieselgenerators.fuel_machine.";
    private static final int GAUGE_W = 18, GAUGE_H = 60, POWER_X = 180, LEGEND_X = 84, TAB = 14;
    private static final ResourceLocation CONFIG_ICON = MekGui.tex("mek/configuration"), UPGRADE_ICON = MekGui.tex("mek/upgrade"),
            SPEED_ICON = MekGui.tex("mek/upgrade_speed"), ENERGY_ICON = MekGui.tex("mek/upgrade_energy"),
            GAUGE_IN = MekGui.tex("mek/gauge/red"), GAUGE_OUT = MekGui.tex("mek/gauge/blue"), SLOT_IN = MekGui.tex("mek/slot/input"),
            SLOT_OUT = MekGui.tex("mek/slot/output");
    private static final int[] OUT_COLORS = {0xFF2F5BD8, 0xFF22B5B5, 0xFF9A48D0, 0xFFE0AF20};
    private final ContainerFuelMachine container;
    private final TileFuelMachine be;
    private boolean config, upgrades;

    public GuiFuelMachine(ContainerFuelMachine c) {
        super(c);
        this.container = c;
        this.be = c.be;
        this.xSize = 198;
        this.ySize = 208;
    }

    private static String tr(String key, Object... args) { return I18n.format(K + key, args); }

    public static int outColor(int mode) { return mode == FuelSpec.ITEM_OUT ? 0xFF9A6A3A : OUT_COLORS[Math.floorMod(mode, OUT_COLORS.length)]; }

    private static int modeColor(int mode) { return mode == TileFuelMachine.MODE_IN ? 0xFFC62828 : mode == TileFuelMachine.MODE_OFF ? 0xFF5A5A5A : outColor(mode); }

    private static String modeName(FuelSpec spec, int mode) {
        if (mode == TileFuelMachine.MODE_IN) return tr("mode.in");
        if (mode == TileFuelMachine.MODE_OFF) return tr("mode.off");
        String what = mode == FuelSpec.ITEM_OUT ? tr("item." + spec.itemOut.key) : tr("fluid." + spec.fluidOuts.get(mode).key);
        return tr("mode.out", what);
    }

    private static String portName(FuelSpec.Port p) {
        BlockPos c = p.cell;
        String face = p.face == EnumFacing.NORTH ? "front" : p.face == EnumFacing.SOUTH ? "back" : p.face == EnumFacing.EAST ? "left" : "right";
        String along = p.face.getAxis() == EnumFacing.Axis.Z ? (c.getX() > 0 ? "left" : c.getX() < 0 ? "right" : "middle")
                : (c.getZ() < 0 ? "front" : c.getZ() > 0 ? "back" : "middle");
        String n = tr("port_name", tr("face." + face), tr("along." + along));
        return c.getY() > 0 ? n + tr("upper") : n;
    }

    // ---- layout

    private int screenLeft(FuelSpec s) { return 8 + 20 * (s.fluidIns.size() + (s.itemIn != null ? 1 : 0)); }

    private int screenRight(FuelSpec s) { return 176 - 20 * (s.fluidOuts.size() + (s.itemOut != null ? 1 : 0)) - 2; }

    private int inGaugeX(int i) { return guiLeft + 8 + 20 * i; }

    private int outGaugeX(FuelSpec s, int i) { return guiLeft + 158 - 20 * (s.fluidOuts.size() - 1 - i); }

    private boolean overConfigTab(int mx, int my) { return MekGui.in(mx, my, guiLeft + xSize - TAB - 4, guiTop + 2, TAB, TAB); }

    private boolean overUpgradeTab(int mx, int my) { return MekGui.in(mx, my, guiLeft + xSize - 2 * TAB - 6, guiTop + 2, TAB, TAB); }

    private int cellX(BlockPos c) { return guiLeft + 20 + (1 - c.getX()) * 18; }

    private int cellY(BlockPos c) { return guiTop + 32 + (1 - c.getZ()) * 18; }

    private int[] portButton(FuelSpec.Port p) {
        int cx = cellX(p.cell), cy = cellY(p.cell);
        switch (p.face) {
            case NORTH: return new int[]{cx + 5, cy + 15};
            case SOUTH: return new int[]{cx + 5, cy - 5};
            case EAST: return new int[]{cx - 5, cy + 5};
            default: return new int[]{cx + 15, cy + 5};
        }
    }

    private int legendY(int i) { return guiTop + 30 + i * 10; }

    private int hoveredPort(int mx, int my) {
        if (!config) return -1;
        List<FuelSpec.Port> ports = be.spec().ports;
        for (int i = 0; i < ports.size(); i++) {
            int[] b = portButton(ports.get(i));
            if (MekGui.in(mx, my, b[0] - 1, b[1] - 1, 10, 10) || MekGui.in(mx, my, guiLeft + LEGEND_X - 1, legendY(i) - 1, xSize - LEGEND_X - 6, 10)) return i;
        }
        return -1;
    }

    // ---- draw

    @Override
    public void drawScreen(int mx, int my, float partial) {
        drawDefaultBackground();
        super.drawScreen(mx, my, partial);
        renderHoveredToolTip(mx, my);
        List<String> tip = new ArrayList<>();
        FuelSpec spec = be.spec();
        if (overConfigTab(mx, my)) tip.add(tr("config"));
        else if (overUpgradeTab(mx, my)) tip.add(tr("upgrades"));
        else if (config) {
            int p = hoveredPort(mx, my);
            if (p >= 0) {
                tip.add(portName(spec.ports.get(p)));
                tip.add(modeName(spec, be.mode(p)));
                tip.add("§7" + tr("config_click"));
            }
        } else if (!upgrades) {
            for (int i = 0; i < spec.fluidIns.size(); i++)
                if (MekGui.in(mx, my, inGaugeX(i), guiTop + 18, GAUGE_W, GAUGE_H)) tankTip(tip, tr("fluid." + spec.fluidIns.get(i).key), be.inputs().get(i).getFluid(), spec.fluidIns.get(i).amount);
            for (int i = 0; i < spec.fluidOuts.size(); i++)
                if (MekGui.in(mx, my, outGaugeX(spec, i), guiTop + 18, GAUGE_W, GAUGE_H)) tankTip(tip, tr("fluid." + spec.fluidOuts.get(i).key), be.outputs().get(i).getFluid(), spec.fluidOuts.get(i).amount);
            if (MekGui.in(mx, my, guiLeft + POWER_X, guiTop + 18, 10, GAUGE_H)) tip.add(I18n.format("gui.mekanismdieselgenerators.energy", be.energyStored(), be.energyCap()));
        }
        if (!tip.isEmpty()) drawHoveringText(tip, mx, my);
    }

    private static void tankTip(List<String> tip, String name, FluidStack s, int perBatch) {
        tip.add(name);
        tip.add(s == null || s.amount <= 0 ? I18n.format("gui.mekanismdieselgenerators.empty")
                : I18n.format("gui.mekanismdieselgenerators.amount", s.getLocalizedName(), s.amount, TileFuelMachine.TANK));
        tip.add("§7" + tr("per_batch", perBatch + " mB"));
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partial, int mx, int my) {
        RenderHelper.disableStandardItemLighting();
        GlStateManager.disableLighting();
        GlStateManager.color(1, 1, 1, 1);
        int x = guiLeft, y = guiTop;
        FuelSpec spec = be.spec();
        MekGui.panel(x, y, xSize, ySize);
        MekGui.playerSlots(x, y, ContainerFuelMachine.PANEL_HEIGHT);
        for (int i = 0; i < spec.fluidIns.size(); i++) gauge(inGaugeX(i), y + 18, be.inputs().get(i).getFluid(), GAUGE_IN);
        for (int i = 0; i < spec.fluidOuts.size(); i++) {
            int gx = outGaugeX(spec, i);
            gauge(gx, y + 18, be.outputs().get(i).getFluid(), GAUGE_OUT);
            Gui.drawRect(gx + 2, y + 15, gx + 16, y + 17, outColor(i));
        }
        if (spec.itemIn != null) slot(x + ContainerFuelMachine.itemInX(spec), y + 18, SLOT_IN, tr("in"));
        if (spec.itemOut != null) {
            int sx = x + ContainerFuelMachine.itemOutX(spec);
            slot(sx, y + 18, SLOT_OUT, tr("out"));
            Gui.drawRect(sx + 2, y + 15, sx + 16, y + 17, outColor(FuelSpec.ITEM_OUT));
        }
        screenText(spec, x + screenLeft(spec), y + 18, screenRight(spec) - screenLeft(spec), GAUGE_H);
        MekGui.powerBar(x + POWER_X, y + 18, 10, GAUGE_H, (double) be.energyStored() / Math.max(1, be.energyCap()));
        fontRenderer.drawString(tr("progress"), x + 8, y + 90, MekGui.TEXT);
        MekGui.hBar(x + 8, y + 99, 182, 7, be.progress(), 0xFFF0B030);
        int tx = x + xSize - TAB - 4, ty = y + 2, ux = tx - TAB - 2;
        MekGui.nine(MekGui.BUTTON, tx, ty, TAB, TAB, 2, 0, (config || overConfigTab(mx, my) ? 2 : 1) * 20, 200, 20, 200, 60);
        MekGui.blit(CONFIG_ICON, tx + 1, ty + 1, 12, 12, 0, 0, 18, 18, 18, 18);
        MekGui.nine(MekGui.BUTTON, ux, ty, TAB, TAB, 2, 0, (upgrades || overUpgradeTab(mx, my) ? 2 : 1) * 20, 200, 20, 200, 60);
        MekGui.blit(UPGRADE_ICON, ux + 1, ty + 1, 12, 12, 0, 0, 18, 18, 18, 18);
        if (config) drawConfig(spec, mx, my);
        else if (upgrades) drawUpgrades();
    }

    private void gauge(int x, int y, FluidStack f, ResourceLocation frame) {
        MekGui.nine(frame, x, y, GAUGE_W, GAUGE_H, 2, 5, 5);
        if (f != null && f.amount > 0) {
            int inner = GAUGE_H - 2, fill = Math.max(1, (int) Math.round(inner * Math.min(1.0, (double) f.amount / TileFuelMachine.TANK)));
            MekGui.fluid(f, x + 1, y + 1 + inner - fill, GAUGE_W - 2, fill);
        }
        MekGui.blit(MekGui.GAUGE_TICKS, x + 1, y + 1, GAUGE_W - 2, GAUGE_H - 2, 0, 0, 16, 58, 16, 58);
    }

    private void slot(int x, int y, ResourceLocation frame, String tag) {
        MekGui.blit(frame, x, y, 18, 18, 0, 0, 18, 18, 18, 18);
        MekGui.screenLine(fontRenderer, tag, x + 9 - (int) (fontRenderer.getStringWidth(tag) * 0.375), y + 21, MekGui.TEXT);
    }

    private String fit(String text, int width) {
        if (fontRenderer.getStringWidth(text) * 0.75 <= width) return text;
        while (text.length() > 1 && fontRenderer.getStringWidth(text + "..") * 0.75 > width) text = text.substring(0, text.length() - 1);
        return text + "..";
    }

    private void screenText(FuelSpec spec, int x, int y, int w, int h) {
        MekGui.screen(x, y, w, h);
        String status = be.status();
        int col = status.equals("running") ? MekGui.SCREEN_TEXT : status.equals("no_power") || status.equals("output_full") ? MekGui.SCREEN_BAD : MekGui.SCREEN_WARN;
        int lx = x + 4, ly = y + 4, maxW = w - 7;
        MekGui.screenLine(fontRenderer, fit(tr("status." + status), maxW), lx, ly, col);
        ly += 11;
        for (FuelSpec.FluidIn in : spec.fluidIns) {
            MekGui.screenLine(fontRenderer, fit("- " + in.amount + " mB " + tr("fluid." + in.key), maxW), lx, ly, MekGui.SCREEN_TEXT);
            ly += 9;
        }
        if (spec.itemIn != null) {
            MekGui.screenLine(fontRenderer, fit("- " + spec.itemIn.count + " x " + tr("item." + spec.itemIn.key), maxW), lx, ly, MekGui.SCREEN_TEXT);
            ly += 9;
        }
        float deposit = be.deposit();
        if (spec.pumpsOil()) {
            MekGui.screenLine(fontRenderer, fit(deposit < 0 ? tr("deposit_any") : tr("deposit", Math.round(deposit * 100)), maxW), lx, ly,
                    deposit == 0 ? MekGui.SCREEN_BAD : MekGui.SCREEN_TEXT);
            ly += 9;
        }
        if (spec.fluidOuts.size() == 1) {
            FuelSpec.FluidOut o = spec.fluidOuts.get(0);
            int amount = spec.pumpsOil() && deposit >= 0 ? Math.round(o.amount * deposit) : o.amount;
            MekGui.screenLine(fontRenderer, fit("+ " + amount + " mB " + tr("fluid." + o.key), maxW), lx, ly, MekGui.SCREEN_TEXT);
        } else {
            int sum = 0;
            for (FuelSpec.FluidOut o : spec.fluidOuts) sum += o.amount;
            MekGui.screenLine(fontRenderer, fit("+ " + sum + " mB " + tr("products"), maxW), lx, ly, MekGui.SCREEN_TEXT);
        }
        MekGui.screenLine(fontRenderer, fit(tr("energy_use", be.fePerTick(), be.ticksPerBatch() / 20.0), maxW), lx, y + h - 11, 0x9AD8B0);
    }

    private void drawUpgrades() {
        int x = guiLeft, y = guiTop;
        GlStateManager.pushMatrix();
        GlStateManager.translate(0, 0, 300);
        MekGui.panel(x + 4, y + 17, xSize - 8, 93);
        fontRenderer.drawString(tr("upgrades"), x + 10, y + 20, MekGui.TEXT);
        String[] names = {"upgrade.speed", "upgrade.energy"};
        ResourceLocation[] icons = {SPEED_ICON, ENERGY_ICON};
        int[] counts = {be.speedUpgrades(), be.energyUpgrades()};
        for (int i = 0; i < 2; i++) {
            int sx = x + ContainerFuelMachine.UPGRADE_X + i * ContainerFuelMachine.UPGRADE_STEP, sy = y + ContainerFuelMachine.UPGRADE_Y;
            MekGui.slot(sx, sy);
            if (counts[i] == 0) {
                GlStateManager.enableBlend();
                GlStateManager.color(1, 1, 1, 0.35f);
                MekGui.blit(icons[i], sx + 1, sy + 1, 16, 16, 0, 0, 16, 16, 16, 16);
                GlStateManager.color(1, 1, 1, 1);
            }
            String label = tr(names[i]) + " " + counts[i] + "/8";
            fontRenderer.drawString(label, sx + 9 - fontRenderer.getStringWidth(label) / 2, sy - 11, MekGui.TEXT);
        }
        int top = y + ContainerFuelMachine.UPGRADE_Y + 24;
        MekGui.screen(x + 10, top, xSize - 20, 30);
        MekGui.screenLine(fontRenderer, tr("upgrade.batch", String.format(Locale.ROOT, "%.2f", be.ticksPerBatch() / 20.0), be.fePerTick()), x + 13, top + 3, MekGui.SCREEN_TEXT);
        MekGui.screenLine(fontRenderer, tr("upgrade.per_batch", (long) be.fePerTick() * be.ticksPerBatch()), x + 13, top + 12, MekGui.SCREEN_TEXT);
        MekGui.screenLine(fontRenderer, tr("upgrade.buffer", be.energyCap()), x + 13, top + 21, MekGui.SCREEN_TEXT);
        GlStateManager.popMatrix();
    }

    private void drawConfig(FuelSpec spec, int mx, int my) {
        int x = guiLeft, y = guiTop;
        GlStateManager.pushMatrix();
        GlStateManager.translate(0, 0, 300);
        MekGui.panel(x + 4, y + 17, xSize - 8, 93);
        fontRenderer.drawString(tr("config"), x + 10, y + 20, MekGui.TEXT);
        MekGui.screen(x + 18, y + 30, 58, 58);
        for (int cx = -1; cx <= 1; cx++)
            for (int cz = -1; cz <= 1; cz++) {
                int px = cellX(new BlockPos(cx, 0, cz)), py = cellY(new BlockPos(cx, 0, cz));
                Gui.drawRect(px + 1, py + 1, px + 17, py + 17, cz < 0 ? 0xFF4A5A52 : 0xFF3A4440);
            }
        String front = tr("front_label");
        MekGui.screenLine(fontRenderer, front, x + 47 - (int) (fontRenderer.getStringWidth(front) * 0.375), y + 91, MekGui.TEXT);
        List<FuelSpec.Port> ports = spec.ports;
        int hov = hoveredPort(mx, my);
        for (int i = 0; i < ports.size(); i++) {
            int[] b = portButton(ports.get(i));
            int col = modeColor(be.mode(i));
            Gui.drawRect(b[0] - 1, b[1] - 1, b[0] + 9, b[1] + 9, hov == i ? 0xFFFFFFFF : 0xFF1A1A1A);
            Gui.drawRect(b[0], b[1], b[0] + 8, b[1] + 8, col);
            if (ports.get(i).cell.getY() > 0) Gui.drawRect(b[0] + 3, b[1] + 1, b[0] + 5, b[1] + 3, 0xFFFFFFFF);
            int ly = legendY(i);
            Gui.drawRect(x + LEGEND_X - 1, ly - 1, x + LEGEND_X + 8, ly + 8, hov == i ? 0xFFFFFFFF : 0xFF1A1A1A);
            Gui.drawRect(x + LEGEND_X, ly, x + LEGEND_X + 7, ly + 7, col);
            int mode = be.mode(i);
            String what = mode < 0 ? modeName(spec, mode) : mode == FuelSpec.ITEM_OUT ? tr("item." + spec.itemOut.key) : tr("fluid." + spec.fluidOuts.get(mode).key);
            GlStateManager.pushMatrix();
            GlStateManager.translate(x + LEGEND_X + 11, ly, 0);
            GlStateManager.scale(0.75f, 0.75f, 1);
            fontRenderer.drawString(fit(portName(ports.get(i)) + ": " + what, xSize - LEGEND_X - 18), 0, 0, MekGui.TEXT);
            GlStateManager.popMatrix();
        }
        GlStateManager.pushMatrix();
        GlStateManager.translate(x + 10, y + 100, 0);
        GlStateManager.scale(0.75f, 0.75f, 1);
        fontRenderer.drawString(fit(tr("config_hint"), xSize - 20), 0, 0, 0x707070);
        GlStateManager.popMatrix();
        GlStateManager.popMatrix();
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mx, int my) {
        fontRenderer.drawString(I18n.format("tile.mekanismdieselgenerators." + be.spec().id + ".name"), 8, 6, MekGui.TEXT);
        fontRenderer.drawString(I18n.format("container.inventory"), 8, ContainerFuelMachine.PANEL_HEIGHT + 3, MekGui.TEXT);
    }

    private void click() { mc.getSoundHandler().playSound(PositionedSoundRecord.getMasterRecord(SoundEvents.UI_BUTTON_CLICK, 1f)); }

    @Override
    protected void mouseClicked(int mx, int my, int button) throws IOException {
        if (overConfigTab(mx, my)) {
            config = !config;
            upgrades = false;
            container.upgradesShown = false;
            click();
            return;
        }
        if (overUpgradeTab(mx, my)) {
            upgrades = !upgrades;
            config = false;
            container.upgradesShown = upgrades;
            click();
            return;
        }
        if (config) {
            int p = hoveredPort(mx, my);
            if (p >= 0 && (button == 0 || button == 1)) {
                mc.playerController.sendEnchantPacket(inventorySlots.windowId, ContainerFuelMachine.BUTTON_PORT + 2 * p + button);
                click();
                return;
            }
            if (MekGui.in(mx, my, guiLeft, guiTop, xSize, ContainerFuelMachine.PANEL_HEIGHT)) return;
        }
        super.mouseClicked(mx, my, button);
    }
}
