package com.example.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.multiplayer.ServerData;

public class WatermarkHUD extends Module {

    private int x = 6;
    private int y = 6;
    private int lastWidth = 260;
    private int lastHeight = 22;

    private static final int CAPSULE_BG     = 0xCC13111A;
    private static final int CAPSULE_BORDER = 0x22FFFFFF;
    private static final int BADGE_PURPLE   = 0xFF7B4DFF;
    private static final int TEXT_WHITE     = 0xFFFFFFFF;
    private static final int TEXT_MUTED     = 0xFF9AA0B4;
    private static final int ICON_CYAN      = 0xFF38BDF8;
    private static final int ICON_YELLOW    = 0xFFFFC857;
    private static final int SEP_COLOR      = 0x18FFFFFF;

    private static final String TPS = "20 tick/s";

    // Кэш
    private long nextSlowRefresh = 0;
    private String nick = "";
    private String server = "";
    private int fpsVal = -1;
    private int pingVal = -1;
    private String fps = "";
    private String pingStr = "";
    private int nickW, serverW, fpsW, pingW, tpsW;
    private int w1 = 100, w2 = 100;

    public WatermarkHUD() {
        super("WatermarkHUD");
        setEnabled(true);
    }

    private void refresh(Minecraft mc) {
        boolean dirty = false;

        long now = System.currentTimeMillis();
        if (now >= nextSlowRefresh) {
            nextSlowRefresh = now + 500;
            String n = mc.getUser().getName();
            String s = getServerLabel(mc);
            int p = getPingValue(mc);
            if (!n.equals(nick)) { nick = n; dirty = true; }
            if (!s.equals(server)) { server = s; dirty = true; }
            if (p != pingVal) { pingVal = p; pingStr = p + " ms"; dirty = true; }
        }

        int f = mc.getFps();
        if (f != fpsVal) {
            fpsVal = f;
            fps = f + " fps";
            dirty = true;
        }

        if (dirty || tpsW == 0) {
            nickW = FontHelper.textWidth(mc.font, nick);
            serverW = FontHelper.textWidth(mc.font, server);
            fpsW = FontHelper.textWidth(mc.font, fps);
            pingW = FontHelper.textWidth(mc.font, pingStr);
            tpsW = FontHelper.textWidth(mc.font, TPS);

            w1 = 26 + nickW + 8
                    + 12 + fpsW + 8
                    + 1 + 8
                    + 12 + pingW + 8;
            w2 = 16 + serverW + 8 + 16 + tpsW + 8;
            lastWidth = w1 + 6 + w2;
            lastHeight = 22;
        }
    }

    @Override
    public void onRenderHud(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gui.hud.isHidden()) return;

        refresh(mc);

        int h = 22;
        int gap = 6;

        drawBorderedRoundedRect(g, x, y, w1, h, 6, CAPSULE_BG, CAPSULE_BORDER);

        int curX = x + 3;
        fillRoundedRect(g, curX, y + 3, 16, 16, 4, BADGE_PURPLE);
        FontHelper.drawCentered(g, mc.font, "P", curX + 8, y + 7, TEXT_WHITE, false);
        curX += 20;

        FontHelper.drawText(g, mc.font, nick, curX, y + 7, TEXT_WHITE, false);
        curX += nickW + 8;

        drawIconBolt(g, curX, y + 5, ICON_YELLOW);
        curX += 12;
        FontHelper.drawText(g, mc.font, fps, curX, y + 7, TEXT_WHITE, false);
        curX += fpsW + 8;

        g.fill(curX, y + 5, curX + 1, y + h - 5, SEP_COLOR);
        curX += 7;

        drawSignalBars(g, curX, y + 6, pingVal, ICON_CYAN);
        curX += 12;
        FontHelper.drawText(g, mc.font, pingStr, curX, y + 7, TEXT_MUTED, false);

        int x2 = x + w1 + gap;
        drawBorderedRoundedRect(g, x2, y, w2, h, 6, CAPSULE_BG, CAPSULE_BORDER);

        int c2 = x2 + 6;
        drawIconPearl(g, c2, y + 5, ICON_CYAN);
        c2 += 16;
        FontHelper.drawText(g, mc.font, server, c2, y + 7, TEXT_WHITE, false);
        c2 += serverW + 8;

        drawIconClock(g, c2, y + 5, ICON_CYAN);
        c2 += 16;
        FontHelper.drawText(g, mc.font, TPS, c2, y + 7, TEXT_MUTED, false);
    }

    private int getPingValue(Minecraft mc) {
        try {
            ClientPacketListener conn = mc.getConnection();
            if (conn != null && mc.player != null) {
                PlayerInfo info = conn.getPlayerInfo(mc.player.getUUID());
                if (info != null) {
                    return Math.max(0, info.getLatency());
                }
            }
        } catch (Exception ignored) {}
        return 0;
    }

    private String getServerLabel(Minecraft mc) {
        if (mc.hasSingleplayerServer()) return "Singleplayer";
        ServerData data = mc.getCurrentServer();
        if (data != null && data.ip != null && !data.ip.isEmpty()) return data.ip;
        return "Multiplayer";
    }

    @Override public int getX() { return x; }
    @Override public int getY() { return y; }
    @Override public void setPosition(int x, int y) { this.x = x; this.y = y; }
    @Override public int getWidth() { return lastWidth; }
    @Override public int getHeight() { return lastHeight; }
}
