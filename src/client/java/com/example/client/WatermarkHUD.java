package com.example.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;

public class WatermarkHUD extends Module {

    private int x = 6;
    private int y = 6;
    private int lastWidth = 220;

    private static final int HEIGHT = 20;
    private static final int PAD = 7;
    private static final int ICON = 12;
    private static final int SEP_SPACE = 13;

    private static final int CARD_BG     = 0xD90F0F14;
    private static final int CARD_BORDER = 0x408B80C0;
    private static final int ACCENT      = 0xFF7B61FF;
    private static final int TEXT_WHITE  = 0xFFFFFFFF;
    private static final int TEXT_MUTED  = 0xFF8B8D9B;
    private static final int SEPARATOR   = 0x28FFFFFF;

    private static final String CLIENT = "PopaVisuals";

    private long nextRefresh = 0;
    private String nick = "";
    private int pingVal = -1;
    private int fpsVal = -1;
    private String ping = "";
    private String fps = "";
    private int clientW, nickW, pingW, fpsW;

    public WatermarkHUD() {
        super("WatermarkHUD");
        setEnabled(true);
    }

    private void refresh(Minecraft mc) {
        boolean dirty = false;
        long now = System.currentTimeMillis();
        if (now >= nextRefresh) {
            nextRefresh = now + 500;
            String n = mc.getUser().getName();
            int p = getPingValue(mc);
            if (!n.equals(nick)) { nick = n; dirty = true; }
            if (p != pingVal) { pingVal = p; ping = p + " ms"; dirty = true; }
        }
        int f = mc.getFps();
        if (f != fpsVal) {
            fpsVal = f;
            fps = f + " FPS";
            dirty = true;
        }
        if (dirty) {
            clientW = FontHelper.textWidth(mc.font, CLIENT);
            nickW = FontHelper.textWidth(mc.font, nick);
            pingW = FontHelper.textWidth(mc.font, ping);
            fpsW = FontHelper.textWidth(mc.font, fps);
            lastWidth = PAD + ICON + 6 + clientW + 5 + nickW
                    + SEP_SPACE + pingW + SEP_SPACE + fpsW + PAD + 1;
        }
    }

    @Override
    public void onRenderHud(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gui.hud.isHidden()) return;

        refresh(mc);

        SmoothIconRenderer.borderedRoundedRect(g, x, y, lastWidth, HEIGHT, 8, CARD_BG, CARD_BORDER);

        int ty = y + 6;
        int cx = x + PAD;
        SmoothIconRenderer.icon(g, SmoothIconRenderer.Icon.PULSE_LOGO, cx, y + 4, ICON, ACCENT);
        cx += ICON + 6;
        FontHelper.drawText(g, mc.font, CLIENT, cx, ty, TEXT_WHITE, false);
        cx += clientW + 5;
        FontHelper.drawText(g, mc.font, nick, cx, ty, TEXT_MUTED, false);
        cx += nickW;
        cx = separator(g, cx);
        FontHelper.drawText(g, mc.font, ping, cx, ty, TEXT_WHITE, false);
        cx += pingW;
        cx = separator(g, cx);
        FontHelper.drawText(g, mc.font, fps, cx, ty, TEXT_WHITE, false);
    }

    private int separator(GuiGraphicsExtractor g, int cx) {
        g.fill(cx + 6, y + 5, cx + 7, y + HEIGHT - 5, SEPARATOR);
        return cx + SEP_SPACE;
    }

    private int getPingValue(Minecraft mc) {
        try {
            ClientPacketListener conn = mc.getConnection();
            if (conn != null && mc.player != null) {
                PlayerInfo info = conn.getPlayerInfo(mc.player.getUUID());
                if (info != null) return Math.max(0, info.getLatency());
            }
        } catch (Exception ignored) {}
        return 0;
    }

    @Override public int getX() { return x; }
    @Override public int getY() { return y; }
    @Override public void setPosition(int x, int y) { this.x = x; this.y = y; }
    @Override public int getWidth() { return lastWidth; }
    @Override public int getHeight() { return HEIGHT; }
}
