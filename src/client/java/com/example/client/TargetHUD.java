package com.example.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.LivingEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class TargetHUD extends Module {

    private int x = 160;
    private int y = 120;

    public static final int WIDTH = 150;
    public static final int HEIGHT = 42;

    private static final int CARD_BG     = 0xCC13111A;
    private static final int CARD_BORDER = 0x22FFFFFF;
    private static final int AVATAR_BG   = 0xFF1F1C2C;
    private static final int TEXT_WHITE  = 0xFFFFFFFF;
    private static final int TEXT_MUTED  = 0xFF9AA0B4;
    private static final int BAR_TRACK   = 0xFF222634;
    private static final int COLOR_START = 0xFF7B4DFF;
    private static final int COLOR_END   = 0xFF38BDF8;

    // Геометрия
    private static final int AVATAR_SIZE = 28;
    private static final int TEXT_OFFSET = 40;
    private static final int RING_R = 12;
    private static final int RING_T = 3;
    private static final int RING_CX_OFF = WIDTH - 19;
    private static final int BAR_W = 72;
    private static final int TEXT_RIGHT = TEXT_OFFSET + BAR_W + 2;

    // Предрасчёт пикселей кольца (один раз)
    private static final int[] RING_X;
    private static final int[] RING_Y;
    private static final float[] RING_FRAC;
    private static final int[] RUN_Y;
    private static final int[] RUN_X0;
    private static final int[] RUN_X1;

    static {
        List<int[]> px = new ArrayList<>();
        List<Float> fr = new ArrayList<>();
        List<int[]> runs = new ArrayList<>();
        int rIn = RING_R - RING_T;
        for (int yy = -RING_R; yy <= RING_R; yy++) {
            int runStart = Integer.MIN_VALUE;
            for (int xx = -RING_R; xx <= RING_R + 1; xx++) {
                boolean in = false;
                if (xx <= RING_R) {
                    int d = xx * xx + yy * yy;
                    in = d <= RING_R * RING_R && d >= rIn * rIn;
                }
                if (in) {
                    double a = Math.atan2(yy, xx) + Math.PI / 2.0;
                    if (a < 0) a += 2.0 * Math.PI;
                    px.add(new int[]{xx, yy});
                    fr.add((float) (a / (2.0 * Math.PI)));
                    if (runStart == Integer.MIN_VALUE) runStart = xx;
                } else if (runStart != Integer.MIN_VALUE) {
                    runs.add(new int[]{yy, runStart, xx});
                    runStart = Integer.MIN_VALUE;
                }
            }
        }
        RING_X = new int[px.size()];
        RING_Y = new int[px.size()];
        RING_FRAC = new float[px.size()];
        for (int i = 0; i < px.size(); i++) {
            RING_X[i] = px.get(i)[0];
            RING_Y[i] = px.get(i)[1];
            RING_FRAC[i] = fr.get(i);
        }
        RUN_Y = new int[runs.size()];
        RUN_X0 = new int[runs.size()];
        RUN_X1 = new int[runs.size()];
        for (int i = 0; i < runs.size(); i++) {
            RUN_Y[i] = runs.get(i)[0];
            RUN_X0[i] = runs.get(i)[1];
            RUN_X1[i] = runs.get(i)[2];
        }
    }

    private LivingEntity target;
    private int lastAttackTick = -1000;
    private float displayHealth = 0.0f;

    // Кэш строк
    private LivingEntity cachedNameFor;
    private String cachedName = "";
    private int cachedNameW = 0;
    private int cachedDistTenths = -1;
    private String cachedDist = "";
    private int cachedDistW = 0;
    private int cachedHpTenths = -1;
    private String cachedHp = "";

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

        if (mc.player.getLastHurtMob() instanceof LivingEntity hurt
                && hurt != mc.player && hurt.isAlive()
                && mc.player.distanceTo(hurt) <= 12.0f) {
            lastAttackTick = mc.player.tickCount;
            found = hurt;
        }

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

        LivingEntity t = isPreview ? mc.player : target;
        if (t == null) return;

        if (isPreview) {
            displayHealth = t.getHealth();
        }

        drawBorderedRoundedRect(g, x, y, WIDTH, HEIGHT, 8, CARD_BG, CARD_BORDER);

        // Аватар
        int ax = x + 7;
        int ay = y + (HEIGHT - AVATAR_SIZE) / 2;
        fillRoundedRect(g, ax, ay, AVATAR_SIZE, AVATAR_SIZE, 6, AVATAR_BG);
        drawAvatar(g, t, ax, ay);

        // Имя (кэш)
        if (cachedNameFor != t) {
            cachedNameFor = t;
            String name = t.getName().getString();
            if (name.length() > 10) name = name.substring(0, 9) + "..";
            cachedName = name;
            cachedNameW = FontHelper.textWidth(mc.font, name);
            cachedDistTenths = -1;
        }
        int textX = x + TEXT_OFFSET;
        FontHelper.drawText(g, mc.font, cachedName, textX, y + 9, TEXT_WHITE, false);

        // Дистанция (кэш по 0.1м)
        float dist = t == mc.player ? 0.0f : mc.player.distanceTo(t);
        int tenths = (int) (dist * 10.0f);
        if (tenths != cachedDistTenths) {
            cachedDistTenths = tenths;
            cachedDist = String.format(Locale.ROOT, "%.1fm", tenths / 10.0f);
            cachedDistW = FontHelper.textWidth(mc.font, cachedDist);
        }
        if (cachedNameW + 4 + cachedDistW <= TEXT_RIGHT - TEXT_OFFSET) {
            FontHelper.drawText(g, mc.font, cachedDist, textX + cachedNameW + 4, y + 9, TEXT_MUTED, false);
        }

        float maxHp = Math.max(1.0f, t.getMaxHealth());
        float curHp = Math.max(0.0f, displayHealth);
        float pct = Math.max(0.0f, Math.min(1.0f, curHp / maxHp));

        // Полоска здоровья
        int barY = y + 25;
        int barH = 6;
        fillRoundedRect(g, textX, barY, BAR_W, barH, 3, BAR_TRACK);
        int fillW = (int) (BAR_W * pct);
        if (fillW > 0) {
            drawGradientRoundedBar(g, textX, barY, fillW, barH, 3, COLOR_START, COLOR_END, BAR_W);
        }

        // Круговой индикатор
        int cx = x + RING_CX_OFF;
        int cy = y + HEIGHT / 2;
        drawRingRuns(g, cx, cy, BAR_TRACK);
        drawProgressRing(g, cx, cy, pct, lerpColor(COLOR_START, COLOR_END, pct));

        int hpTenths = (int) (curHp * 10.0f);
        if (hpTenths != cachedHpTenths) {
            cachedHpTenths = hpTenths;
            cachedHp = curHp >= 99.5f ? "99+"
                    : (hpTenths % 10 == 0 ? Integer.toString(hpTenths / 10)
                    : String.format(Locale.ROOT, "%.1f", hpTenths / 10.0f));
        }
        FontHelper.drawCentered(g, mc.font, cachedHp, cx, cy - 4, TEXT_WHITE, false);
    }

    private void drawAvatar(GuiGraphicsExtractor g, LivingEntity entity, int ax, int ay) {
        if (entity instanceof AbstractClientPlayer player) {
           PlayerFaceExtractor.extractRenderState(g, player.getSkin(), ax + 2, ay + 2, AVATAR_SIZE - 4);
        } else {
            drawCrosshairIcon(g, ax + (AVATAR_SIZE - 12) / 2, ay + (AVATAR_SIZE - 12) / 2, COLOR_END);
        }
    }

    private void drawRingRuns(GuiGraphicsExtractor g, int cx, int cy, int color) {
        for (int i = 0; i < RUN_Y.length; i++) {
            int yy = cy + RUN_Y[i];
            g.fill(cx + RUN_X0[i], yy, cx + RUN_X1[i], yy + 1, color);
        }
    }

    private void drawProgressRing(GuiGraphicsExtractor g, int cx, int cy, float pct, int color) {
        if (pct <= 0.001f) return;
        if (pct >= 0.999f) {
            drawRingRuns(g, cx, cy, color);
            return;
        }
        for (int i = 0; i < RING_FRAC.length; i++) {
            if (RING_FRAC[i] <= pct) {
                int px = cx + RING_X[i];
                int py = cy + RING_Y[i];
                g.fill(px, py, px + 1, py + 1, color);
            }
        }
    }

    private void drawGradientRoundedBar(GuiGraphicsExtractor g, int x, int y, int w, int h,
                                        int radius, int colorStart, int colorEnd, int maxW) {
        if (w <= 0) return;
        int fixedW = Math.min(w, maxW);
        int r = Math.min(radius, Math.min(h / 2, fixedW / 2));

        for (int i = 0; i < fixedW; i++) {
            float t = maxW <= 1 ? 0.0f : (float) i / (maxW - 1);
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
