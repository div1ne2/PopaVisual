package com.example.client;

import com.mojang.blaze3d.platform.InputConstants;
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
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;

public final class HudDragManager {

    private static final int PAD = 2;
    private static final float SCALE_MIN = 0.5f;
    private static final float SCALE_MAX = 2.0f;
    private static final float SCALE_STEP = 0.05f;

    private static final Path CONFIG_FILE =
            FabricLoader.getInstance().getConfigDir().resolve("popavisuals_hud.properties");

    private static final Map<Module, Float> SCALES = new HashMap<>();

    private static Module draggingElement = null;
    private static double offsetX = 0;
    private static double offsetY = 0;
    private static boolean moved = false;

    private HudDragManager() {}

    public static boolean isDragging() {
        return draggingElement != null;
    }

    public static void onChatOpened() {
        onMouseReleased();
    }

    // ---------- Scale ----------

    public static float getScale(Module m) {
        Float s = SCALES.get(m);
        return s == null ? 1.0f : s;
    }

    public static void setScale(Module m, float s) {
        s = Math.round(Math.max(SCALE_MIN, Math.min(SCALE_MAX, s)) / SCALE_STEP) * SCALE_STEP;
        s = Math.max(SCALE_MIN, Math.min(SCALE_MAX, s));
        if (Math.abs(s - 1.0f) < 0.001f) SCALES.remove(m);
        else SCALES.put(m, s);
        clampToScreen(m);
    }

    private static int sw(Module m) { return (int) Math.ceil(m.getWidth() * getScale(m)); }
    private static int sh(Module m) { return (int) Math.ceil(m.getHeight() * getScale(m)); }

    private static void clampToScreen(Module m) {
        Minecraft mc = Minecraft.getInstance();
        int screenW = mc.getWindow().getGuiScaledWidth();
        int screenH = mc.getWindow().getGuiScaledHeight();
        int nx = Math.max(0, Math.min(Math.max(0, screenW - sw(m)), m.getX()));
        int ny = Math.max(0, Math.min(Math.max(0, screenH - sh(m)), m.getY()));
        if (nx != m.getX() || ny != m.getY()) m.setPosition(nx, ny);
    }

    public static void renderScaled(GuiGraphicsExtractor g, Module m, DeltaTracker delta) {
        float s = getScale(m);
        if (s == 1.0f) {
            m.onRenderHud(g, delta);
            return;
        }
        var pose = g.pose();
        float px = m.getX();
        float py = m.getY();
        pose.pushMatrix();
        pose.translate(px, py);
        pose.scale(s, s);
        pose.translate(-px, -py);
        m.onRenderHud(g, delta);
        pose.popMatrix();
    }

    // ---------- Ввод ----------

    private static Module hit(double mx, double my) {
        for (int i = ModuleManager.MODULES.size() - 1; i >= 0; i--) {
            Module m = ModuleManager.MODULES.get(i);
            if (m.getCategory() != Module.Category.HUD) continue;
            if (!shouldShow(m)) continue;
            if (contains(m, mx, my)) return m;
        }
        return null;
    }

    public static boolean isOverHud(double mouseX, double mouseY) {
        return hit(mouseX, mouseY) != null;
    }

    public static boolean onMouseClicked(double mouseX, double mouseY, int button) {
        if (button == InputConstants.MOUSE_BUTTON_MIDDLE) {
            Module m = hit(mouseX, mouseY);
            if (m == null) return false;
            setScale(m, 1.0f);
            save();
            return true;
        }
        if (button != InputConstants.MOUSE_BUTTON_LEFT) return false;
        if (draggingElement != null) onMouseReleased();

        Module m = hit(mouseX, mouseY);
        if (m == null) return false;
        draggingElement = m;
        offsetX = mouseX - m.getX();
        offsetY = mouseY - m.getY();
        moved = false;
        return true;
    }

