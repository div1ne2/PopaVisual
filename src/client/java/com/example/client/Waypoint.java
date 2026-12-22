package com.example.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

public final class Waypoint {

    public enum Type { ENEMY, POINT, BASE, LOOT }

    private static final float APPEAR_MS = 220.0f;
    private static final float VANISH_MS = 180.0f;
    private static final float HEAD_GAP = 0.4f;

    public final String name;
    public Type type;
    public boolean visible = true;
    public ResourceKey<Level> dimension;

    private final long createdAt = System.currentTimeMillis();
    private long removedAt;

    /** Для метки на сущности: последняя известная позиция ног. */
    private Vec3 pos;
    private UUID uuid;
    private Entity target;
    private float height;
    private long heightAt;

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
        uuid = entity.getUUID();
        target = entity;
        pos = entity.position();
        height = entity.getBbHeight() + HEAD_GAP;
        heightAt = System.nanoTime();
    }

    /** Раз в тик: держит цель или заново находит её по UUID (entityId после перезагрузки другой). */
    public void track(ClientLevel level) {
        if (uuid == null) return;
        if (!isLive(level)) target = find(level);
        if (target != null) {
            pos = target.position();
            dimension = level.dimension();
        }
    }

    private Entity find(ClientLevel level) {
        Entity player = level.getPlayerByUUID(uuid);
        if (player != null) return player.isAlive() ? player : null;
        for (Entity e : level.entitiesForRendering()) {
            if (e.isAlive() && e.getUUID().equals(uuid)) return e;
        }
        return null;
    }

    public boolean isLive(Level level) {
        return target != null && !target.isRemoved() && target.isAlive() && target.level() == level;
    }

    /** Точка у ног (для луча и кольца), интерполированная по кадру. */
    public Vec3 base(Level level, float partialTick) {
        if (isLive(level)) pos = target.getPosition(partialTick);
        return pos;
    }

    /** Точка, на которую указывает плашка: над головой или сама координата. */
    public Vec3 anchor(Level level, float partialTick) {
        Vec3 base = base(level, partialTick);
        if (uuid == null) return base;
        if (isLive(level)) {
            // присед и плавание меняют хитбокс мгновенно, поэтому высота сглаживается
            long now = System.nanoTime();
            float dt = Math.min(0.1f, (now - heightAt) / 1.0e9f);
            heightAt = now;
            float goal = target.getBbHeight() + HEAD_GAP;
            height += (goal - height) * (1.0f - (float) Math.exp(-dt * 14.0f));
        }
        return base.add(0, height, 0);
    }

    public boolean isEntityBound() {
        return uuid != null;
    }

    public boolean isEntity(Entity entity) {
        return uuid != null && uuid.equals(entity.getUUID());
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
