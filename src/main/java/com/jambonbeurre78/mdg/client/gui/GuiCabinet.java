package com.jambonbeurre78.mdg.client.gui;

import com.jambonbeurre78.mdg.menu.ContainerViewer;
import com.jambonbeurre78.mdg.power.PowerCabinetTile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.resources.I18n;
import net.minecraft.init.SoundEvents;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Switchgear cabinet screen (upstream CabinetScreen, compact): per feeder lamp, flow vs rating, open/close, reset, rating, exit face.
 *  Modified for the 1.12.2 port; based on Mekanism Diesel Generators by JambonBeurre78 (Apache-2.0). */
public class GuiCabinet extends GuiContainer {
    private static final int W = 300, ROW_Y = 34, ROW_H = 26;
    private static final int[] STATE_COLOR = {0xFF8B8B8B, 0xFF3C7A4E, 0xFF3CFE6A, 0xFFFFA020, 0xFFFF4040};
    private static final String[] FACES = {"upper_left", "upper_right", "top", "upper_back", "lower_left", "lower_right", "bottom", "lower_back"};
    private final PowerCabinetTile be;

    public GuiCabinet(ContainerViewer c) {
        super(c);
        this.be = (PowerCabinetTile) c.be;
        this.xSize = W;
        this.ySize = ROW_Y + 4 * ROW_H + 22;
    }

    private static String tr(String key, Object... a) { return I18n.format("gui.mekanismdieselgenerators.cabinet." + key, a); }

    private static String fmt(double fe) { return fe >= 1e6 ? String.format(Locale.ROOT, "%.2fM", fe / 1e6) : fe >= 1e4 ? String.format(Locale.ROOT, "%.1fk", fe / 1e3) : String.valueOf(Math.round(fe)); }

    private int rows() { return be.count(); }

    /** button x positions in a row: open, reset, rating -, rating +, face */
    private static final int[] BX = {150, 184, 218, 232, 246}, BW = {32, 32, 13, 13, 13};

    private List<int[]> buttons() {
        List<int[]> out = new ArrayList<>();
        for (int n = 0; n < rows(); n++) {
            int ry = guiTop + ROW_Y + n * ROW_H;
            int[] ids = {10 + n, 20 + n, 40 + n, 50 + n, 60 + n};
            for (int b = 0; b < (be.isFeeder() ? 5 : 4); b++) out.add(new int[]{guiLeft + BX[b], ry + 2, BW[b], ids[b]});
        }
        if (be.isFeeder()) {
            out.add(new int[]{guiLeft + W - 52, guiTop + 16, 13, 30});
            out.add(new int[]{guiLeft + W - 21, guiTop + 16, 13, 31});
        }
        return out;
    }

    private String label(int id) {
        int n = id % 10;
        switch (id / 10) {
            case 1: return be.isFeeder() ? be.feederState(n) == PowerCabinetTile.OPEN ? tr("close") : tr("open") : be.closed() ? tr("open") : tr("close");
            case 2: return tr("reset");
            case 3: return id == 30 ? "-" : "+";
            case 4: return "-";
            case 5: return "+";
            default: return "F";
        }
    }

    @Override
    protected void drawGuiContainerBackgroundLayer(float partial, int mx, int my) {
        GlStateManager.color(1, 1, 1, 1);
        int x = guiLeft, y = guiTop;
        MekGui.panel(x, y, xSize, ySize);
        if (be.isFeeder()) {
            String c = String.valueOf(be.count());
            fontRenderer.drawString(tr("count"), x + W - 58 - fontRenderer.getStringWidth(tr("count")), y + 18, MekGui.TEXT);
            fontRenderer.drawString(c, x + W - 30 - fontRenderer.getStringWidth(c) / 2, y + 18, 0x202020);
        }
        double in, out = 0;
        for (int n = 0; n < rows(); n++) {
            int ry = y + ROW_Y + n * ROW_H, st = be.feederState(n);
            double flow = be.flow(n);
            out += flow;
            Gui.drawRect(x + 8, ry + 2, x + 18, ry + 12, 0xFF202020);
            Gui.drawRect(x + 9, ry + 3, x + 17, ry + 11, STATE_COLOR[st]);
            String name = be.name(n).isEmpty() ? be.isFeeder() ? tr("feeder", n + 1) : tr("bus") : be.name(n);
            fontRenderer.drawString(name, x + 22, ry + 3, MekGui.TEXT);
            String s = I18n.format("status.mekanismdieselgenerators." + (be.isFeeder() ? "feeder." + PowerCabinetTile.STATE_KEYS[st]
                    : "switch." + (st == PowerCabinetTile.TRIPPED ? "tripped" : be.closed() ? "closed" : "open")));
            small(s, x + 26 + fontRenderer.getStringWidth(name), ry + 5, STATE_COLOR[st] == 0xFF3CFE6A ? 0x2E7D32 : STATE_COLOR[st] & 0xFFFFFF);
            int rated = be.ratedOf(n);
            MekGui.hBar(x + 22, ry + 14, 124, 6, Math.min(1, flow / Math.max(1, rated)), STATE_COLOR[st]);
            small(tr("flow", fmt(flow), fmt(rated)) + "  " + tr("trips", be.trips(n)), x + 150, ry + 16, 0x505050);
            if (be.isFeeder()) small("\u2192 " + tr("face." + FACES[be.faceCode(n)]), x + 150, ry + 21, 0x505050);
        }
        for (int[] b : buttons()) MekGui.button(fontRenderer, b[0], b[1], b[2], 12, label(b[3]), MekGui.in(mx, my, b[0], b[1], b[2], 12), true);
        in = be.isFeeder() ? out : be.flow(0);
        fontRenderer.drawString(tr("total", fmt(in), fmt(out)), x + 8, y + ySize - 14, MekGui.TEXT);
    }

    private void small(String t, int x, int y, int color) {
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, 0);
        GlStateManager.scale(0.6f, 0.6f, 1);
        fontRenderer.drawString(t, 0, 0, color);
        GlStateManager.popMatrix();
    }

    @Override
    protected void drawGuiContainerForegroundLayer(int mx, int my) {
        fontRenderer.drawString(I18n.format(be.getBlockType().getTranslationKey() + ".name"), 8, 6, MekGui.TEXT);
    }

    @Override
    public void drawScreen(int mx, int my, float partial) {
        drawDefaultBackground();
        super.drawScreen(mx, my, partial);
        for (int[] b : buttons()) {
            if (!MekGui.in(mx, my, b[0], b[1], b[2], 12)) continue;
            int n = b[3] % 10;
            String tip = b[3] / 10 == 4 || b[3] / 10 == 5 ? tr("rated_tip") : b[3] / 10 == 6 ? tr("faces_title") + ": " + tr("face." + FACES[be.faceCode(n)]) : null;
            if (tip != null) drawHoveringText(fontRenderer.listFormattedStringToWidth(tip, 200), mx, my);
        }
    }

    @Override
    protected void mouseClicked(int mx, int my, int button) throws IOException {
        for (int[] b : buttons()) {
            if (MekGui.in(mx, my, b[0], b[1], b[2], 12)) {
                mc.playerController.sendEnchantPacket(inventorySlots.windowId, b[3]);
                Minecraft.getMinecraft().getSoundHandler().playSound(PositionedSoundRecord.getMasterRecord(SoundEvents.UI_BUTTON_CLICK, 1f));
                return;
            }
        }
        super.mouseClicked(mx, my, button);
    }
}
