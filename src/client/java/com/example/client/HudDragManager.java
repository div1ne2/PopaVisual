package com.example.client;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

public final class HudDragManager {

    private static final int PAD = 2;
    private static final Path CONFIG_FILE =
            FabricLoader.getInstance().getConfigDir().resolve("popavisuals_hud.properties");

    private static Module draggingModule = null;
    private static double grabOffsetX = 0;
    private static double grabOffsetY = 0;
    private static boolean moved = false;

    private HudDragManager() {}

    public static boolean isDragging() {
        return draggingModule != null;
    }

    // ---------- Ввод ----------

    public static boolean onMouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return false;

        for (int i = ModuleManager.MODULES.size() - 1; i >= 0; i--) {
            Module m = ModuleManager.MODULES.get(i);
            if (m.getCategory() != Module.Category.HUD) continue;
            if (!shouldShow(m)) continue;

            if (contains(m, mouseX, mouseY)) {
                draggingModule = m;
                grabOffsetX = mouseX - m.getX();
                grabOffsetY = mouseY - m.getY();
                moved = false;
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

        int nx = (int) Math.round(mouseX - grabOffsetX);
        int ny = (int) Math.round(mouseY - grabOffsetY);

        nx = Math.max(0, Math.min(Math.max(0, screenW - draggingModule.getWidth()), nx));
        ny = Math.max(0, Math.min(Math.max(0, screenH - draggingModule.getHeight()), ny));

        if (nx != draggingModule.getX() || ny != draggingModule.getY()) {
            draggingModule.setPosition(nx, ny);
            moved = true;
        }
        return true;
    }

    public static boolean onMouseReleased() {
        if (draggingModule == null) return false;
        draggingModule = null;
        if (moved) {
            save();
            moved = false;
        }
        return true;
    }

    private static boolean contains(Module m, double mx, double my) {
        return mx >= m.getX() - PAD && mx <= m.getX() + m.getWidth() + PAD
                && my >= m.getY() - PAD && my <= m.getY() + m.getHeight() + PAD;
    }

    // ---------- Рендер ----------

    public static void renderAllHudWidgets(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        // Подстраховка: если событие отпускания не пришло
        if (draggingModule != null) {
            if (mc.mouseHandler.isLeftPressed()) {
                onMouseDragged(mouseX, mouseY);
            } else {
                onMouseReleased();
            }
        }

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
        int dimBorder   = 0x55FFFFFF;

        for (Module m : ModuleManager.MODULES) {
            if (m.getCategory() != Module.Category.HUD) continue;
            if (!shouldShow(m)) continue;

            boolean hovered = m == draggingModule
                    || (draggingModule == null && contains(m, mouseX, mouseY));
            int borderColor = hovered ? accentHover : dimBorder;
            int bgColor = hovered ? 0x2213111A : 0x08FFFFFF;

            Module.drawBorderedRoundedRect(g,
                    m.getX() - PAD, m.getY() - PAD,
                    m.getWidth() + PAD * 2, m.getHeight() + PAD * 2,
                    7, bgColor, borderColor);
        }
    }

    public static boolean shouldShow(Module m) {
        Minecraft mc = Minecraft.getInstance();
        boolean isEditorScreen = mc.gui.screen() instanceof ClickGuiScreen
                || mc.gui.screen() instanceof ChatScreen;

        if (isEditorScreen && m instanceof TargetHUD) {
            return true;
        }
        return m.isEnabled();
    }

    // ---------- Сохранение позиций ----------

    public static void save() {
        Properties p = new Properties();
        for (Module m : ModuleManager.MODULES) {
            if (m.getCategory() != Module.Category.HUD) continue;
            String key = m.getClass().getSimpleName();
            p.setProperty(key + ".x", Integer.toString(m.getX()));
            p.setProperty(key + ".y", Integer.toString(m.getY()));
        }
        try (OutputStream out = Files.newOutputStream(CONFIG_FILE)) {
            p.store(out, "PopaVisuals HUD positions");
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public static void load() {
        if (!Files.exists(CONFIG_FILE)) return;
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(CONFIG_FILE)) {
            p.load(in);
        } catch (IOException e) {
            e.printStackTrace();
            return;
        }
        for (Module m : ModuleManager.MODULES) {
            if (m.getCategory() != Module.Category.HUD) continue;
            String key = m.getClass().getSimpleName();
            String xs = p.getProperty(key + ".x");
            String ys = p.getProperty(key + ".y");
            if (xs == null || ys == null) continue;
            try {
                m.setPosition(Integer.parseInt(xs), Integer.parseInt(ys));
            } catch (NumberFormatException ignored) {
            }
        }
    }
}
