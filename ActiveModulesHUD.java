package com.example.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** ArrayList: стеклянная плашка на каждый включённый модуль. */
public class ActiveModulesHUD extends Module {

    private static final int ROW_H = 14;
    private static final int STEP = ROW_H + 2;
    private static final int PAD = 7;

    private final ModeSetting sort = add(new ModeSetting("Sort Mode", "Length", "Alphabetical"));
    private final BooleanSetting suffixes = add(new BooleanSetting("Show Suffixes", true));
    private final BooleanSetting glowBar = add(new BooleanSetting("Glow Bar", true));

    private record Row(Module module, String name, String suffix, int width) {}

    private final Map<Module, Float> anims = new IdentityHashMap<>();
    private final List<Row> rows = new ArrayList<>();

    private int x = -1;
    private int y = 6;
    private int lastWidth = 90;
    private int lastHeight = ROW_H;
    private long lastNano = System.nanoTime();

    public ActiveModulesHUD() {
        super("ActiveModulesHUD");
        setEnabled(true);
    }

    private String suffix(Module m) {
        if (!suffixes.get()) return "";
        for (Setting s : m.getSettings()) {
            if (s instanceof ModeSetting mode && mode.isVisible()) return " [" + mode.get() + "]";
        }
        return "";
    }

    private void rebuild(Minecraft mc) {
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - lastNano) / 1_000_000_000.0f);
        lastNano = now;
        float k = 1.0f - (float) Math.exp(-14.0f * dt);

        rows.clear();
        int widest = 90;
        for (Module m : ModuleManager.MODULES) {
            if (m.getCategory() == Category.HUD) continue;
            float goal = m.isEnabled() ? 1.0f : 0.0f;
            float v = anims.getOrDefault(m, 0.0f);
            v += (goal - v) * k;
            if (Math.abs(goal - v) < 0.01f) v = goal;
            anims.put(m, v);
            if (v <= 0.0f) continue;
            String suffix = suffix(m);
            int w = mc.font.width(m.getName() + suffix) + PAD * 2 + 3;
            rows.add(new Row(m, m.getName(), suffix, w));
            widest = Math.max(widest, w);
        }
        rows.sort(sort.is("Length")
                ? Comparator.comparingInt(Row::width).reversed().thenComparing(Row::name)
                : Comparator.comparing(Row::name, String.CASE_INSENSITIVE_ORDER));

        // у правой половины экрана держим на месте правый край
        int screenW = mc.getWindow().getGuiScaledWidth();
        float scale = HudDragManager.getScale(this);
        if (x < 0) x = screenW - Math.round(widest * scale) - 4;
        else if (widest != lastWidth && x + lastWidth * scale / 2 > screenW / 2.0f) {
            x = Math.max(0, x + Math.round((lastWidth - widest) * scale));
        }
        lastWidth = widest;
    }

    @Override
    public void onRenderHud(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gui.hud.isHidden()) return;
        rebuild(mc);

        boolean right = x + lastWidth * HudDragManager.getScale(this) / 2 > mc.getWindow().getGuiScaledWidth() / 2.0f;
        boolean editor = mc.gui.screen() instanceof ClickGuiScreen || mc.gui.screen() instanceof ChatScreen;

        if (rows.isEmpty()) {
            lastHeight = ROW_H;
            if (editor) {
                GlowRender.drawGlassPanel(g, x, y, lastWidth, ROW_H);
                FontHelper.drawCentered(g, mc.font, "ArrayList", x + lastWidth / 2.0f, y + 3,
                        GlowRender.textMuted(), false);
            }
            return;
        }

        float ry = y;
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            float a = anims.get(row.module());
            int slide = Math.round((1.0f - a) * (row.width() + 8)) * (right ? 1 : -1);
            int rx = (right ? x + lastWidth - row.width() : x) + slide;
            int top = Math.round(ry);

            GlowRender.drawGlassPanel(g, rx, top, row.width(), ROW_H, Math.min(InterfaceModule.radius(), 6), a);
            if (glowBar.get()) {
                int bar = ClickGuiScreen.mix(ClickGuiScreen.themeColor(), ClickGuiScreen.themeColor2(),
                        i / (float) Math.max(1, rows.size() - 1));
                int bx = right ? rx + row.width() - 3 : rx + 1;
                SmoothIconRenderer.pill(g, bx - 1, top + 1, 4, ROW_H - 2, GlowRender.fade(bar, a * 0.25f));
                g.fill(bx, top + 3, bx + 2, top + ROW_H - 3, GlowRender.fade(bar, a));
            }
            int tx = rx + PAD + (right ? 0 : 3);
            if (a > 0.1f) {
                FontHelper.drawText(g, mc.font, row.name(), tx, top + 3, GlowRender.fade(GlowRender.textMain(), a), false);
                FontHelper.drawText(g, mc.font, row.suffix(), tx + mc.font.width(row.name()), top + 3,
                        GlowRender.fade(GlowRender.textMuted(), a), false);
            }
            ry += STEP * a;
        }
        lastHeight = Math.max(ROW_H, Math.round(ry - y) - 2);
    }

    @Override public int getX() { return Math.max(0, x); }
    @Override public int getY() { return y; }
    @Override public void setPosition(int x, int y) { this.x = x; this.y = y; }
    @Override public int getWidth() { return lastWidth; }
    @Override public int getHeight() { return lastHeight; }
}
