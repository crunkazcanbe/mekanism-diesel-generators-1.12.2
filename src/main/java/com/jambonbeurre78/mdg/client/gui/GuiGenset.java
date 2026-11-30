package com.jambonbeurre78.mdg.client.gui;

import com.jambonbeurre78.mdg.genset.Maintenance;
import com.jambonbeurre78.mdg.genset.MachineType;
import com.jambonbeurre78.mdg.genset.TileGensetController;
import com.jambonbeurre78.mdg.menu.ContainerGenset;
import com.jambonbeurre78.mdg.registry.ModItems;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.client.resources.I18n;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidTank;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The engine screen: rpm / kW / temperature dials, fuel + cold + hot water gauges, a status screen, the energy bar,
 * start / stop, redstone mode, auto / manual throttle with a slider, oil level and the part to service or replace.
 * Modified for the 1.12.2 port (GuiContainer); based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0).
 */
public class GuiGenset extends GuiContainer {
    private static final String K = "gui.mekanismdieselgenerators.";
    private static final ResourceLocation DIAL_RPM = MekGui.tex("dial_rpm"), DIAL_POWER = MekGui.tex("dial_power"), DIAL_TEMP = MekGui.tex("dial_temp");
    private static final ResourceLocation[] REDSTONE = {MekGui.tex("mek/redstone_control_disabled"), MekGui.tex("mek/redstone_control_high"),
            MekGui.tex("mek/redstone_control_low")};
    private static final int DIAL = 56, DIAL_Y = 18, ROW2 = 80, GAUGE_W = 18, GAUGE_H = 60, SCR_X = 70, SCR_W = 106, BAR_X = 182, BAR_W = 8;
    private static final int ROW3 = 146, BTN_W = 60, BTN_H = 20, ROW4 = 172, AUTO_W = 44, SLIDER_X = 58, SLIDER_W = 132, SLIDER_H = 12;
    private static final int ROW5 = 194, OIL_W = 92, SERVICE_X = 106;
    private final ContainerGenset container;
    private int dragThrottle = -1;

    public GuiGenset(ContainerGenset container) {
        super(container);
        this.container = container;
        this.xSize = 198;
        this.ySize = 316;
    }

    private TileGensetController be() { return container.be; }

    private static String tr(String key, Object... args) { return I18n.format(K + key, args); }

    private static String fmt0(double v) { return String.format(Locale.ROOT, "%.0f", v); }

