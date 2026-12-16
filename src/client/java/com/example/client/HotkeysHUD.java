package com.example.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

public class HotkeysHUD extends Module {

    private int x = 130;
    private int y = 170;

    private static final int MIN_WIDTH = 148;
    private static final int HEADER_H = 22;
    private static final int ROW_H = 16;

    private static final int CARD_BG     = 0xD90F0F14;
    private static final int CARD_BORDER = 0x408B80C0;
    private static final int ACCENT      = 0xFF7B61FF;
    private static final int SEPARATOR   = 0x20FFFFFF;
    private static final int KEY_BG      = 0xFF1B1A24;
    private static final int KEY_TEXT    = 0xFFB9BBC9;
    private static final int TEXT_WHITE  = 0xFFFFFFFF;

    private int lastWidth = MIN_WIDTH;
    private int lastHeight = HEADER_H;

    private record BindEntry(String label, String key, int keyW) {}

    private final List<BindEntry> entries = new ArrayList<>();
    private int frameCounter = 0;
    private boolean built = false;

    public HotkeysHUD() {
        super("HotkeysHUD");
        setEnabled(true);
    }

    private void rebuild(Minecraft mc) {
        entries.clear();
        lastWidth = MIN_WIDTH;
        add(mc, "ClickGUI", "RSHIFT");
        for (Module m : ModuleManager.MODULES) {
            if (m == this) continue;
            String kb = m.getKeyBind();
            if (kb != null && !kb.isEmpty()) add(mc, m.getName(), kb);
        }
        lastHeight = HEADER_H + entries.size() * ROW_H + 6;
        built = true;
    }

    private void add(Minecraft mc, String label, String key) {
        int keyW = Math.max(16, FontHelper.textWidth(mc.font, key) + 10);
        entries.add(new BindEntry(label, key, keyW));
        lastWidth = Math.max(lastWidth, FontHelper.textWidth(mc.font, label) + keyW + 30);
    }

    @Override
    public void onRenderHud(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gui.hud.isHidden()) return;

        if (!built || ++frameCounter >= 30) {
            frameCounter = 0;
            rebuild(mc);
        }

        SmoothIconRenderer.borderedRoundedRect(g, x, y, lastWidth, lastHeight, 8, CARD_BG, CARD_BORDER);

        SmoothIconRenderer.icon(g, SmoothIconRenderer.Icon.DOCK_SLIDERS, x + 8, y + 6, 10, ACCENT);
        FontHelper.drawText(g, mc.font, "Hotkeys", x + 23, y + 7, TEXT_WHITE, false);
        g.fill(x + 8, y + HEADER_H - 1, x + lastWidth - 8, y + HEADER_H, SEPARATOR);

        int ry = y + HEADER_H + 3;
        for (int i = 0, n = entries.size(); i < n; i++) {
            BindEntry e = entries.get(i);
            FontHelper.drawText(g, mc.font, e.label(), x + 9, ry + 3, TEXT_WHITE, false);

            int kx = x + lastWidth - e.keyW() - 7;
            SmoothIconRenderer.roundedRect(g, kx, ry, e.keyW(), 13, 4, KEY_BG);
            FontHelper.drawCentered(g, mc.font, e.key(), kx + e.keyW() / 2.0f, ry + 3, KEY_TEXT, false);

            ry += ROW_H;
        }
    }

    @Override public int getX() { return x; }
    @Override public int getY() { return y; }
    @Override public void setPosition(int x, int y) { this.x = x; this.y = y; }
    @Override public int getWidth() { return lastWidth; }
    @Override public int getHeight() { return lastHeight; }
}
