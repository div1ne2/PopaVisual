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

    private static final int AVATAR_SIZE = 28;
    private static final int TEXT_OFFSET = 40;
    private static final int RING_R = 12;
    private static final int RING_T = 3;
    private static final int RING_CX_OFF = WIDTH - 19;
    private static final int BAR_W = 72;
    private static final int BAR_H = 6;
    private static final int BAR_R = 3;
    private static final int TEXT_RIGHT = TEXT_OFFSET + BAR_W + 2;

    private static final int STEPS = 60;

    private static final int[] RING_X;
    private static final int[] RING_Y;
    private static final float[] RING_FRAC;
    private static final int[][][] RING_CACHE = new int[STEPS + 1][][];

    private static final int[] GRAD = new int[BAR_W];
    private static final int[] EDGE = new int[BAR_R];

    static {
        List<int[]> px = new ArrayList<>();
        List<Float> fr = new ArrayList<>();
        int rIn = RING_R - RING_T;
        for (int yy = -RING_R; yy <= RING_R; yy++) {
            for (int xx = -RING_R; xx <= RING_R; xx++) {
                int d = xx * xx + yy * yy;
                if (d <= RING_R * RING_R && d >= rIn * rIn) {
                    double a = Math.atan2(yy, xx) + Math.PI / 2.0;
                    if (a < 0) a += 2.0 * Math.PI;
                    px.add(new int[]{xx, yy});
                    fr.add((float) (a / (2.0 * Math.PI)));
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

        for (int i = 0; i < BAR_W; i++) {
            GRAD[i] = lerpColor(COLOR_START, COLOR_END, i / (float) (BAR_W - 1));
        }
        for (int i = 0; i < BAR_R; i++) {
            double dy = BAR_R - 0.5 - i;
            EDGE[i] = (int) Math.round(BAR_R - Math.sqrt(Math.max(0.0, BAR_R * BAR_R - dy * dy)));
        }
    }

    private static int[][] ringRects(int step) {
        int[][] c = RING_CACHE[step];
        if (c == null) {
            c = buildRingRects(step);
            RING_CACHE[step] = c;
        }
        return c;
    }

    private static int[][] buildRingRects(int step) {
        float thr = step / (float) STEPS;
        int n = RING_R * 2 + 1;
        boolean[][] grid = new boolean[n][n];
        for (int i = 0; i < RING_FRAC.length; i++) {
            if (RING_FRAC[i] <= thr) grid[RING_Y[i] + RING_R][RING_X[i] + RING_R] = true;
        }
        List<int[]> all = new ArrayList<>();
        List<int[]> prev = new ArrayList<>();
        for (int row = 0; row < n; row++) {
            List<int[]> cur = new ArrayList<>();
            int col = 0;
            while (col < n) {
                if (!grid[row][col]) { col++; continue; }
                int s = col;
                while (col < n && grid[row][col]) col++;
                int[] merged = null;
                for (int[] p : prev) {
                    if (p[0] == s && p[1] == col) { merged = p; break; }
                }
                if (merged != null) {
                    merged[3] = row;
                    cur.add(merged);
                } else {
                    int[] rc = {s, col, row, row};
                    all.add(rc);
                    cur.add(rc);
                }
            }
            prev = cur;
        }
        int[][] out = new int[all.size()][];
        for (int i = 0; i < out.length; i++) {
            int[] a = all.get(i);
            out[i] = new int[]{a[0] - RING_R, a[2] - RING_R, a[1] - RING_R, a[3] + 1 - RING_R};
        }
        return out;
    }

    private LivingEntity target;
    private int lastAttackTick = -1000;
    private float displayHealth = 0.0f;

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

        int ax = x + 7;
        int ay = y + (HEIGHT - AVATAR_SIZE) / 2;
        fillRoundedRect(g, ax, ay, AVATAR_SIZE, AVATAR_SIZE, 6, AVATAR_BG);
        drawAvatar(g, t, ax, ay);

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

        float dist = t == mc.player ? 0.0f : mc.player.distanceTo(t);
        int tenths = (int) (dist * 10.0f);
        if (tenths != cachedDistTenths) {
            cachedDistTenths = tenths;
            cachedDist = (tenths / 10) + "." + (tenths % 10) + "m";
            cachedDistW = FontHelper.textWidth(mc.font, cachedDist);
        }
        if (cachedNameW + 4 + cachedDistW <= TEXT_RIGHT - TEXT_OFFSET) {
            FontHelper.drawText(g, mc.font, cachedDist, textX + cachedNameW + 4, y + 9, TEXT_MUTED, false);
        }

        float maxHp = Math.max(1.0f, t.getMaxHealth());
        float curHp = Math.max(0.0f, displayHealth);
        float pct = Math.max(0.0f, Math.min(1.0f, curHp / maxHp));

        int barY = y + 25;
        fillRoundedRect(g, textX, barY, BAR_W, BAR_H, BAR_R, BAR_TRACK);
        int fillW = (int) (BAR_W * pct);
        if (fillW > 0) {
            drawGradientBar(g, textX, barY, fillW);
        }

        int cx = x + RING_CX_OFF;
        int cy = y + HEIGHT / 2;
        drawRects(g, cx, cy, ringRects(STEPS), BAR_TRACK);
        int step = Math.round(pct * STEPS);
        if (step > 0) {
            drawRects(g, cx, cy, ringRects(step), lerpColor(COLOR_START, COLOR_END, pct));
        }

        int hpTenths = (int) (curHp * 10.0f);
        if (hpTenths != cachedHpTenths) {
            cachedHpTenths = hpTenths;
            if (curHp >= 99.5f) cachedHp = "99+";
            else if (hpTenths % 10 == 0) cachedHp = Integer.toString(hpTenths / 10);
            else cachedHp = (hpTenths / 10) + "." + (hpTenths % 10);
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

    private static void drawRects(GuiGraphicsExtractor g, int cx, int cy, int[][] rects, int color) {
        for (int[] r : rects) {
            g.fill(cx + r[0], cy + r[1], cx + r[2], cy + r[3], color);
        }
    }

    private void drawGradientBar(GuiGraphicsExtractor g, int bx, int by, int w) {
        int i = 0;
        while (i < w) {
            int fromEnd = w - 1 - i;
            if (i < BAR_R || fromEnd < BAR_R) {
                int in = i < BAR_R ? EDGE[i] : EDGE[fromEnd];
                g.fill(bx + i, by + in, bx + i + 1, by + BAR_H - in, GRAD[i]);
                i++;
            } else {
                int end = Math.min(i + 4, w - BAR_R);
                g.fill(bx + i, by, bx + end, by + BAR_H, GRAD[Math.min(BAR_W - 1, (i + end) / 2)]);
                i = end;
            }
        }
    }

    @Override public int getX() { return x; }
    @Override public int getY() { return y; }
    @Override public void setPosition(int x, int y) { this.x = x; this.y = y; }
    @Override public int getWidth() { return WIDTH; }
    @Override public int getHeight() { return HEIGHT; }
}
