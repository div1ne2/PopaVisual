package com.example.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceRenderer;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.Locale;

public class TargetHUD extends Module {

    private int x = 160;
    private int y = 120;

    public static final int WIDTH = 180;
    public static final int HEIGHT = 44;

    private static final int CARD_BG     = 0xCC13111A;
    private static final int CARD_BORDER = 0x22FFFFFF;
    private static final int AVATAR_BG   = 0xFF1F1C2C;
    private static final int TEXT_WHITE  = 0xFFFFFFFF;
    private static final int TEXT_MUTED  = 0xFF9AA0B4;
    private static final int BAR_TRACK   = 0xFF222634;
    private static final int COLOR_START = 0xFF7B4DFF;
    private static final int COLOR_END   = 0xFF38BDF8;

    private LivingEntity target;
    private int lastAttackTick = -1000;
    private float displayHealth = 0.0f;

    public TargetHUD() {
        super("TargetHUD");
        setEnabled(true);
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;

        boolean isPreview = mc.gui.screen() instanceof ClickGuiScreen
                || mc.gui.screen() instanceof ChatScreen;

        if (isPreview) {
            target = mc.player;
            displayHealth = mc.player.getHealth();
            return;
        }

        LivingEntity found = null;

        // 1. Недавняя атака по цели (в пределах 12 блоков)
        if (mc.player.getLastHurtMob() instanceof LivingEntity hurt
                && hurt != mc.player && hurt.isAlive()
                && mc.player.distanceTo(hurt) <= 12.0f) {
            lastAttackTick = mc.player.tickCount;
            found = hurt;
        }

        // 2. Наведение прицела (в пределах 4.5 блоков)
        if (found == null && mc.crosshairPickEntity instanceof LivingEntity looked
                && looked != mc.player && looked.isAlive()
                && mc.player.distanceTo(looked) <= 4.5f) {
            lastAttackTick = mc.player.tickCount;
            found = looked;
        }

        if (found != null) {
            if (target != found) {
                displayHealth = found.getHealth();
            }
            target = found;
        } else if (target != null) {
            // Исчезает через 4 секунды (80 тиков) после удара или выхода из прицела
            boolean expired = (mc.player.tickCount - lastAttackTick) > 80;
            boolean invalid = !target.isAlive() || target.isRemoved()
                    || mc.player.distanceTo(target) > 15.0f;
            if (expired || invalid) {
                target = null;
            }
        }

        if (target != null) {
            displayHealth += (target.getHealth() - displayHealth) * 0.2f;
        }
    }

    @Override
    public void onRenderHud(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        boolean isPreview = mc.gui.screen() instanceof ClickGuiScreen
                || mc.gui.screen() instanceof ChatScreen;

        LivingEntity renderTarget = isPreview ? mc.player : target;
        if (renderTarget == null) return;

        if (isPreview) {
            displayHealth = renderTarget.getHealth();
        }

        // 1. Фоновая скруглённая стеклянная капсула
        drawBorderedRoundedRect(g, x, y, WIDTH, HEIGHT, 8, CARD_BG, CARD_BORDER);

        // 2. Аватарка / Бейдж цели слева
        int avatarX = x + 8;
        int avatarY = y + 8;
        int avatarSize = 28;
        fillRoundedRect(g, avatarX, avatarY, avatarSize, avatarSize, 6, AVATAR_BG);

        renderTargetAvatar(g, mc, renderTarget, avatarX + 2, avatarY + 2, avatarSize - 4);

        // 3. Имя цели и дистанция
        String name = renderTarget.getName().getString();
        int maxNameLen = 14;
        if (name.length() > maxNameLen) {
            name = name.substring(0, maxNameLen - 1) + "..";
        }
        int textX = x + 42;
        FontHelper.drawText(g, mc.font, name, textX, y + 8, TEXT_WHITE, false);

        float dist = renderTarget == mc.player ? 0.0f : mc.player.distanceTo(renderTarget);
        String distStr = String.format(Locale.ROOT, "%.1fm", dist);
        FontHelper.drawText(g, mc.font, distStr, textX + FontHelper.textWidth(mc.font, name) + 6, y + 8, TEXT_MUTED, false);

        // 4. Неоновая плавная полоска здоровья
        float maxHp = Math.max(1.0f, renderTarget.getMaxHealth());
        float curHp = Math.max(0.0f, displayHealth);
        float pct = Math.max(0.0f, Math.min(1.0f, curHp / maxHp));

        int barX = textX;
        int barY = y + 24;
        int barW = 86;
        int barH = 6;

        fillRoundedRect(g, barX, barY, barW, barH, 3, BAR_TRACK);
        int fillW = Math.max(0, (int) (barW * pct));
        if (fillW > 0) {
            drawGradientRoundedBar(g, barX, barY, fillW, barH, 3, COLOR_START, COLOR_END, barW);
        }

        // 5. Круглый индикатор здоровья с точным числом HP внутри (справа)
        int circleCenterX = x + WIDTH - 22;
        int circleCenterY = y + (HEIGHT / 2);
        int circleRadius = 14;

        drawCircularHealthGauge(g, mc, circleCenterX, circleCenterY, circleRadius, curHp, maxHp, pct);
    }

