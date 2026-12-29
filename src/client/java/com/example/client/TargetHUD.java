package com.example.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import org.joml.Vector2f;

import java.util.Locale;

public class TargetHUD extends Module {

    private int x = 160;
    private int y = 120;

    public static final int WIDTH = 178;
    public static final int HEIGHT = 52;

    private static final int PAD = 7;
    private static final int AVATAR = 36;
    private static final int TEXT_X = PAD + AVATAR + 8;
    private static final int BAR_W = WIDTH - TEXT_X - PAD;
    private static final int BAR_H = 6;

    private static final EquipmentSlot[] SLOTS = {
            EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD,
            EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };

    private LivingEntity target;
    private int lastAttackTick = -1000;

    private LivingEntity shown;
    private float anim = 0.0f;
    private float hpPct = 0.0f;
    private float trailPct = 0.0f;
    private float lastPct = 0.0f;
    private float trailDelay = 0.0f;
    private long lastFrame = 0L;

    public TargetHUD() {
        super("TargetHUD");
        setEnabled(true);
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            target = null;
            shown = null;
            return;
        }

        LivingEntity found = null;

        if (mc.player.getLastHurtMob() instanceof LivingEntity hurt
                && hurt != mc.player && hurt.isAlive()
                && mc.player.distanceTo(hurt) <= 12.0f) {
            found = hurt;
        }

        if (found == null && mc.crosshairPickEntity instanceof LivingEntity looked
                && looked != mc.player && looked.isAlive()
                && mc.player.distanceTo(looked) <= 4.5f) {
            found = looked;
        }

