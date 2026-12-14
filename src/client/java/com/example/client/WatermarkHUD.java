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

    public WatermarkHUD() {
        super("WatermarkHUD");
        setEnabled(true);
    }

    @Override
    public void onRenderHud(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gui.hud.isHidden()) return;

        String nick = mc.getUser().getName();
        String fps = mc.getFps() + " fps";
        int pingVal = getPingValue(mc);
        String pingStr = pingVal + " ms";
        String server = getServerLabel(mc);
        String tps = "20 tick/s";

        // Расчёт ширины первой капсулы (Инфо об игроке, FPS, Ping)
        int w1 = 26; // Бейдж 'P'
        w1 += FontHelper.textWidth(mc.font, nick) + 8;
        w1 += 12 + FontHelper.textWidth(mc.font, fps) + 8;
        w1 += 1 + 8; // Сепаратор
        w1 += 12 + FontHelper.textWidth(mc.font, pingStr) + 8;

        // Расчёт ширины второй капсулы (Сервер, TPS)
        int w2 = 16 + FontHelper.textWidth(mc.font, server) + 8
                + 16 + FontHelper.textWidth(mc.font, tps) + 8;
        int h = 22;
        int gap = 6;

        this.lastWidth = w1 + gap + w2;
        this.lastHeight = h;

        // Первая капсула
        drawBorderedRoundedRect(g, x, y, w1, h, 6, CAPSULE_BG, CAPSULE_BORDER);

        int curX = x + 3;
        // Бейдж 'P' с неоновым акцентом
        fillRoundedRect(g, curX, y + 3, 16, 16, 4, BADGE_PURPLE);
        FontHelper.drawCentered(g, mc.font, "P", curX + 8, y + 7, TEXT_WHITE, false);
        curX += 20;

        // Никнейм
        FontHelper.drawText(g, mc.font, nick, curX, y + 7, TEXT_WHITE, false);
        curX += FontHelper.textWidth(mc.font, nick) + 8;

        // Иконка молнии + FPS
        drawIconBolt(g, curX, y + 5, ICON_YELLOW);
        curX += 12;
        FontHelper.drawText(g, mc.font, fps, curX, y + 7, TEXT_WHITE, false);
        curX += FontHelper.textWidth(mc.font, fps) + 8;

        // Разделитель
        g.fill(curX, y + 5, curX + 1, y + h - 5, SEP_COLOR);
        curX += 7;

        // Столбики сигнала + Ping
        drawSignalBars(g, curX, y + 6, pingVal, ICON_CYAN);
        curX += 12;
        FontHelper.drawText(g, mc.font, pingStr, curX, y + 7, TEXT_MUTED, false);

        // Вторая капсула (Сервер и TPS)
        int x2 = x + w1 + gap;
        drawBorderedRoundedRect(g, x2, y, w2, h, 6, CAPSULE_BG, CAPSULE_BORDER);

        int c2 = x2 + 6;
        drawIconPearl(g, c2, y + 5, ICON_CYAN);
        c2 += 16;
        FontHelper.drawText(g, mc.font, server, c2, y + 7, TEXT_WHITE, false);
        c2 += FontHelper.textWidth(mc.font, server) + 8;

        drawIconClock(g, c2, y + 5, ICON_CYAN);
        c2 += 16;
        FontHelper.drawText(g, mc.font, tps, c2, y + 7, TEXT_MUTED, false);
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
