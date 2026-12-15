package com.example.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public class CoordsHUD extends Module {

    private int x = 6;
    private int y = -1;
    private boolean customPos = false;

    private static final int WIDTH = 124;
    private static final int HEIGHT = 38;

    private static final int CARD_BG     = 0xCC13111A;
    private static final int CARD_BORDER = 0x22FFFFFF;
    private static final int TEXT_WHITE  = 0xFFFFFFFF;
    private static final int TEXT_HEADER = 0xFFD0D4E2;
    private static final int ICON_CYAN   = 0xFF38BDF8;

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

        drawBorderedRoundedRect(g, x, y, WIDTH, HEIGHT, 7, CARD_BG, CARD_BORDER);

        drawIconCompass(g, x + 7, y + 5, ICON_CYAN);
        FontHelper.drawText(g, mc.font, "Position", x + 22, y + 7, TEXT_HEADER, false);

        g.fill(x + 6, y + 19, x + WIDTH - 6, y + 20, 0x18FFFFFF);

        int bx = mc.player.getBlockX();
        int by = mc.player.getBlockY();
        int bz = mc.player.getBlockZ();
        if (bx != lastBX || by != lastBY || bz != lastBZ) {
            lastBX = bx;
            lastBY = by;
            lastBZ = bz;
            coords = bx + " / " + by + " / " + bz;
        }
        FontHelper.drawText(g, mc.font, coords, x + 10, y + 24, TEXT_WHITE, false);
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

    @Override public int getWidth() { return WIDTH; }
    @Override public int getHeight() { return HEIGHT; }
}