        if (found != null) {
            lastAttackTick = mc.player.tickCount;
            target = found;
        } else if (target != null) {
            boolean expired = mc.player.tickCount - lastAttackTick > 80;
            boolean invalid = !target.isAlive() || target.isRemoved()
                    || mc.player.distanceTo(target) > 15.0f;
            if (expired || invalid) target = null;
        }
    }

    @Override
    public void onRenderHud(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;

        boolean preview = mc.gui.screen() instanceof ClickGuiScreen
                || mc.gui.screen() instanceof ChatScreen;
        LivingEntity current = preview ? mc.player : target;

        long now = System.nanoTime();
        float dt = Math.min(0.1f, (now - lastFrame) / 1_000_000_000.0f);
        lastFrame = now;

        if (current != null && current != shown) {
            shown = current;
            hpPct = trailPct = lastPct = percent(current);
        }
        if (shown != null && shown.level() != mc.level) shown = null;
        if (shown == null) {
            anim = 0.0f;
            return;
        }

        anim = approach(anim, current != null ? 1.0f : 0.0f, 14.0f, dt);
        if (current == null && anim < 0.03f) {
            shown = null;
            anim = 0.0f;
            return;
        }

        updateHealth(shown, dt);
        draw(g, mc, shown, Math.min(1.0f, anim));
    }

    private static float approach(float value, float goal, float speed, float dt) {
        return value + (goal - value) * (1.0f - (float) Math.exp(-speed * dt));
    }

    private static float percent(LivingEntity e) {
        return Math.max(0.0f, Math.min(1.0f, e.getHealth() / Math.max(1.0f, e.getMaxHealth())));
    }

    private void updateHealth(LivingEntity e, float dt) {
        float pct = percent(e);
        if (pct < lastPct - 0.001f) trailDelay = 0.35f;
        lastPct = pct;

        hpPct = approach(hpPct, pct, 14.0f, dt);
        if (trailDelay > 0.0f) trailDelay -= dt;
        else trailPct = approach(trailPct, pct, 6.0f, dt);
        trailPct = Math.max(trailPct, hpPct);
    }

    // ---------- Отрисовка ----------

    private void draw(GuiGraphicsExtractor g, Minecraft mc, LivingEntity t, float a) {
        float light = ClickGuiScreen.lightAmount();
        int accent = ClickGuiScreen.themeColor();
        int accent2 = ClickGuiScreen.themeColor2();

        int cardBg = ClickGuiScreen.mix(0xDC101016, 0xEBF0F2F8, light);
        int innerBg = ClickGuiScreen.mix(0xFF1B1A24, 0xFFE2E5EF, light);
        int textMain = ClickGuiScreen.mix(0xFFFFFFFF, 0xFF17182A, light);
        int textMuted = ClickGuiScreen.mix(0xFF8B8D9B, 0xFF656879, light);
        int track = ClickGuiScreen.mix(0xFF22212E, 0xFFD3D6E2, light);

        float scale = 0.85f + 0.15f * a;
        g.pose().pushMatrix();
        g.pose().translate(x + WIDTH / 2.0f, y + HEIGHT / 2.0f);
        g.pose().scale(scale, scale);
        g.pose().translate(-(x + WIDTH / 2.0f), -(y + HEIGHT / 2.0f));

        // тень и карточка
        for (int i = 4; i >= 2; i -= 2) {
            SmoothIconRenderer.roundedRect(g, x - i, y - i + 2, WIDTH + i * 2, HEIGHT + i * 2,
                    8 + i, fade(0x16000000, a));
        }
        SmoothIconRenderer.borderedRoundedRect(g, x, y, WIDTH, HEIGHT, 8,
                fade(cardBg, a), fade((accent & 0xFFFFFF) | 0x40000000, a));

        int ax = x + PAD;
        int ay = y + (HEIGHT - AVATAR) / 2;
        SmoothIconRenderer.borderedRoundedRect(g, ax, ay, AVATAR, AVATAR, 7,
                fade(innerBg, a), fade(accent, a));
        drawAvatar(g, t, ax, ay, a, innerBg);

        // бейдж дистанции, точка: зелёная - у тебя HP не меньше, красная - меньше
        float dist = t == mc.player ? 0.0f : mc.player.distanceTo(t);
        String distText = String.format(Locale.ROOT, "%.1fm", dist);
        int badgeW = FontHelper.textWidth(mc.font, distText) + 15;
        int badgeX = x + WIDTH - PAD - badgeW;
        SmoothIconRenderer.pill(g, badgeX, y + 6, badgeW, 12, fade(innerBg, a));
        boolean win = mc.player.getHealth() >= t.getHealth();
        SmoothIconRenderer.circle(g, badgeX + 4, y + 10, 4, fade(win ? 0xFF3DDC84 : 0xFFFF4D6D, a));

        if (a > 0.1f) {
            String name = trim(mc, t.getName().getString(), badgeX - (x + TEXT_X) - 4);
            FontHelper.drawText(g, mc.font, name, x + TEXT_X, y + 8, fade(textMain, a), false);
            FontHelper.drawText(g, mc.font, distText, badgeX + 11, y + 8, fade(textMuted, a), false);

            String hp = String.format(Locale.ROOT, "%.1f / %.1f HP",
                    Math.max(0.0f, t.getHealth()), t.getMaxHealth());
            FontHelper.drawText(g, mc.font, hp, x + TEXT_X, y + 22, fade(textMuted, a), false);
            if (a > 0.7f) {
                drawEquipment(g, t, x + TEXT_X + FontHelper.textWidth(mc.font, hp) + 4, y + 21);
            }
        }

        drawBar(g, x + TEXT_X, y + 37, a, track, accent, accent2);
        g.pose().popMatrix();
    }

    private void drawBar(GuiGraphicsExtractor g, int bx, int by, float a, int track, int from, int to) {
        SmoothIconRenderer.pill(g, bx, by, BAR_W, BAR_H, fade(track, a));

        int trail = Math.round(BAR_W * trailPct);
        int fill = Math.round(BAR_W * hpPct);
        if (trail > fill && trail > 0) {
            SmoothIconRenderer.pill(g, bx, by, Math.max(BAR_H, trail), BAR_H, fade(from, a * 0.4f));
        }
        if (fill <= 0) return;
        fill = Math.max(BAR_H, fill);

        // свечение
        for (int i = 3; i >= 1; i--) {
            SmoothIconRenderer.pill(g, bx - i, by - i, fill + i * 2, BAR_H + i * 2, fade(from, a * 0.07f));
        }

        // градиент: сглаженные торцы + столбцы в середине
        int cap = BAR_H / 2;
        g.enableScissor(bx, by, bx + cap, by + BAR_H);
        SmoothIconRenderer.pill(g, bx, by, BAR_H * 2, BAR_H, fade(from, a));
        g.disableScissor();
        for (int i = cap; i < fill - cap; i++) {
            g.fill(bx + i, by, bx + i + 1, by + BAR_H,
                    fade(ClickGuiScreen.mix(from, to, i / (float) fill), a));
        }
        g.enableScissor(bx + fill - cap, by, bx + fill, by + BAR_H);
        SmoothIconRenderer.pill(g, bx + fill - BAR_H * 2, by, BAR_H * 2, BAR_H, fade(to, a));
        g.disableScissor();
    }

    private void drawEquipment(GuiGraphicsExtractor g, LivingEntity t, int ix, int iy) {
        for (EquipmentSlot slot : SLOTS) {
            ItemStack stack = t.getItemBySlot(slot);
            if (stack.isEmpty()) continue;
            if (ix + 9 > x + WIDTH - 3) break;
            g.pose().pushMatrix();
            g.pose().translate((float) ix, (float) iy);
            g.pose().scale(0.5625f, 0.5625f);
            g.item(stack, 0, 0);
            g.pose().popMatrix();
            ix += 9;
        }
    }

    private void drawAvatar(GuiGraphicsExtractor g, LivingEntity entity, int ax, int ay,
                            float a, int innerBg) {
        int inner = AVATAR - 4;
        if (a > 0.35f) {
            if (entity instanceof AbstractClientPlayer player) {
                PlayerFaceExtractor.extractRenderState(g, player.getSkin(), ax + 2, ay + 2, inner);
            } else {
                drawMob(g, entity, ax + 2, ay + 2, inner);
            }
        }
        // голова и модель не умеют прозрачность: затухание делает накладка поверх
        if (a < 0.99f) {
            g.fill(ax + 2, ay + 2, ax + 2 + inner, ay + 2 + inner, fade(innerBg, 1.0f - a));
        }
    }

    private void drawMob(GuiGraphicsExtractor g, LivingEntity entity, int bx, int by, int box) {
        // рендер модели не учитывает pose, поэтому переводим углы в экранные координаты сами
        Vector2f from = g.pose().transformPosition(new Vector2f(bx, by));
        Vector2f to = g.pose().transformPosition(new Vector2f(bx + box, by + box));
        int x0 = Math.round(from.x);
        int y0 = Math.round(from.y);
        int x1 = Math.round(to.x);
        int y1 = Math.round(to.y);
        if (x1 <= x0 || y1 <= y0) return;

        float entityScale = Math.max(0.01f, entity.getScale());
        float height = entity.getBbHeight() / entityScale;
        float width = entity.getBbWidth() / entityScale;
        float eye = entity.getEyeHeight() / entityScale;
        // сколько блоков помещается в окошко: крупный план головы
        float span = Math.max(0.6f, Math.min(5.0f, Math.max(width * 1.15f, height * 0.42f)));
        int size = Math.max(1, Math.round((x1 - x0) / span));

        float cx = (x0 + x1) / 2.0f;
        float cy = (y0 + y1) / 2.0f;

        g.pose().pushMatrix();
        g.pose().identity();
        g.enableScissor(x0, y0, x1, y1);
        InventoryScreen.extractEntityInInventoryFollowsMouse(g, x0, y0, x1, y1, size,
                eye - height / 2.0f, cx - 14.0f, cy, entity);
        g.disableScissor();
        g.pose().popMatrix();
    }

    private static int fade(int color, float alpha) {
        return GlowRender.fade(color, alpha);
    }

    private static String trim(Minecraft mc, String name, int limit) {
        if (FontHelper.textWidth(mc.font, name) <= limit) return name;
        int end = name.length();
        while (end > 1 && FontHelper.textWidth(mc.font, name.substring(0, end) + "..") > limit) end--;
        return name.substring(0, end) + "..";
    }

    @Override public int getX() { return x; }
    @Override public int getY() { return y; }
    @Override public void setPosition(int x, int y) { this.x = x; this.y = y; }
    @Override public int getWidth() { return WIDTH; }
    @Override public int getHeight() { return HEIGHT; }
}
