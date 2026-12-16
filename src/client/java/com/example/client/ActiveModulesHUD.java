package com.example.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

public class ActiveModulesHUD extends Module {

    private int x = 130;
    private int y = 40;

    private static final int MIN_WIDTH = 148;
    private static final int HEADER_H = 22;
    private static final int ROW_H = 14;

    private static final int CARD_BG     = 0xD90F0F14;
    private static final int CARD_BORDER = 0x408B80C0;
    private static final int ACCENT      = 0xFF7B61FF;
    private static final int SEPARATOR   = 0x20FFFFFF;
    private static final int TEXT_WHITE  = 0xFFFFFFFF;
    private static final int TEXT_MUTED  = 0xFF8B8D9B;

    private int lastWidth = MIN_WIDTH;
    private int lastHeight = HEADER_H;

    private final List<Module> active = new ArrayList<>();
    private long lastMask = -1;
    private int statusW = 0;

    public ActiveModulesHUD() {
        super("ActiveModulesHUD");
        setEnabled(true);
    }

    private void refreshActive(Minecraft mc) {
        long mask = ModuleManager.MODULES.size();
        int i = 0;
        for (Module m : ModuleManager.MODULES) {
            if (m != this && m.isEnabled()) mask |= 1L << (i + 8);
            i++;
        }
        if (mask == lastMask) return;
        lastMask = mask;
        statusW = FontHelper.textWidth(mc.font, "on");
        lastWidth = MIN_WIDTH;
        active.clear();
        for (Module m : ModuleManager.MODULES) {
            if (m != this && m.isEnabled()) {
                active.add(m);
                lastWidth = Math.max(lastWidth, FontHelper.textWidth(mc.font, m.getName()) + statusW + 38);
            }
        }
        lastHeight = HEADER_H + Math.max(1, active.size()) * ROW_H + 6;
    }

    @Override
    public void onRenderHud(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gui.hud.isHidden()) return;

        refreshActive(mc);

        SmoothIconRenderer.borderedRoundedRect(g, x, y, lastWidth, lastHeight, 8, CARD_BG, CARD_BORDER);

        SmoothIconRenderer.icon(g, SmoothIconRenderer.Icon.DOCK_LAYOUT, x + 8, y + 6, 10, ACCENT);
        FontHelper.drawText(g, mc.font, "Active modules", x + 23, y + 7, TEXT_WHITE, false);
        g.fill(x + 8, y + HEADER_H - 1, x + lastWidth - 8, y + HEADER_H, SEPARATOR);

        int ry = y + HEADER_H + 3;
        if (active.isEmpty()) {
            FontHelper.drawText(g, mc.font, "None", x + 9, ry + 3, TEXT_MUTED, false);
            return;
        }

        for (int i = 0, n = active.size(); i < n; i++) {
            SmoothIconRenderer.circle(g, x + 10, ry + 4, 4, ACCENT);
            FontHelper.drawText(g, mc.font, active.get(i).getName(), x + 19, ry + 3, TEXT_WHITE, false);
            FontHelper.drawText(g, mc.font, "on", x + lastWidth - statusW - 9, ry + 3, TEXT_MUTED, false);
            ry += ROW_H;
        }
    }

    @Override public int getX() { return x; }
    @Override public int getY() { return y; }
    @Override public void setPosition(int x, int y) { this.x = x; this.y = y; }
    @Override public int getWidth() { return lastWidth; }
    @Override public int getHeight() { return lastHeight; }
}
