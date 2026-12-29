package com.example.client;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.util.Locale;

public class DamageIndicators extends Module {

    private static final int MAX = 128;
    private static final FontDescription INTER =
            new FontDescription.Resource(Identifier.fromNamespaceAndPath("popavisuals", "inter"));

    private final ModeSetting style = add(new ModeSetting("Style", "Neon Text", "Pill Badge", "Outline Bold", "Gradient"));
    private final ModeSetting colorMode = add(new ModeSetting("Color Mode", "Theme Sync", "Custom", "By Damage"));
    private final ColorSetting color = add(new ColorSetting("Color", 0xFF5C6C));
    private final ModeSetting critStyle = add(new ModeSetting("Crit Style", "Bolt Icon", "CRIT Text", "Off"));
    private final ColorSetting critColor = add(new ColorSetting("Crit Color", 0xFFC14D));
    private final SliderSetting bigHit = add(new SliderSetting("Big Hit Damage", 2.0f, 20.0f, 8.0f));
    private final BooleanSetting showHeal = add(new BooleanSetting("Heal Support", true));
    private final ColorSetting healColor = add(new ColorSetting("Heal Color", 0x5CE08A));
    private final SliderSetting scale = add(new SliderSetting("Scale", 0.6f, 2.5f, 1.2f));
    private final SliderSetting floatSpeed = add(new SliderSetting("Float Speed", 0.0f, 2.0f, 0.7f));
    private final SliderSetting lifetime = add(new SliderSetting("Lifetime", 0.4f, 3.0f, 1.3f));
    private final SliderSetting spread = add(new SliderSetting("Spread", 0.0f, 1.5f, 0.5f));

    private static final class Number {
        boolean active, crit, heal;
        double x, y, z;
        float vx, vz, age, amount;
        Component text;
        Component[] glyphs;
        int width;
    }

    private final Number[] pool = new Number[MAX];
    private final Component[] glyphCache = new Component[128];
    private final Matrix4f viewProjection = new Matrix4f();
    private final Vector4f point = new Vector4f();
    private Vec3 camera = Vec3.ZERO;
    private boolean hasCamera;
    private int next;
    private long lastNano;

    public DamageIndicators() {
        super("DamageIndicators", Category.VISUALS);
        for (int i = 0; i < MAX; i++) pool[i] = new Number();
        color.visibleWhen(() -> colorMode.is("Custom"));
        healColor.visibleWhen(showHeal::get);
    }

