package com.example.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

public class HotkeysHUD extends Module {

    private int x = 130;
    private int y = 170;

    private static final int WIDTH = 148;
    private static final int HEADER_H = 22;
    private static final int ROW_H = 16;

    private static final int CARD_BG      = 0xCC13111A;
    private static final int CARD_BORDER  = 0x22FFFFFF;
    private static final int HEADER_SEP   = 0x18FFFFFF;
    private static final int TEXT_WHITE   = 0xFFFFFFFF;
    private static final int TEXT_HEADER  = 0xFFD0D4E2;
    private static final int ICON_CYAN    = 0xFF38BDF8;
    private static final int KEY_BG       = 0xFF1F1C2C;
    private static final int KEY_TEXT     = 0xFFB8C0D8;

    private int lastHeight = HEADER_H;

    public HotkeysHUD() {
        super("HotkeysHUD");
        setEnabled(true);
    }

    private record BindEntry(String label, String key) {}

    private List<BindEntry> getBindEntries() {
        List<BindEntry> list = new ArrayList<>();
        list.add(new BindEntry("ClickGUI", "RSHIFT"));

        for (Module m : ModuleManager.MODULES) {
            if (m == this) continue;
            if (m.getKeyBind() != null && !m.getKeyBind().isEmpty()) {
                list.add(new BindEntry(m.getName(), m.getKeyBind()));
            }
        }
        return list;
    }

    @Override
    public void onRenderHud(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gui.hud.isHidden()) return;

        List<BindEntry> entries = getBindEntries();
        int rows = Math.max(1, entries.size());
        int totalH = HEADER_H + rows * ROW_H + 6;
        this.lastHeight = totalH;

        drawBorderedRoundedRect(g, x, y, WIDTH, totalH, 7, CARD_BG, CARD_BORDER);

        // Заголовок
        FontHelper.drawText(g, mc.font, "Hotkeys", x + 8, y + 7, TEXT_HEADER, false);
        drawIconTag(g, x + WIDTH - 20, y + 5, ICON_CYAN);
        g.fill(x + 6, y + HEADER_H - 1, x + WIDTH - 6, y + HEADER_H, HEADER_SEP);

        int ry = y + HEADER_H + 4;
        for (BindEntry e : entries) {
            g.fill(x + 8, ry + 4, x + 12, ry + 8, ICON_CYAN);
            FontHelper.drawText(g, mc.font, e.label(), x + 18, ry + 2, TEXT_WHITE, false);

            String key = e.key();
            int kw = Math.max(14, FontHelper.textWidth(mc.font, key) + 8);
            int kx = x + WIDTH - kw - 8;
            fillRoundedRect(g, kx, ry, kw, 12, 3, KEY_BG);
            FontHelper.drawCentered(g, mc.font, key, kx + kw / 2.0f, ry + 2, KEY_TEXT, false);

            ry += ROW_H;
        }
    }

    @Override public int getX() { return x; }
    @Override public int getY() { return y; }
    @Override public void setPosition(int x, int y) { this.x = x; this.y = y; }
    @Override public int getWidth() { return WIDTH; }
    @Override public int getHeight() { return lastHeight; }
}
