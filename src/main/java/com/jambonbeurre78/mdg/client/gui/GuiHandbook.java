package com.jambonbeurre78.mdg.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.RenderHelper;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import org.lwjgl.input.Mouse;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Engine Room Handbook screen (1.12 stand-in for the GuideME book of the original): left = page list (navigation
 * titles / positions / parents from the pages' front matter), right = the page, scroll wheel to scroll, click a line
 * with a link to follow it. Pages = the original markdown (assets/mekanismdieselgenerators/guide), rendered as text,
 * images, and item icons for RecipeFor / ItemIcon / ItemLink; 3D GameScenes are left out.
 */
public class GuiHandbook extends GuiScreen {
    private static final String ROOT = "/assets/mekanismdieselgenerators/guide/";
    private static final String[] FILES = {"index", "getting_started", "ports", "plumbing", "control_panel", "fuel", "fuel_production",
            "maintenance", "engines/index", "engines/diesel", "engines/petrol", "engines/turboshaft", "engines/gas_turbine", "engines/marine",
            "engines/tdi", "cooling", "cooling_tower", "exhaust", "machines", "create/index", "create/coupling", "create/motors",
            "create/small", "create/train", "automation", "credits"};
    private static List<Page> pages;
    private static int lastPage;

    static final class Page {
        String file, title = "", parent;
        double position = 999;
        final List<Line> lines = new ArrayList<>();
    }

    static final class Line {
        String text = "", link, raw = "";
        ResourceLocation image;
        int iw, ih, indent;
        boolean para;
        ItemStack item = ItemStack.EMPTY;
    }

    private int navScroll;
    private int page, scroll, left, top, w, h, navW = 110, contentH;
    private final List<int[]> navRects = new ArrayList<>();
    private final List<Object[]> linkRects = new ArrayList<>();

    public static void open() {
        if (pages == null) pages = load();
        GuiHandbook g = new GuiHandbook();
        g.page = Math.min(lastPage, pages.size() - 1);
        Minecraft.getMinecraft().displayGuiScreen(g);
    }

    // ---------------------------------------------------------------- loading
    private static List<Page> load() {
        List<Page> out = new ArrayList<>();
        for (String f : FILES) {
            InputStream in = GuiHandbook.class.getResourceAsStream(ROOT + f + ".md");
            if (in == null) continue;
            List<String> raw = new ArrayList<>();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                for (String l; (l = r.readLine()) != null; ) raw.add(l);
            } catch (Exception e) {
                continue;
            }
            Page p = new Page();
            p.file = f;
            parse(p, raw);
            out.add(p);
        }
        return out;
    }

    private static final Pattern TAG_ID = Pattern.compile("<(RecipeFor|ItemIcon|ItemLink)\\s+id=\"([a-z0-9_:]+)\"\\s*/>");
    private static final Pattern IMG = Pattern.compile("!\\[([^]]*)]\\(([^)]+)\\)");
    private static final Pattern LINK = Pattern.compile("\\[([^]]+)]\\(([^)]+)\\)");

    private static void parse(Page p, List<String> raw) {
        int i = 0;
        String dir = p.file.contains("/") ? p.file.substring(0, p.file.lastIndexOf('/') + 1) : "";
        if (!raw.isEmpty() && raw.get(0).trim().equals("---")) {
            for (i = 1; i < raw.size() && !raw.get(i).trim().equals("---"); i++) {
                String l = raw.get(i).trim();
                if (l.startsWith("title:")) p.title = l.substring(6).trim();
                else if (l.startsWith("position:")) try { p.position = Double.parseDouble(l.substring(9).trim()); } catch (NumberFormatException ignored) { }
                else if (l.startsWith("parent:")) p.parent = l.substring(7).trim().replace(".md", "");
            }
            i++;
        }
        boolean scene = false;
        for (; i < raw.size(); i++) {
            String l = raw.get(i);
            String t = l.trim();
            if (t.startsWith("<GameScene")) { scene = true; continue; }
            if (scene) { if (t.startsWith("</GameScene")) scene = false; continue; }
            if (t.matches("</?(Row|ItemGrid)>|<SubPages\\s*/>") || t.matches("\\|?[-| :]+\\|?") && t.contains("---")) continue;
            Matcher img = IMG.matcher(t);
            if (img.matches()) {
                Line ln = new Line();
                String name = img.group(2).replaceFirst("^.*/", "").replace(".png", "");
                ln.image = new ResourceLocation("mekanismdieselgenerators", "textures/guide/" + name + ".png");
                try (InputStream in = GuiHandbook.class.getResourceAsStream("/assets/mekanismdieselgenerators/textures/guide/" + name + ".png")) {
                    BufferedImage b = in == null ? null : ImageIO.read(in);
                    if (b == null) continue;
                    ln.iw = b.getWidth();
                    ln.ih = b.getHeight();
                } catch (Exception e) {
                    continue;
                }
                ln.text = img.group(1);
                p.lines.add(ln);
                continue;
            }
            Matcher tag = TAG_ID.matcher(t);
            if (tag.matches() && !tag.group(1).equals("ItemLink")) { // a lone icon / recipe = item row
                Line ln = new Line();
                ln.item = stack(tag.group(2));
                ln.text = (tag.group(1).equals("RecipeFor") ? "\u00a78Recipe (JEI): \u00a7r" : "") + (ln.item.isEmpty() ? tag.group(2) : ln.item.getDisplayName());
                p.lines.add(ln);
                continue;
            }
            Line ln = new Line();
            String s = l;
            if (t.startsWith("#")) {
                int lvl = t.indexOf(' ');
                s = (lvl <= 1 ? "\u00a76\u00a7l" : "\u00a76") + t.substring(Math.max(lvl, 0) + 1);
                if (t.startsWith("# ") && p.title.isEmpty()) p.title = t.substring(2);
                p.lines.add(new Line()); // gap
            } else if (t.startsWith("* ") || t.startsWith("- ") || t.matches("\\d+\\. .*")) {
                ln.indent = 8;
                s = (t.matches("\\d+\\. .*") ? t.substring(0, t.indexOf('.') + 1) + " " + t.substring(t.indexOf('.') + 2) : "\u2022 " + t.substring(2));
            } else if (t.startsWith("|")) {
                String[] cells = t.substring(1, t.endsWith("|") ? t.length() - 1 : t.length()).split("\\|");
                StringBuilder b = new StringBuilder();
                for (int c = 0; c < cells.length; c++) b.append(c == 0 ? "" : "\u00a78 | \u00a7r").append(cells[c].trim());
                s = b.toString();
            } else s = t;
            boolean plain = !t.isEmpty() && !t.startsWith("#") && !t.startsWith("|") && !t.startsWith("* ") && !t.startsWith("- ") && !t.matches("\\d+\\. .*");
            Line prev = p.lines.isEmpty() ? null : p.lines.get(p.lines.size() - 1);
            if (plain && prev != null && prev.para) { // markdown soft wrap: same paragraph
                ln = prev;
                p.lines.remove(p.lines.size() - 1);
                s = ln.raw + " " + s;
            }
            ln.para = plain;
            ln.raw = s;
            Matcher lk = LINK.matcher(s);
            if (lk.find()) ln.link = resolve(dir, lk.group(2));
            s = LINK.matcher(s).replaceAll("\u00a79$1\u00a7r");
            Matcher tg = TAG_ID.matcher(s);
            StringBuffer sb = new StringBuffer();
            while (tg.find()) {
                ItemStack st = stack(tg.group(2));
                tg.appendReplacement(sb, Matcher.quoteReplacement("\u00a7e" + (st.isEmpty() ? tg.group(2) : st.getDisplayName()) + "\u00a7r"));
            }
            tg.appendTail(sb);
            s = sb.toString().replaceAll("\\*\\*([^*]+)\\*\\*", "\u00a7l$1\u00a7r").replaceAll("`([^`]+)`", "\u00a77$1\u00a7r").replaceAll("<[^>]+>", "");
            ln.text = s;
            p.lines.add(ln);
        }
        if (p.title.isEmpty()) p.title = p.file;
    }

    private static String resolve(String dir, String target) {
        String t = target.replace(".md", "");
        if (t.startsWith("http")) return null;
        Deque<String> parts = new ArrayDeque<>(Arrays.asList((dir + t).split("/")));
        List<String> out = new ArrayList<>();
        for (String s : parts) {
            if (s.equals("..")) { if (!out.isEmpty()) out.remove(out.size() - 1); }
            else if (!s.isEmpty() && !s.equals(".")) out.add(s);
        }
        return String.join("/", out);
    }

    private static ItemStack stack(String id) {
        Item it = Item.getByNameOrId(id.contains(":") ? id : "mekanismdieselgenerators:" + id);
        return it == null ? ItemStack.EMPTY : new ItemStack(it);
    }

    // ---------------------------------------------------------------- screen
    @Override
    public void initGui() {
        w = Math.min(this.width - 20, 420);
        h = Math.min(this.height - 20, 260);
        left = (this.width - w) / 2;
        top = (this.height - h) / 2;
    }

    @Override
    public boolean doesGuiPauseGame() { return false; }

    @Override
    public void drawScreen(int mx, int my, float pt) {
        drawDefaultBackground();
        FontRenderer fr = this.fontRenderer;
        // frame: dark steel book like the original's GuideME panel
        drawRect(left - 2, top - 2, left + w + 2, top + h + 2, 0xFF1B1D22);
        drawRect(left, top, left + navW, top + h, 0xFF2A2D34);
        drawRect(left + navW + 1, top, left + w, top + h, 0xFFE9E4D6);
        drawRect(left + navW, top, left + navW + 1, top + h, 0xFFF39C12);
        // navigation
        navRects.clear();
        int y = top + 6;
        fr.drawString("\u00a76\u00a7lEngine Room", left + 6, y, 0xFFFFFF);
        y += 14;
        for (int i = navScroll; i < pages.size() && y < top + h - 8; i++) {
            Page p = pages.get(i);
            int ind = p.file.contains("/") && !p.file.endsWith("index") ? 8 : 0;
            String label = fr.trimStringToWidth(p.title, navW - 10 - ind);
            boolean sel = i == page, hover = mx >= left && mx < left + navW && my >= y - 1 && my < y + 9;
            if (sel) drawRect(left + 2, y - 2, left + navW - 2, y + 9, 0xFF464B55);
            fr.drawString(label, left + 6 + ind, y, sel ? 0xFFF39C12 : hover ? 0xFFFFFFFF : 0xFFC8CCD4);
            navRects.add(new int[]{i, y - 1, y + 9});
            y += 11;
        }
        // content
        Page p = pages.get(page);
        int cx = left + navW + 8, cw = w - navW - 16, cy = top + 6 - scroll;
        linkRects.clear();
        GlStateManager.enableBlend();
        scissor(left + navW + 1, top + 1, w - navW - 2, h - 2);
        for (Line ln : p.lines) {
            if (ln.image != null) {
                int iw = Math.min(cw, ln.iw), ih = ln.ih * iw / Math.max(1, ln.iw);
                if (cy + ih > top && cy < top + h) {
                    mc.getTextureManager().bindTexture(ln.image);
                    GlStateManager.color(1, 1, 1, 1);
                    drawModalRectWithCustomSizedTexture(cx, cy, 0, 0, iw, ih, iw, ih);
                }
                cy += ih + 2;
                if (!ln.text.isEmpty()) {
                    fr.drawString("\u00a7o" + fr.trimStringToWidth(ln.text, cw), cx, cy, 0xFF6B6B6B);
                    cy += 12;
                }
                continue;
            }
            if (!ln.item.isEmpty()) {
                RenderHelper.enableGUIStandardItemLighting();
                itemRender.renderItemAndEffectIntoGUI(ln.item, cx, cy);
                RenderHelper.disableStandardItemLighting();
                fr.drawString(ln.text, cx + 20, cy + 4, 0xFF2B2B2B);
                cy += 18;
                continue;
            }
            List<String> wrapped = ln.text.isEmpty() ? Collections.singletonList("") : fr.listFormattedStringToWidth(ln.text, cw - ln.indent);
            int start = cy;
            for (String s : wrapped) {
                fr.drawString(s, cx + ln.indent, cy, 0xFF2B2B2B);
                cy += 10;
            }
            if (ln.link != null) linkRects.add(new Object[]{ln.link, start, cy});
            cy += ln.text.isEmpty() ? 0 : 2;
        }
        org.lwjgl.opengl.GL11.glDisable(org.lwjgl.opengl.GL11.GL_SCISSOR_TEST);
        contentH = cy + scroll - (top + 6);
        if (contentH > h - 12) { // scroll bar
            int bar = Math.max(12, (h - 4) * (h - 12) / contentH), pos = (h - 4 - bar) * scroll / Math.max(1, contentH - (h - 12));
            drawRect(left + w - 4, top + 2 + pos, left + w - 2, top + 2 + pos + bar, 0xFFF39C12);
        }
        super.drawScreen(mx, my, pt);
    }

    private void scissor(int x, int y, int sw, int sh) {
        int f = new net.minecraft.client.gui.ScaledResolution(mc).getScaleFactor();
        org.lwjgl.opengl.GL11.glEnable(org.lwjgl.opengl.GL11.GL_SCISSOR_TEST);
        org.lwjgl.opengl.GL11.glScissor(x * f, mc.displayHeight - (y + sh) * f, sw * f, sh * f);
    }

    @Override
    public void handleMouseInput() throws java.io.IOException {
        super.handleMouseInput();
        int d = Mouse.getEventDWheel();
        int mx = Mouse.getEventX() * this.width / mc.displayWidth;
        if (d != 0 && mx < left + navW) navScroll = Math.max(0, Math.min(Math.max(0, pages.size() - (h - 28) / 11), navScroll - Integer.signum(d) * 2));
        else if (d != 0) scroll = Math.max(0, Math.min(Math.max(0, contentH - (h - 12)), scroll - Integer.signum(d) * 20));
    }

    @Override
    protected void mouseClicked(int mx, int my, int button) throws java.io.IOException {
        super.mouseClicked(mx, my, button);
        if (mx >= left && mx < left + navW)
            for (int[] r : navRects) if (my >= r[1] && my < r[2]) { go(r[0]); return; }
        if (mx > left + navW && mx < left + w)
            for (Object[] r : linkRects)
                if (my >= (Integer) r[1] && my < (Integer) r[2])
                    for (int i = 0; i < pages.size(); i++) if (pages.get(i).file.equals(r[0])) { go(i); return; }
    }

    private void go(int i) {
        page = lastPage = i;
        scroll = 0;
        mc.getSoundHandler().playSound(net.minecraft.client.audio.PositionedSoundRecord.getMasterRecord(net.minecraft.init.SoundEvents.UI_BUTTON_CLICK, 1F));
    }
}
