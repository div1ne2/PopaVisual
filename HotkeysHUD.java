package com.example.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

/** Keybinds: назначенные клавиши с индикатором активности. */
public class HotkeysHUD extends Module {

    private static final int MIN_WIDTH = 130;
    private static final int HEADER_H = 20;
    private static final int ROW_H = 15;

    private final BooleanSetting hideInactive = add(new BooleanSetting("Hide Inactive", false));
    private final BooleanSetting showUnbound = add(new BooleanSetting("Show Unbound", false));

    private record Entry(String label, String key, int keyW, boolean active) {}

    private final List<Entry> entries = new ArrayList<>();
    private int x = 6;
    private int y = 40;
    private int lastWidth = MIN_WIDTH;
    private int lastHeight = HEADER_H;
    private long nextRefresh;

    public HotkeysHUD() {
        super("HotkeysHUD");
        setEnabled(true);
    }

    private void rebuild(Minecraft mc) {
        entries.clear();
        lastWidth = MIN_WIDTH;
        add(mc, "ClickGUI", "RSHIFT", mc.gui.screen() instanceof ClickGuiScreen, false);
        for (Module m : ModuleManager.MODULES) {
            if (m.getCategory() == Category.HUD) continue;
            boolean bound = false;
            String kb = m.getKeyBind();
            if (kb != null && !kb.isEmpty()) {
                add(mc, m.getName(), kb, m.isEnabled(), hideInactive.get());
                bound = true;
            }
            for (Setting s : m.getSettings()) {
                if (s instanceof BindSetting bind && !"NONE".equals(bind.label())) {
                    add(mc, m.getName(), bind.label(), m.isEnabled(), hideInactive.get());
                    bound = true;
                }
            }
            if (!bound && showUnbound.get()) add(mc, m.getName(), "-", m.isEnabled(), hideInactive.get());
        }
        lastHeight = HEADER_H + entries.size() * ROW_H + 4;
    }

    private void add(Minecraft mc, String label, String key, boolean active, boolean onlyActive) {
        if (onlyActive && !active) return;
        int keyW = Math.max(16, mc.font.width(key) + 8);
        entries.add(new Entry(label, key, keyW, active));
        lastWidth = Math.max(lastWidth, mc.font.width(label) + keyW + 34);
    }

    @Override
    public void onRenderHud(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gui.hud.isHidden()) return;

        long now = System.currentTimeMillis();
        if (now >= nextRefresh) {
            nextRefresh = now + 200;
            rebuild(mc);
        }

        int accent = ClickGuiScreen.themeColor();
        GlowRender.drawGlassPanel(g, x, y, lastWidth, lastHeight);
        SmoothIconRenderer.icon(g, SmoothIconRenderer.Icon.DOCK_SLIDERS, x + 8, y + 5, 10, accent);
        FontHelper.drawText(g, mc.font, "Keybinds", x + 23, y + 6, GlowRender.textMain(), false);
        g.fill(x + 8, y + HEADER_H - 1, x + lastWidth - 8, y + HEADER_H, 0x28FFFFFF);

        int ry = y + HEADER_H + 2;
        for (Entry e : entries) {
            SmoothIconRenderer.circle(g, x + 9, ry + 4, 5,
                    e.active() ? accent : GlowRender.fade(GlowRender.textMuted(), 0.4f));
            FontHelper.drawText(g, mc.font, e.label(), x + 19, ry + 3,
                    e.active() ? GlowRender.textMain() : GlowRender.textMuted(), false);
            int kx = x + lastWidth - e.keyW() - 6;
            SmoothIconRenderer.roundedRect(g, kx, ry, e.keyW(), 13, 4, 0x40000000);
            FontHelper.drawCentered(g, mc.font, e.key(), kx + e.keyW() / 2.0f, ry + 3, 0xFFE4E5EE, false);
            ry += ROW_H;
        }
    }

    @Override public int getX() { return x; }
    @Override public int getY() { return y; }
    @Override public void setPosition(int x, int y) { this.x = x; this.y = y; }
    @Override public int getWidth() { return lastWidth; }
    @Override public int getHeight() { return lastHeight; }
}