    public static boolean onMouseScrolled(double mouseX, double mouseY, double vertical) {
        if (vertical == 0) return false;
        Module m = hit(mouseX, mouseY);
        if (m == null) return false;
        setScale(m, getScale(m) + (vertical > 0 ? SCALE_STEP : -SCALE_STEP));
        save();
        return true;
    }

    public static boolean onMouseDragged(double mouseX, double mouseY) {
        if (draggingElement == null) return false;

        Minecraft mc = Minecraft.getInstance();
        int screenW = mc.getWindow().getGuiScaledWidth();
        int screenH = mc.getWindow().getGuiScaledHeight();

        int nx = (int) Math.round(mouseX - offsetX);
        int ny = (int) Math.round(mouseY - offsetY);

        nx = Math.max(0, Math.min(Math.max(0, screenW - sw(draggingElement)), nx));
        ny = Math.max(0, Math.min(Math.max(0, screenH - sh(draggingElement)), ny));

        if (nx != draggingElement.getX() || ny != draggingElement.getY()) {
            draggingElement.setPosition(nx, ny);
            moved = true;
        }
        return true;
    }

    public static boolean onMouseReleased() {
        if (draggingElement == null) return false;
        draggingElement = null;
        if (moved) {
            save();
            moved = false;
        }
        return true;
    }

    public static void cancel() {
        onMouseReleased();
    }

    private static boolean contains(Module m, double mx, double my) {
        return mx >= m.getX() - PAD && mx <= m.getX() + sw(m) + PAD
                && my >= m.getY() - PAD && my <= m.getY() + sh(m) + PAD;
    }

    // ---------- Рендер ----------

    public static void renderAllHudWidgets(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        if (draggingElement != null) {
            onMouseDragged(mouseX, mouseY);
        }

        DeltaTracker delta = DeltaTracker.ZERO;
        for (Module m : ModuleManager.MODULES) {
            if (m.getCategory() != Module.Category.HUD) continue;
            if (!shouldShow(m)) continue;
            renderScaled(g, m, delta);
        }
        renderHoverHighlights(g, mouseX, mouseY);
    }

    public static void renderHoverHighlights(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        int accentHover = 0xFF7B4DFF;
        int dimBorder   = 0x55FFFFFF;

        Module top = draggingElement == null ? hit(mouseX, mouseY) : null;

        for (Module m : ModuleManager.MODULES) {
            if (m.getCategory() != Module.Category.HUD) continue;
            if (!shouldShow(m)) continue;

            boolean hovered = m == draggingElement || m == top;
            int borderColor = hovered ? accentHover : dimBorder;
            int bgColor = hovered ? 0x2213111A : 0x08FFFFFF;

            Module.drawBorderedRoundedRect(g,
                    m.getX() - PAD, m.getY() - PAD,
                    sw(m) + PAD * 2, sh(m) + PAD * 2,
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

    // ---------- Сохранение ----------

    public static void save() {
        Properties p = new Properties();
        for (Module m : ModuleManager.MODULES) {
            if (m.getCategory() != Module.Category.HUD) continue;
            p.setProperty(m.getName() + ".x", Integer.toString(m.getX()));
            p.setProperty(m.getName() + ".y", Integer.toString(m.getY()));
            p.setProperty(m.getName() + ".scale", Float.toString(getScale(m)));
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
            String xs = p.getProperty(m.getName() + ".x");
            String ys = p.getProperty(m.getName() + ".y");
            String ss = p.getProperty(m.getName() + ".scale");
            try {
                if (xs != null && ys != null) {
                    m.setPosition(Integer.parseInt(xs), Integer.parseInt(ys));
                }
                if (ss != null) {
                    float s = Float.parseFloat(ss);
                    s = Math.max(SCALE_MIN, Math.min(SCALE_MAX, s));
                    if (Math.abs(s - 1.0f) >= 0.001f) SCALES.put(m, s);
                }
            } catch (NumberFormatException ignored) {
            }
        }
    }
}