    private void renderTargetAvatar(GuiGraphicsExtractor g, Minecraft mc, LivingEntity entity,
                                    int ax, int ay, int size) {
        if (entity instanceof Player player) {
            Identifier skin = getPlayerSkin(player);
            if (skin != null) {
                try {
                    PlayerFaceRenderer.draw(g, skin, ax, ay, size);
                    return;
                } catch (Throwable ignored) {}
            }
        }

        // Если это моб или скин не загружен — рисуем чистую иконку прицела или первую букву
        if (entity instanceof Player) {
            String init = entity.getName().getString();
            String letter = init.isEmpty() ? "P" : init.substring(0, 1).toUpperCase(Locale.ROOT);
            FontHelper.drawCentered(g, mc.font, letter, ax + size / 2.0f, ay + size / 2.0f - 4, 0xFF38BDF8, false);
        } else {
            drawCrosshairIcon(g, ax + (size - 12) / 2, ay + (size - 12) / 2, 0xFF38BDF8);
        }
    }

    private static Identifier getPlayerSkin(Player player) {
        if (player == null) return null;
        try {
            return player.getSkin().body().texturePath();
        } catch (Throwable t) {
            try {
                return Minecraft.getInstance().getSkinManager().getInsecureSkin(player.getGameProfile()).body().texturePath();
            } catch (Throwable ignored) {
                return null;
            }
        }
    }

    /** Отрисовка круглого неонового спидометра/кольца здоровья со значением HP по центру */
    private void drawCircularHealthGauge(GuiGraphicsExtractor g, Minecraft mc,
                                         int cx, int cy, int radius,
                                         float hp, float maxHp, float pct) {
        // Фоновое кольцо трека (темное)
        drawRing(g, cx, cy, radius, 3, BAR_TRACK);

        // Цветное кольцо прогресса здоровья
        int gaugeColor = lerpColor(COLOR_START, COLOR_END, pct);
        drawProgressRing(g, cx, cy, radius, 3, pct, gaugeColor);

        // Текст HP в центре
        String hpText = hp >= 99.5f ? "99+" : (hp % 1.0f == 0.0f ? String.format(Locale.ROOT, "%.0f", hp) : String.format(Locale.ROOT, "%.1f", hp));
        FontHelper.drawCentered(g, mc.font, hpText, cx, cy - 4, TEXT_WHITE, false);
    }

    private void drawRing(GuiGraphicsExtractor g, int cx, int cy, int r, int thickness, int color) {
        int rIn = r - thickness;
        for (int y = -r; y <= r; y++) {
            for (int x = -r; x <= r; x++) {
                int distSq = x * x + y * y;
                if (distSq <= r * r && distSq >= rIn * rIn) {
                    g.fill(cx + x, cy + y, cx + x + 1, cy + y + 1, color);
                }
            }
        }
    }

    private void drawProgressRing(GuiGraphicsExtractor g, int cx, int cy, int r, int thickness, float percent, int color) {
        if (percent <= 0.001f) return;
        int rIn = r - thickness;
        double maxAngle = percent * 2.0 * Math.PI;

        for (int y = -r; y <= r; y++) {
            for (int x = -r; x <= r; x++) {
                int distSq = x * x + y * y;
                if (distSq <= r * r && distSq >= rIn * rIn) {
                    // Угол начиная сверху (-PI/2) по часовой стрелке
                    double angle = Math.atan2(y, x) + (Math.PI / 2.0);
                    if (angle < 0) angle += 2.0 * Math.PI;

                    if (angle <= maxAngle) {
                        g.fill(cx + x, cy + y, cx + x + 1, cy + y + 1, color);
                    }
                }
            }
        }
    }

    private void drawGradientRoundedBar(GuiGraphicsExtractor g, int x, int y, int w, int h,
                                        int radius, int colorStart, int colorEnd, int maxW) {
        if (w <= 0) return;
        int fixedW = Math.min(w, maxW);
        int r = Math.min(radius, Math.min(h / 2, fixedW / 2));

        for (int i = 0; i < fixedW; i++) {
            float t = fixedW <= 1 ? 0.0f : (float) i / (fixedW - 1);
            int color = lerpColor(colorStart, colorEnd, t);

            int inset = 0;
            if (i < r) {
                double dy = r - 0.5 - i;
                inset = (int) Math.round(r - Math.sqrt(Math.max(0.0, r * r - dy * dy)));
            } else if (i >= fixedW - r) {
                double dy = r - 0.5 - (fixedW - 1 - i);
                inset = (int) Math.round(r - Math.sqrt(Math.max(0.0, r * r - dy * dy)));
            }
            g.fill(x + i, y + inset, x + i + 1, y + h - inset, color);
        }
    }

    @Override public int getX() { return x; }
    @Override public int getY() { return y; }
    @Override public void setPosition(int x, int y) { this.x = x; this.y = y; }
    @Override public int getWidth() { return WIDTH; }
    @Override public int getHeight() { return HEIGHT; }
}