    @Override
    public void drawScreen(int mx, int my, float partial) {
        drawDefaultBackground();
        super.drawScreen(mx, my, partial);
        renderHoveredToolTip(mx, my);
        List<String> tip = tooltip(mx, my);
        if (!tip.isEmpty()) drawHoveringText(tip, mx, my);
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partial, int mx, int my) {
        int x = this.guiLeft, y = this.guiTop;
        RenderHelper.disableStandardItemLighting();      // GuiContainer leaves item lighting on from the last frame
        GlStateManager.disableLighting();
        GlStateManager.color(1, 1, 1, 1);
        MekGui.panel(x, y, this.xSize, this.ySize);
        MekGui.playerSlots(x, y, ContainerGenset.PANEL_HEIGHT);
        TileGensetController be = be();
        MachineType type = be.type();
        if (type == null) return;

        double rpm = be.rpm();
        MekGui.dial(fontRenderer, DIAL_RPM, x + 10, y + DIAL_Y, DIAL, rpm / type.rpmScale, fmt0(rpm), "rpm");
        double kw = be.kw();
        MekGui.dial(fontRenderer, DIAL_POWER, x + 71, y + DIAL_Y, DIAL, kw / (type.ratedKw * 1.1), fmt0(kw), "kW");
        double t = Double.isNaN(be.temperature()) ? 20 : be.temperature();
        MekGui.dial(fontRenderer, DIAL_TEMP, x + 132, y + DIAL_Y, DIAL, t / (type.isTurbine() ? 900.0 : 120.0), fmt0(t), "°C");

        MekGui.fluidGauge(x + 8, y + ROW2, GAUGE_W, GAUGE_H, be.fuelTank().getFluid(), be.fuelTank().getCapacity());
        MekGui.fluidGauge(x + 28, y + ROW2, GAUGE_W, GAUGE_H, be.coldTank().getFluid(), be.coldTank().getCapacity());
        MekGui.fluidGauge(x + 48, y + ROW2, GAUGE_W, GAUGE_H, be.hotTank().getFluid(), be.hotTank().getCapacity());

        MekGui.screen(x + SCR_X, y + ROW2, SCR_W, GAUGE_H);
        int ly = y + ROW2 + 4;
        for (String[] l : readings(be)) {
            int color = l[1].equals("bad") ? MekGui.SCREEN_BAD : l[1].equals("warn") ? MekGui.SCREEN_WARN : MekGui.SCREEN_TEXT;
            MekGui.screenLine(fontRenderer, l[0], x + SCR_X + 4, ly, color);
            ly += 8;
        }
        double ef = be.energyCapacity() > 0 ? (double) be.energyStored() / be.energyCapacity() : 0;
        MekGui.powerBar(x + BAR_X, y + ROW2, BAR_W, GAUGE_H, ef);

        boolean on = be.manualOn();
        MekGui.button(fontRenderer, x + 8, y + ROW3, BTN_W, BTN_H, tr(on ? "stop" : "start"), MekGui.in(mx, my, x + 8, y + ROW3, BTN_W, BTN_H), true);
        MekGui.iconButton(x + 72, y + ROW3, 20, REDSTONE[be.redstoneMode().ordinal()], MekGui.in(mx, my, x + 72, y + ROW3, 20, 20));
        double load = be.guiFeMax() > 0 ? (double) be.producedPerTick() / be.guiFeMax() : 0;
        fontRenderer.drawString(tr("load"), x + 98, y + ROW3 + 1, MekGui.TEXT);
        MekGui.hBar(x + 98, y + ROW3 + 11, 92, 7, load, 0xFF3CFE9A);

        int thr = dragThrottle >= 0 ? dragThrottle : be.throttle();
        boolean auto = thr < 0;
        MekGui.button(fontRenderer, x + 8, y + ROW4, AUTO_W, 16, tr(auto ? "auto" : "manual"), MekGui.in(mx, my, x + 8, y + ROW4, AUTO_W, 16), true);
        int sx = x + SLIDER_X, sy = y + ROW4 + 2;
        MekGui.hBar(sx, sy, SLIDER_W, SLIDER_H, auto ? be.load() : thr / 100.0, auto ? 0xFF5A6A60 : 0xFFFFB040);
        int pos = auto ? (int) Math.round(be.load() * 100) : thr;
        int kx = sx + 1 + (SLIDER_W - 8) * pos / 100;
        MekGui.nine(MekGui.BUTTON, kx, sy - 2, 6, 16, 2, 0, (auto ? 0 : 1) * 20, 200, 20, 200, 60);
        String label = (auto ? "AUTO " : "") + pos + " %";
        fontRenderer.drawStringWithShadow(label, sx + SLIDER_W / 2f - fontRenderer.getStringWidth(label) / 2f, sy + 2, 0xFFFFFF);

        Maintenance m = be.maintenance();
        double oil = m.oil();
        fontRenderer.drawString(tr("oil", fmt0(oil * 100)), x + 8, y + ROW5, MekGui.TEXT);
        MekGui.hBar(x + 8, y + ROW5 + 10, OIL_W, 7, oil, oil < Maintenance.WARN_OIL ? 0xFFFF5050 : 0xFFD8A020);
        MekGui.slot(x + SERVICE_X, y + ROW5);
        Maintenance.Part part = m.broken();
        ItemStack ghost = new ItemStack(part != null ? part.item() : ModItems.ENGINE_OIL);
        RenderHelper.enableGUIStandardItemLighting();
        itemRender.renderItemAndEffectIntoGUI(ghost, x + SERVICE_X + 1, y + ROW5 + 1);
        RenderHelper.disableStandardItemLighting();
        GlStateManager.disableDepth();
        Gui.drawRect(x + SERVICE_X + 1, y + ROW5 + 1, x + SERVICE_X + 17, y + ROW5 + 17, part != null ? 0x60FF2020 : 0x908B8B8B);
        GlStateManager.enableDepth();
        String st = part != null ? tr("broken") : oil < Maintenance.WARN_OIL ? tr("oil_low") : tr("service_ok");
        int col = part != null ? 0xC02020 : oil < Maintenance.WARN_OIL ? 0xB07000 : 0x2E7D32;
        fontRenderer.drawString(st, x + SERVICE_X + 22, y + ROW5 + 5, col);
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mx, int my) {
        fontRenderer.drawString(I18n.format("machine.mekanismdieselgenerators." + be().type().id()), 8, 6, MekGui.TEXT);
        fontRenderer.drawString(I18n.format("container.inventory"), 8, ContainerGenset.PANEL_HEIGHT + 3, MekGui.TEXT);
    }

