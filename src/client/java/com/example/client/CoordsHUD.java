package com.example.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public class CoordsHUD extends Module {

    private int x = 6;
    private int y = -1;
    private boolean customPos = false;
    private int lastWidth = MIN_WIDTH;

    private static final int MIN_WIDTH = 112;
    private static final int HEIGHT = 32;
    private static final int TEXT_X = 31;

    private static final int CARD_BG     = 0xD90F0F14;
    private static final int CARD_BORDER = 0x408B80C0;
    private static final int ICON_CORE   = 0xFF0F0F14;
    private static final int ACCENT      = 0xFF7B61FF;
    private static final int TEXT_WHITE  = 0xFFFFFFFF;
    private static final int TEXT_MUTED  = 0xFF8B8D9B;

    private int lastBX = Integer.MIN_VALUE;
    private int lastBY = Integer.MIN_VALUE;
    private int lastBZ = Integer.MIN_VALUE;
    private String coords = "";

    public CoordsHUD() {
        super("CoordsHUD");
        setEnabled(true);
    }

    @Override
    public void onRenderHud(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gui.hud.isHidden()) return;

        if (!customPos) {
            this.x = 6;
            this.y = mc.getWindow().getGuiScaledHeight() - HEIGHT - 12;
        }

        int bx = mc.player.getBlockX();
        int by = mc.player.getBlockY();
        int bz = mc.player.getBlockZ();
        if (bx != lastBX || by != lastBY || bz != lastBZ) {
            lastBX = bx;
            lastBY = by;
            lastBZ = bz;
            coords = bx + "  " + by + "  " + bz;
            lastWidth = Math.max(MIN_WIDTH, TEXT_X + FontHelper.textWidth(mc.font, coords) + 10);
        }

        SmoothIconRenderer.borderedRoundedRect(g, x, y, lastWidth, HEIGHT, 8, CARD_BG, CARD_BORDER);

        SmoothIconRenderer.circle(g, x + 9, y + 9, 14, ACCENT);
        SmoothIconRenderer.circle(g, x + 11, y + 11, 10, ICON_CORE);
        SmoothIconRenderer.circle(g, x + 14, y + 14, 4, ACCENT);

        FontHelper.drawText(g, mc.font, "Position", x + TEXT_X, y + 6, TEXT_MUTED, false);
        FontHelper.drawText(g, mc.font, coords, x + TEXT_X, y + 18, TEXT_WHITE, false);
    }

    @Override public int getX() { return x; }

    @Override
    public int getY() {
        if (!customPos) {
            return Minecraft.getInstance().getWindow().getGuiScaledHeight() - HEIGHT - 12;
        }
        return y;
    }

    @Override
    public void setPosition(int x, int y) {
        this.x = x;
        this.y = y;
        this.customPos = true;
    }

    @Override public int getWidth() { return lastWidth; }
    @Override public int getHeight() { return HEIGHT; }
}
