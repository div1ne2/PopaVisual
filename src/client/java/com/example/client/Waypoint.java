package com.example.client;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

public final class Waypoint {

    public enum Type { ENEMY, POINT, BASE, LOOT }

    private static final float APPEAR_MS = 220.0f;
    private static final float VANISH_MS = 180.0f;

    public final String name;
    public Type type;
    public boolean visible = true;
    public final ResourceKey<Level> dimension;

    private final long createdAt = System.currentTimeMillis();
    private long removedAt;

    private Vec3 pos;
    private int entityId = -1;
    private UUID entityUuid;
    private float anchorHeight;
    private boolean live;

    /** Прямоугольник плашки на экране в последнем кадре (GUI-пиксели). */
    float left, top, right, bottom;
    long drawnAt;

    public Waypoint(String name, Type type, ResourceKey<Level> dimension, Vec3 pos) {
        this.name = name;
        this.type = type;
        this.dimension = dimension;
        this.pos = pos;
    }

    public void follow(Entity entity) {
        entityId = entity.getId();
        entityUuid = entity.getUUID();
        anchorHeight = entity.getBbHeight() + 0.35f;
        pos = entity.position();
        live = true;
    }

    /** Цель вне прогрузки: остаётся последняя известная позиция. */
    public void track(Level level) {
        if (entityUuid == null || level.dimension() != dimension) return;
        Entity e = level.getEntity(entityId);
        live = e != null && e.isAlive() && e.getUUID().equals(entityUuid);
        if (live) pos = e.position();
    }

    /** Точка у ног / на блоке (для луча и кольца). */
    public Vec3 base(Level level, float partialTick) {
        if (live) {
            Entity e = level.getEntity(entityId);
            if (e != null && e.getUUID().equals(entityUuid)) return e.getPosition(partialTick);
        }
        return pos;
    }

    /** Точка, на которую указывает плашка. */
    public Vec3 anchor(Level level, float partialTick) {
        return base(level, partialTick).add(0, anchorHeight, 0);
    }

    public boolean isLastKnown() {
        return entityUuid != null && !live;
    }

    public boolean isEntity(Entity entity) {
        return entityUuid != null && entityUuid.equals(entity.getUUID());
    }

    public void remove() {
        if (removedAt == 0) removedAt = System.currentTimeMillis();
    }

    public boolean isRemoving() {
        return removedAt != 0;
    }

    public boolean isDead() {
        return removedAt != 0 && System.currentTimeMillis() - removedAt > VANISH_MS;
    }

    public Vec3 position() {
        return pos;
    }

    public void cycleType() {
        type = Type.values()[(type.ordinal() + 1) % Type.values().length];
    }

    /** 0..1 с ease-out: появление и исчезновение. */
    public float animation() {
        long now = System.currentTimeMillis();
        float in = Math.min(1.0f, (now - createdAt) / APPEAR_MS);
        float out = removedAt == 0 ? 1.0f : Math.max(0.0f, 1.0f - (now - removedAt) / VANISH_MS);
        float t = in * out;
        return 1.0f - (1.0f - t) * (1.0f - t) * (1.0f - t);
    }
}
