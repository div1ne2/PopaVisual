package com.example.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.minecraft.world.entity.projectile.throwableitemprojectile.AbstractThrownPotion;
import net.minecraft.world.entity.projectile.throwableitemprojectile.Snowball;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEgg;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;

import java.util.ArrayList;
import java.util.List;

/** Настройки модуля и расчёт траекторий летящих снарядов (раз в тик). */
public final class Trajectories extends Module {

    private static final int MAX_TRACKS = 48;

    public final BooleanSetting handAim = add(new BooleanSetting("Hand Aim Preview", true));
    public final BooleanSetting friendly = add(new BooleanSetting("Self & Friends Flying", true));
    public final BooleanSetting enemy = add(new BooleanSetting("Enemy Projectiles", true));
    public final BooleanSetting pearls = add(new BooleanSetting("Ender Pearls", true));
    public final BooleanSetting arrows = add(new BooleanSetting("Bows & Crossbows", true));
    public final BooleanSetting others = add(new BooleanSetting("Potions & Others", true));
    public final ModeSetting style = add(new ModeSetting("Render Style", "Glow Line", "Gradient", "Dashed"));
    public final ModeSetting marker = add(new ModeSetting("Landing Marker", "Ring", "Filled Circle", "Box", "Off"));
    public final BooleanSetting highlight = add(new BooleanSetting("Hit Entity Highlight", true));
    public final BooleanSetting pearlTag = add(new BooleanSetting("Enemy Pearl Tag", true));
    public final SliderSetting lineWidth = add(new SliderSetting("Line Width", 1.0f, 5.0f, 2.0f));
    public final ModeSetting colorMode = add(new ModeSetting("Color Mode", "Theme Sync", "Custom Color", "Rainbow"));
    public final ColorSetting ownColor = add(new ColorSetting("Own Color", 0x6EF06E));
    public final ColorSetting enemyColor = add(new ColorSetting("Enemy Color", 0xFF4D4D));

    static final class Track {
        Projectile entity;
        final TrajectorySimulator.Path path = new TrajectorySimulator.Path();
        boolean friendly;
        boolean pearl;
        String owner;
        String label;
        int labelTenths;
    }

    /** Пул: первые trackCount элементов актуальны. */
    final List<Track> tracks = new ArrayList<>();
    int trackCount;

    final TrajectorySimulator simulator = new TrajectorySimulator();

    public Trajectories() {
        super("Trajectories", Category.VISUALS);
        ownColor.visibleWhen(() -> colorMode.is("Custom Color"));
        pearlTag.visibleWhen(enemy::get);
    }

    @Override
    public void setEnabled(boolean enabled) {
        super.setEnabled(enabled);
        if (!enabled) trackCount = 0;
    }

    @Override
    public void toggle() {
        super.toggle();
        if (!isEnabled()) trackCount = 0;
    }

    @Override
    public void onTick() {
        trackCount = 0;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || (!friendly.get() && !enemy.get())) return;

        boolean collected = false;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (trackCount >= MAX_TRACKS) break;
            if (!(e instanceof Projectile p) || p.isRemoved()) continue;

            TrajectorySimulator.Type type;
            BooleanSetting filter;
            if (p instanceof ThrownEnderpearl) {
                type = TrajectorySimulator.Type.PEARL;
                filter = pearls;
            } else if (p instanceof ThrownTrident) {
                type = TrajectorySimulator.Type.TRIDENT;
                filter = others;
            } else if (p instanceof AbstractArrow) {
                type = TrajectorySimulator.Type.ARROW;
                filter = arrows;
            } else if (p instanceof AbstractThrownPotion) {
                type = TrajectorySimulator.Type.POTION;
                filter = others;
            } else if (p instanceof Snowball || p instanceof ThrownEgg) {
                type = TrajectorySimulator.Type.LIGHT;
                filter = others;
            } else {
                continue;
            }
            if (!filter.get()) continue;

            // воткнувшаяся стрела или трезубец, возвращающийся по Loyalty
            if (p instanceof AbstractArrow) {
                if (p.noPhysics) continue;
                double dx = p.getX() - p.xo, dy = p.getY() - p.yo, dz = p.getZ() - p.zo;
                if (p.tickCount > 2 && dx * dx + dy * dy + dz * dz < 1.0e-4) continue;
            }

            Entity owner = p.getOwner();
            boolean own = owner != null && (owner == mc.player || FriendManager.isFriend(owner));
            if (own ? !friendly.get() : !enemy.get()) continue;

            // список целей собирается один раз за тик и только если есть снаряды
            if (!collected) {
                simulator.collectTargets(mc.level);
                collected = true;
            }

            if (trackCount == tracks.size()) tracks.add(new Track());
            Track t = tracks.get(trackCount);
            String name = owner instanceof Player pl ? FriendManager.displayName(pl.getScoreboardName())
                    : owner != null ? owner.getName().getString() : "Unknown";
            if (t.entity != p || !name.equals(t.owner)) t.label = null;
            t.entity = p;
            t.owner = name;
            t.friendly = own;
            t.pearl = type == TrajectorySimulator.Type.PEARL;

            var v = p.getDeltaMovement();
            simulator.simulate(mc.level, t.path, type, p.getX(), p.getY(), p.getZ(), v.x, v.y, v.z,
                    owner, p.tickCount);
            trackCount++;
        }
    }
}
