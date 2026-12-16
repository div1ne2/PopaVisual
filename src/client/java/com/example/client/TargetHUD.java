package com.example.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.LivingEntity;

public class TargetHUD extends Module {

    private int x = 160;
    private int y = 120;

    public static final int WIDTH = 170;
    public static final int HEIGHT = 52;

    private static final int CARD_BG     = 0xD90F0F14;
    private static final int CARD_BORDER = 0x408B80C0;
    private static final int CORNER_MASK = 0xFF0F0F14;
    private static final int AVATAR_BG   = 0xFF1B1A24;
    private static final int ACCENT      = 0xFF7B61FF;
    private static final int BAR_TRACK   = 0xFF22212E;
    private static final int TEXT_WHITE  = 0xFFFFFFFF;
    private static final int TEXT_MUTED  = 0xFF8B8D9B;

    private static final int PAD = 8;
    private static final int AVATAR = 32;
    private static final int TEXT_X = PAD + AVATAR + 8;
    private static final int BAR_W = WIDTH - PAD * 2;
    private static final int BAR_H = 4;
    private static final int[] CORNER = {3, 1, 1};

    private LivingEntity target;
    private int lastAttackTick = -1000;
    private float displayHealth = 0.0f;

    private LivingEntity shownFor;
    private float shownPct = 0.0f;
    private long lastFrame = 0;

    private LivingEntity cachedNameFor;
    private String cachedName = "";
    private int cachedNameLimit = -1;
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
            if (target != found) displayHealth = found.getHealth();
            target = found;
        } else if (target != null) {
            boolean expired = (mc.player.tickCount - lastAttackTick) > 80;
            boolean invalid = !target.isAlive() || target.isRemoved()
                    || mc.player.distanceTo(target) > 15.0f;
            if (expired || invalid) target = null;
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
        if (isPreview) displayHealth = t.getHealth();

        SmoothIconRenderer.borderedRoundedRect(g, x, y, WIDTH, HEIGHT, 8, CARD_BG, CARD_BORDER);
        drawAvatar(g, mc, t, x + PAD, y + 6);

        float dist = t == mc.player ? 0.0f : mc.player.distanceTo(t);
        int distTenths = (int) (dist * 10.0f);
        if (distTenths != cachedDistTenths) {
            cachedDistTenths = distTenths;
            cachedDist = (distTenths / 10) + "." + (distTenths % 10) + "m";
            cachedDistW = FontHelper.textWidth(mc.font, cachedDist);
        }

        int limit = WIDTH - TEXT_X - PAD - cachedDistW - 6;
        if (cachedNameFor != t || cachedNameLimit != limit) {
            cachedNameFor = t;
            cachedNameLimit = limit;
            cachedName = trim(mc, t.getName().getString(), limit);
        }

        FontHelper.drawText(g, mc.font, cachedName, x + TEXT_X, y + 11, TEXT_WHITE, false);
        FontHelper.drawText(g, mc.font, cachedDist, x + WIDTH - PAD - cachedDistW, y + 11, TEXT_MUTED, false);

        float curHp = Math.max(0.0f, displayHealth);
        int hpTenths = (int) (curHp * 10.0f);
        if (hpTenths != cachedHpTenths) {
            cachedHpTenths = hpTenths;
            cachedHp = "HP / " + (hpTenths / 10) + "." + (hpTenths % 10);
        }
        FontHelper.drawText(g, mc.font, cachedHp, x + TEXT_X, y + 25, TEXT_MUTED, false);

        float pct = Math.min(1.0f, curHp / Math.max(1.0f, t.getMaxHealth()));
        long now = System.nanoTime();
        if (shownFor != t) {
            shownFor = t;
            shownPct = pct;
        } else {
            float dt = Math.min(0.1f, (now - lastFrame) / 1_000_000_000.0f);
            shownPct += (pct - shownPct) * (1.0f - (float) Math.exp(-12.0f * dt));
        }
        lastFrame = now;

        int barY = y + HEIGHT - 9;
        SmoothIconRenderer.pill(g, x + PAD, barY, BAR_W, BAR_H, BAR_TRACK);
        int fillW = Math.round(BAR_W * shownPct);
        if (fillW > 0) {
            SmoothIconRenderer.pill(g, x + PAD, barY, Math.max(BAR_H, fillW), BAR_H, ACCENT);
        }
    }

    private static String trim(Minecraft mc, String name, int limit) {
        if (FontHelper.textWidth(mc.font, name) <= limit) return name;
        int end = name.length();
        while (end > 1 && FontHelper.textWidth(mc.font, name.substring(0, end) + "..") > limit) end--;
        return name.substring(0, end) + "..";
    }

    private void drawAvatar(GuiGraphicsExtractor g, Minecraft mc, LivingEntity entity, int ax, int ay) {
        if (entity instanceof AbstractClientPlayer player) {
            PlayerFaceExtractor.extractRenderState(g, player.getSkin(), ax, ay, AVATAR);
            for (int row = 0; row < CORNER.length; row++) {
                int in = CORNER[row];
                int bottom = ay + AVATAR - 1 - row;
                g.fill(ax, ay + row, ax + in, ay + row + 1, CORNER_MASK);
                g.fill(ax + AVATAR - in, ay + row, ax + AVATAR, ay + row + 1, CORNER_MASK);
                g.fill(ax, bottom, ax + in, bottom + 1, CORNER_MASK);
                g.fill(ax + AVATAR - in, bottom, ax + AVATAR, bottom + 1, CORNER_MASK);
            }
        } else {
            SmoothIconRenderer.roundedRect(g, ax, ay, AVATAR, AVATAR, 6, AVATAR_BG);
            String name = entity.getName().getString();
            String letter = name.isEmpty() ? "?" : name.substring(0, name.offsetByCodePoints(0, 1));
            FontHelper.drawCentered(g, mc.font, letter, ax + AVATAR / 2.0f, ay + 12, ACCENT, false);
        }
    }

    @Override public int getX() { return x; }
    @Override public int getY() { return y; }
    @Override public void setPosition(int x, int y) { this.x = x; this.y = y; }
    @Override public int getWidth() { return WIDTH; }
    @Override public int getHeight() { return HEIGHT; }
}
