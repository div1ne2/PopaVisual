package com.example.client;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import org.lwjgl.glfw.GLFW;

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

    private static Module draggingElement = null;
    private static double offsetX = 0;
    private static double offsetY = 0;
    private static boolean moved = false;
    private static boolean wasLeftDown = false;

    private HudDragManager() {}

    public static boolean isDragging() {
        return draggingElement != null;
    }

    // ---------- Вызывается при открытии чата ----------

    public static void onChatOpened() {
        onMouseReleased();
        wasLeftDown = true; // нужен новый клик, а не зажатая с прошлого экрана кнопка
    }

    // ---------- Прямой опрос мыши (ChatScreen) ----------

    private static void pollChat(Minecraft mc) {
        var window = mc.getWindow();
        boolean leftDown = GLFW.glfwGetMouseButton(window.handle(), GLFW.GLFW_MOUSE_BUTTON_LEFT) == GLFW.GLFW_PRESS;

        double mouseX = mc.mouseHandler.xpos() * window.getGuiScaledWidth() / (double) window.getScreenWidth();
        double mouseY = mc.mouseHandler.ypos() * window.getGuiScaledHeight() / (double) window.getScreenHeight();

        if (leftDown && !wasLeftDown && draggingElement == null) {
            onMouseClicked(mouseX, mouseY, 0);
        } else if (leftDown && draggingElement != null) {
            onMouseDragged(mouseX, mouseY);
        } else if (!leftDown && draggingElement != null) {
            onMouseReleased();
        }
        wasLeftDown = leftDown;
    }

    // ---------- Ядро ----------

    public static boolean isOverHud(double mouseX, double mouseY) {
        for (int i = ModuleManager.MODULES.size() - 1; i >= 0; i--) {
            Module m = ModuleManager.MODULES.get(i);
            if (m.getCategory() != Module.Category.HUD) continue;
            if (!shouldShow(m)) continue;
            if (contains(m, mouseX, mouseY)) return true;
        }
        return false;
    }

    public static boolean onMouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return false;
        if (draggingElement != null) onMouseReleased();

        for (int i = ModuleManager.MODULES.size() - 1; i >= 0; i--) {
            Module m = ModuleManager.MODULES.get(i);
            if (m.getCategory() != Module.Category.HUD) continue;
            if (!shouldShow(m)) continue;

            if (contains(m, mouseX, mouseY)) {
                draggingElement = m;
                offsetX = mouseX - m.getX();
                offsetY = mouseY - m.getY();
                moved = false;
                return true;
            }
        }
        return false;
    }

    public static boolean onMouseDragged(double mouseX, double mouseY) {
        if (draggingElement == null) return false;

        Minecraft mc = Minecraft.getInstance();
        int screenW = mc.getWindow().getGuiScaledWidth();
        int screenH = mc.getWindow().getGuiScaledHeight();

        int nx = (int) Math.round(mouseX - offsetX);
        int ny = (int) Math.round(mouseY - offsetY);

        nx = Math.max(0, Math.min(Math.max(0, screenW - draggingElement.getWidth()), nx));
        ny = Math.max(0, Math.min(Math.max(0, screenH - draggingElement.getHeight()), ny));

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
        return mx >= m.getX() - PAD && mx <= m.getX() + m.getWidth() + PAD
                && my >= m.getY() - PAD && my <= m.getY() + m.getHeight() + PAD;
    }

    // ---------- Рендер ----------

    public static void renderAllHudWidgets(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        if (mc.gui.screen() instanceof ChatScreen) {
            pollChat(mc);
        } else if (draggingElement != null) {
            onMouseDragged(mouseX, mouseY);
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

            boolean hovered = m == draggingElement
                    || (draggingElement == null && contains(m, mouseX, mouseY));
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
            p.setProperty(m.getName() + ".x", Integer.toString(m.getX()));
            p.setProperty(m.getName() + ".y", Integer.toString(m.getY()));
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
            if (xs == null || ys == null) continue;
            try {
                m.setPosition(Integer.parseInt(xs), Integer.parseInt(ys));
            } catch (NumberFormatException ignored) {
            }
        }
    }
}