    private List<String[]> readings(TileGensetController be) {
        List<String[]> l = new ArrayList<>();
        TileGensetController.EngineState st = be.engineState();
        String state = I18n.format("status.mekanismdieselgenerators.state." + st.name().toLowerCase(Locale.ROOT));
        boolean running = st == TileGensetController.EngineState.IDLE || st == TileGensetController.EngineState.RUNNING;
        MachineType type = be.type();
        String notch = running ? " · " + type.notches().get(Math.min(be.notch(), type.notches().size() - 1)) : "";
        Maintenance.Part broken = be.maintenance().broken();
        if (broken != null) l.add(new String[]{tr("broken_line", I18n.format(broken.item().getTranslationKey() + ".name")).toUpperCase(Locale.ROOT), "bad"});
        else l.add(new String[]{state.toUpperCase(Locale.ROOT) + notch, be.overheated() ? "bad" : "ok"});
        l.add(new String[]{tr("speed", fmt0(be.rpm())), "ok"});
        l.add(new String[]{tr("output", fmt0(be.kw())), "ok"});
        if (running) {
            l.add(new String[]{tr("output_fe", String.valueOf(be.producedPerTick())), "ok"});
        } else {
            int sp = be.starterPercent();
            l.add(new String[]{tr(type.kind == MachineType.Kind.MARINE ? "starter_air" : "starter", String.valueOf(sp)), sp < 34 ? "bad" : sp < 67 ? "warn" : "ok"});
        }
        double rate = be.fuelRate();
        l.add(new String[]{tr("consumption", String.format(Locale.ROOT, "%.2f", rate), fmt0(rate * 72)), "ok"});
        double t = Double.isNaN(be.temperature()) ? 20 : be.temperature();
        if (type.isTurbine()) l.add(new String[]{tr("egt", fmt0(t)), "ok"});
        else l.add(new String[]{tr("water", String.format(Locale.ROOT, "%.1f", t)), t >= 100 ? "bad" : t >= 90 ? "warn" : "ok"});
        l.add(new String[]{tr("exhaust", fmt0(be.exhaustEfficiency() * 100), tr(be.exhaustPolluting() ? "fumes" : "clean")), be.exhaustPolluting() ? "warn" : "ok"});
        return l;
    }

