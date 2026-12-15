package com.example.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

public class ActiveModulesHUD extends Module {

    private int x = 130;
    private int y = 40;

    private static final int WIDTH = 148;
    private static final int HEADER_H = 22;
    private static final int ROW_H = 16;

    private static final int CARD_BG      = 0xCC13111A;
    private static final int CARD_BORDER  = 0x22FFFFFF;
    private static final int HEADER_SEP   = 0x18FFFFFF;
    private static final int TEXT_WHITE   = 0xFFFFFFFF;
    private static final int TEXT_HEADER  = 0xFFD0D4E2;
    private static final int ICON_CYAN    = 0xFF38BDF8;
    private static final int BADGE_BG     = 0xFF1F1C2C;
    private static final int BADGE_TEXT   = 0xFFB8C0D8;

    private int lastHeight = HEADER_H;

    private final List<Module> active = new ArrayList<>();
    private long lastMask = -1;
    private int badgeW = -1;

    public ActiveModulesHUD() {
        super("ActiveModulesHUD");
        setEnabled(true);
    }

    private void refreshActive() {
        long mask = ModuleManager.MODULES.size();
        int i = 0;
        for (Module m : ModuleManager.MODULES) {
            if (m != this && m.isEnabled()) mask |= 1L << (i + 8);
            i++;
        }
        if (mask == lastMask) return;
        lastMask = mask;
        active.clear();
        for (Module m : ModuleManager.MODULES) {
            if (m != this && m.isEnabled()) active.add(m);
        }
        lastHeight = HEADER_H + Math.max(1, active.size()) * ROW_H + 6;
    }

    @Override
    public void onRenderHud(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gui.hud.isHidden()) return;

        refreshActive();
        if (badgeW < 0) badgeW = FontHelper.textWidth(mc.font, "On") + 8;

        drawBorderedRoundedRect(g, x, y, WIDTH, lastHeight, 7, CARD_BG, CARD_BORDER);

        FontHelper.drawText(g, mc.font, "Active modules", x + 8, y + 7, TEXT_HEADER, false);
        drawIconShard(g, x + WIDTH - 20, y + 5, ICON_CYAN);
        g.fill(x + 6, y + HEADER_H - 1, x + WIDTH - 6, y + HEADER_H, HEADER_SEP);

        int ry = y + HEADER_H + 4;
        if (active.isEmpty()) {
            FontHelper.drawText(g, mc.font, "None", x + 14, ry + 2, 0xFF6E7488, false);
            return;
        }

        int bx = x + WIDTH - badgeW - 8;
        for (int i = 0, n = active.size(); i < n; i++) {
            Module m = active.get(i);
            g.fill(x + 8, ry + 4, x + 12, ry + 8, ICON_CYAN);
            FontHelper.drawText(g, mc.font, m.getName(), x + 18, ry + 2, TEXT_WHITE, false);

            fillRoundedRect(g, bx, ry, badgeW, 12, 3, BADGE_BG);
            FontHelper.drawCentered(g, mc.font, "On", bx + badgeW / 2.0f, ry + 2, BADGE_TEXT, false);

            ry += ROW_H;
        }
    }

    @Override public int getX() { return x; }
    @Override public int getY() { return y; }
    @Override public void setPosition(int x, int y) { this.x = x; this.y = y; }
    @Override public int getWidth() { return WIDTH; }
    @Override public int getHeight() { return lastHeight; }
}
