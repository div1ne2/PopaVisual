package com.example.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;

public final class HudDragManager {

    private static Module draggingModule = null;
    private static int dragOffsetX = 0;
    private static int dragOffsetY = 0;

    private HudDragManager() {}

    public static boolean isDragging() {
        return draggingModule != null;
    }

    public static boolean onMouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return false;

        for (int i = ModuleManager.MODULES.size() - 1; i >= 0; i--) {
            Module m = ModuleManager.MODULES.get(i);
            if (m.getCategory() != Module.Category.HUD) continue;
            if (!shouldShow(m)) continue;

            if (m.isHovered((int) mouseX, (int) mouseY)) {
                draggingModule = m;
                dragOffsetX = (int) mouseX - m.getX();
                dragOffsetY = (int) mouseY - m.getY();
                return true;
            }
        }
        return false;
    }

    public static boolean onMouseDragged(double mouseX, double mouseY) {
        if (draggingModule == null) return false;

        Minecraft mc = Minecraft.getInstance();
        int screenW = mc.getWindow().getGuiScaledWidth();
        int screenH = mc.getWindow().getGuiScaledHeight();

        int nx = (int) mouseX - dragOffsetX;
        int ny = (int) mouseY - dragOffsetY;

        nx = Math.max(0, Math.min(Math.max(0, screenW - draggingModule.getWidth()), nx));
        ny = Math.max(0, Math.min(Math.max(0, screenH - draggingModule.getHeight()), ny));

        draggingModule.setPosition(nx, ny);
        return true;
    }

    public static boolean onMouseReleased() {
        if (draggingModule != null) {
            draggingModule = null;
            return true;
        }
        return false;
    }

    public static void renderAllHudWidgets(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        DeltaTracker delta = DeltaTracker.ZERO;
        for (Module m : ModuleManager.MODULES) {
            if (m.getCategory() != Module.Category.HUD) continue;
            if (!shouldShow(m)) continue;
            m.onRenderHud(g, delta);
        }
        renderHoverHighlights(g, mouseX, mouseY);
    }

    public static void renderHoverHighlights(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        int accentHover = 0xFF7B4DFF;
        int dimBorder   = 0x22FFFFFF;

        for (Module m : ModuleManager.MODULES) {
            if (m.getCategory() != Module.Category.HUD) continue;
            if (!shouldShow(m)) continue;

            boolean hovered = m.isHovered(mouseX, mouseY) || m == draggingModule;
            int borderColor = hovered ? accentHover : dimBorder;
            int bgColor = hovered ? 0x2213111A : 0x08FFFFFF;

            Module.drawBorderedRoundedRect(g,
                    m.getX() - 2, m.getY() - 2,
                    m.getWidth() + 4, m.getHeight() + 4,
                    7, bgColor, borderColor);
        }
    }

    public static boolean shouldShow(Module m) {
        Minecraft mc = Minecraft.getInstance();
        boolean isEditorScreen = mc.gui.screen() instanceof ClickGuiScreen
                || mc.gui.screen() instanceof ChatScreen;

        // В превью-экранах показываем TargetHUD даже если нет таргета
        if (isEditorScreen && m instanceof TargetHUD) {
            return true;
        }

        return m.isEnabled();
    }
}