    private List<String> tooltip(int mx, int my) {
        List<String> tip = new ArrayList<>();
        TileGensetController be = be();
        MachineType type = be.type();
        if (type == null) return tip;
        int x = guiLeft, y = guiTop;
        if (MekGui.in(mx, my, x + 8, y + ROW2, GAUGE_W, GAUGE_H)) tankTip(tip, "fuel", be.fuelTank());
        else if (MekGui.in(mx, my, x + 28, y + ROW2, GAUGE_W, GAUGE_H)) tankTip(tip, "cold", be.coldTank());
        else if (MekGui.in(mx, my, x + 48, y + ROW2, GAUGE_W, GAUGE_H)) tankTip(tip, "hot", be.hotTank());
        else if (MekGui.in(mx, my, x + BAR_X, y + ROW2, BAR_W, GAUGE_H)) tip.add(tr("energy", be.energyStored(), be.energyCapacity()));
        else if (MekGui.in(mx, my, x + SLIDER_X, y + ROW4, SLIDER_W, 16) || MekGui.in(mx, my, x + 8, y + ROW4, AUTO_W, 16)) {
            tip.add(tr("throttle"));
            tip.add(tr("throttle_help"));
        } else if (MekGui.in(mx, my, x + 72, y + ROW3, 20, 20)) {
            tip.add(tr("redstone_mode", tr("redstone." + be.redstoneMode().name().toLowerCase(Locale.ROOT))));
            tip.add(tr(be.powered() ? "signal_on" : "signal_off"));
        } else if (MekGui.in(mx, my, x + 8, y + ROW5, OIL_W, 18)) {
            tip.add(tr("oil_tip"));
            tip.add(tr("oil_help"));
        } else if (MekGui.in(mx, my, x + SERVICE_X, y + ROW5, 18, 18)) {
            Maintenance.Part part = be.maintenance().broken();
            if (part != null) {
                tip.add(tr("broken_tip", I18n.format(part.item().getTranslationKey() + ".name")));
                tip.add(tr("repair_help"));
            } else {
                tip.add(tr("service_tip"));
                tip.add(tr("oil_help"));
            }
        } else if (MekGui.in(mx, my, x + 10, y + DIAL_Y, DIAL, DIAL)) tip.add(tr("dial_rpm", type.notchRpm[0], type.notchRpm[type.notchRpm.length - 1]));
        else if (MekGui.in(mx, my, x + 71, y + DIAL_Y, DIAL, DIAL)) tip.add(tr("dial_power", type.ratedKw, be.guiFeMax()));
        else if (MekGui.in(mx, my, x + 132, y + DIAL_Y, DIAL, DIAL)) tip.add(tr(type.isTurbine() ? "dial_egt" : "dial_temp"));
        return tip;
    }

    private static void tankTip(List<String> tip, String key, FluidTank tank) {
        FluidStack s = tank.getFluid();
        tip.add(I18n.format(K + "tank." + key));
        tip.add(s == null || s.amount <= 0 ? I18n.format(K + "empty") : I18n.format(K + "amount", s.getLocalizedName(), s.amount, tank.getCapacity()));
    }

    private int throttleAt(int mx) {
        double f = (mx - (guiLeft + SLIDER_X + 1)) / (double) (SLIDER_W - 8);
        return (int) Math.round(Math.max(0, Math.min(1, f)) * 100);
    }

    private void send(int id) { mc.playerController.sendEnchantPacket(inventorySlots.windowId, id); }

    @Override
    protected void mouseClicked(int mx, int my, int button) throws IOException {
        int x = guiLeft, y = guiTop, id = -1;
        if (MekGui.in(mx, my, x + SLIDER_X, y + ROW4, SLIDER_W, 16)) {
            dragThrottle = throttleAt(mx);
            return;
        }
        if (MekGui.in(mx, my, x + 8, y + ROW4, AUTO_W, 16)) id = ContainerGenset.BUTTON_AUTO;
        else if (MekGui.in(mx, my, x + 8, y + ROW3, BTN_W, BTN_H)) id = ContainerGenset.BUTTON_POWER;
        else if (MekGui.in(mx, my, x + 72, y + ROW3, 20, 20)) id = ContainerGenset.BUTTON_REDSTONE;
        if (id >= 0) {
            send(id);
            mc.getSoundHandler().playSound(PositionedSoundRecord.getMasterRecord(SoundEvents.UI_BUTTON_CLICK, 1f));
            return;
        }
        super.mouseClicked(mx, my, button);
    }

    @Override
    protected void mouseClickMove(int mx, int my, int button, long time) {
        if (dragThrottle >= 0) dragThrottle = throttleAt(mx);
        else super.mouseClickMove(mx, my, button, time);
    }

    @Override
    protected void mouseReleased(int mx, int my, int state) {
        if (dragThrottle >= 0) {
            send(ContainerGenset.THROTTLE_BASE + dragThrottle);
            dragThrottle = -1;
            return;
        }
        super.mouseReleased(mx, my, state);
    }
}