    public void register() {
        LevelRenderEvents.COLLECT_SUBMITS.register(context -> {
            if (!isEnabled()) return;
            var state = context.levelState().cameraRenderState;
            camera = state.pos;
            viewProjection.set(state.projectionMatrix).mul(state.viewRotationMatrix);
            hasCamera = true;
        });
        HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR,
                Identifier.fromNamespaceAndPath("popavisuals", "damage_indicators"),
                (graphics, delta) -> render(graphics));
    }

    public void spawn(LivingEntity e, float amount, boolean crit, boolean heal) {
        if (heal && !showHeal.get()) return;
        Number n = pool[next];
        next = (next + 1) % MAX;
        n.active = true;
        n.heal = heal;
        n.amount = amount;
        n.crit = !heal && !critStyle.is("Off") && (crit || amount >= bigHit.get());
        double angle = Math.random() * Math.PI * 2;
        float radius = spread.get() * (0.4f + (float) Math.random() * 0.6f);
        n.x = e.getX() + Math.cos(angle) * e.getBbWidth() * 0.4;
        n.y = e.getY() + e.getBbHeight() * (0.7 + Math.random() * 0.3);
        n.z = e.getZ() + Math.sin(angle) * e.getBbWidth() * 0.4;
        n.vx = (float) Math.cos(angle) * radius;
        n.vz = (float) Math.sin(angle) * radius;
        n.age = 0;
        String value = (heal ? "+" : "-") + String.format(Locale.ROOT, "%.1f", amount);
        if (n.crit && critStyle.is("CRIT Text")) value = "CRIT " + value;
        n.text = styled(value);
        n.width = Minecraft.getInstance().font.width(n.text);
        n.glyphs = new Component[value.length()];
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (glyphCache[c] == null) glyphCache[c] = styled(String.valueOf(c));
            n.glyphs[i] = glyphCache[c];
        }
    }

    private static Component styled(String s) {
        return Component.literal(s).withStyle(st -> st.withFont(INTER));
    }

    private int baseColor(Number n) {
        if (n.heal) return healColor.get();
        if (n.crit) return critColor.get();
        return switch (colorMode.get()) {
            case "Custom" -> color.get();
            case "By Damage" -> {
                float t = Math.min(1.0f, n.amount / bigHit.get());
                yield java.awt.Color.HSBtoRGB(0.16f * (1.0f - t), 0.3f + 0.6f * t, 1.0f) & 0xFFFFFF;
            }
            default -> ClickGuiScreen.themeColor() & 0xFFFFFF;
        };
    }

    private float baseAlpha(Number n) {
        if (n.heal) return healColor.alphaF();
        if (n.crit) return critColor.alphaF();
        return colorMode.is("Custom") ? color.alphaF() : 1.0f;
    }

    /** BackOut: 0 → ~1.15 → 1. */
    private static float backOut(float t) {
        float u = t - 1.0f;
        float s = 2.3f;
        return 1.0f + (s + 1.0f) * u * u * u + s * u * u;
    }

    private void render(GuiGraphicsExtractor g) {
        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - lastNano) / 1.0e9f);
        lastNano = now;
        Minecraft mc = Minecraft.getInstance();
        if (!isEnabled() || !hasCamera || mc.level == null) return;
        if (mc.isPaused()) dt = 0;
        Font font = mc.font;
        float life = lifetime.get();

        for (Number n : pool) {
            if (!n.active) continue;
            n.age += dt;
            if (n.age >= life) {
                n.active = false;
                continue;
            }
            float drag = (float) Math.exp(-3.0f * dt);
            n.x += n.vx * dt;
            n.z += n.vz * dt;
            n.vx *= drag;
            n.vz *= drag;
            n.y += floatSpeed.get() * dt;

            point.set((float) (n.x - camera.x), (float) (n.y - camera.y), (float) (n.z - camera.z), 1.0f);
            viewProjection.transform(point);
            if (point.w <= 0.05f) continue;
            float sx = (point.x / point.w * 0.5f + 0.5f) * g.guiWidth();
            float sy = (0.5f - point.y / point.w * 0.5f) * g.guiHeight();

            float fadeStart = life * 0.6f;
            float alpha = n.age < fadeStart ? 1.0f : 1.0f - (n.age - fadeStart) / (life - fadeStart);
            alpha *= baseAlpha(n);
            float distance = Math.max(0.65f, Math.min(1.25f, 6.0f / point.w));
            float size = scale.get() * backOut(Math.min(1.0f, n.age / 0.35f)) * distance * (n.crit ? 1.35f : 1.0f);
            if (alpha < 0.04f || size < 0.05f) continue;

            g.pose().pushMatrix();
            g.pose().translate(sx, sy);
            g.pose().scale(size, size);
            draw(g, font, n, baseColor(n), alpha);
            g.pose().popMatrix();
        }
    }

    private static int argb(int rgb, float alpha) {
        return ((int) (Math.max(0, Math.min(1, alpha)) * 255) << 24) | (rgb & 0xFFFFFF);
    }

    private void draw(GuiGraphicsExtractor g, Font font, Number n, int rgb, float alpha) {
        boolean bolt = n.crit && critStyle.is("Bolt Icon");
        int total = n.width + (bolt ? 11 : 0);
        int x = -total / 2;
        int y = -4;
        int main = argb(rgb, alpha);
        switch (style.get()) {
            case "Neon Text" -> {
                int glow = argb(rgb, alpha * 0.22f);
                for (int r = 1; r <= 2; r++) {
                    g.text(font, n.text, x - r, y, glow, false);
                    g.text(font, n.text, x + r, y, glow, false);
                    g.text(font, n.text, x, y - r, glow, false);
                    g.text(font, n.text, x, y + r, glow, false);
                }
                g.text(font, n.text, x, y, argb(ClickGuiScreen.mix(rgb, 0xFFFFFF, 0.35f), alpha), false);
            }
            case "Pill Badge" -> {
                SmoothIconRenderer.roundedRect(g, x - 5, y - 3, total + 10, 15, 7, argb(rgb, alpha * 0.55f));
                SmoothIconRenderer.roundedRect(g, x - 4, y - 2, total + 8, 13, 6, argb(0x0F0F14, alpha * 0.9f));
                g.text(font, n.text, x, y, main, false);
            }
            case "Outline Bold" -> {
                int black = argb(0x000000, alpha);
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dy = -1; dy <= 1; dy++) {
                        if (dx != 0 || dy != 0) g.text(font, n.text, x + dx, y + dy, black, false);
                    }
                }
                g.text(font, n.text, x, y, main, false);
            }
            default -> {
                int gx = x;
                int end = ClickGuiScreen.themeColor2() & 0xFFFFFF;
                for (int i = 0; i < n.glyphs.length; i++) {
                    int c = ClickGuiScreen.mix(rgb, end, i / (float) Math.max(1, n.glyphs.length - 1));
                    g.text(font, n.glyphs[i], gx, y, argb(c, alpha), true);
                    gx += font.width(n.glyphs[i]);
                }
            }
        }
        if (bolt) Module.drawIconBolt(g, x + n.width + 2, y - 2, main);
    }
}
