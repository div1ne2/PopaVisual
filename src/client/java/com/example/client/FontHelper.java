package com.example.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class FontHelper {

    public static final float SCALE = 1.0f;

    private FontHelper() {}

    public static void drawText(GuiGraphicsExtractor g, Font font, String text, float x, float y, int color, boolean shadow) {
        if (text == null || text.isEmpty()) return;
        g.text(font, text, (int) Math.round(x), (int) Math.round(y), color, shadow);
    }

    public static void drawText(GuiGraphicsExtractor g, Font font, String text, float x, float y, int color, boolean shadow, float scale) {
        drawText(g, font, text, x, y, color, shadow);
    }

    public static void drawCentered(GuiGraphicsExtractor g, Font font, String text, float centerX, float y, int color, boolean shadow) {
        if (text == null || text.isEmpty()) return;
        int w = font.width(text);
        g.text(font, text, (int) Math.round(centerX - w / 2.0f), (int) Math.round(y), color, shadow);
    }

    public static int textWidth(Font font, String text) {
        if (text == null || text.isEmpty()) return 0;
        return font.width(text);
    }
}
