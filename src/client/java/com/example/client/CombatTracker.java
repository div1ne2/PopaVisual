package com.example.client;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;

/** Следит за здоровьем сущностей и атаками игрока; общий источник событий для боевых визуалов. */
public final class CombatTracker {

    private static final int ATTACK_WINDOW = 20;

    private static final class State {
        float health, absorption;
        int hurtTime, seen;
        int attackTick = -1000;
        boolean crit;
    }

    private static final Int2ObjectOpenHashMap<State> STATES = new Int2ObjectOpenHashMap<>();
    private static Object level;
    private static int tick;

    private CombatTracker() {}

    public static void register() {
        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (world.isClientSide() && player == Minecraft.getInstance().player
                    && entity instanceof LivingEntity living && !player.isSpectator()) {
                State s = STATES.get(living.getId());
                if (s == null) s = track(living);
                s.attackTick = tick;
                s.crit = isCrit(player);
            }
            return InteractionResult.PASS;
        });
        ClientTickEvents.END_CLIENT_TICK.register(CombatTracker::update);
    }

    /** Клиент не получает флаг крита, поэтому повторяем ванильные условия. */
    private static boolean isCrit(Player p) {
        return p.getAttackStrengthScale(0.5f) > 0.9f && p.fallDistance > 0 && !p.onGround()
                && !p.onClimbable() && !p.isInWater() && !p.isPassenger() && !p.isSprinting()
                && !p.hasEffect(MobEffects.BLINDNESS);
    }

    private static State track(LivingEntity e) {
        State s = new State();
        s.health = e.getHealth();
        s.absorption = e.getAbsorptionAmount();
        s.hurtTime = e.hurtTime;
        s.seen = tick;
        STATES.put(e.getId(), s);
        return s;
    }

    private static void update(Minecraft mc) {
        if (mc.level != level) {
            level = mc.level;
            STATES.clear();
        }
        if (mc.level == null || mc.player == null || mc.isPaused()) return;
        DamageIndicators numbers = ModuleManager.damageIndicators();
        HitParticles particles = ModuleManager.hitParticles();
        tick++;
        if (!numbers.isEnabled() && !particles.isEnabled()) return;

        for (Entity entity : mc.level.entitiesForRendering()) {
            if (entity == mc.player || !(entity instanceof LivingEntity e) || e instanceof ArmorStand) continue;
            State s = STATES.get(e.getId());
            if (s == null || tick - s.seen > 1) {
                long attack = s == null ? -1000 : s.attackTick;
                boolean crit = s != null && s.crit;
                s = track(e);
                s.attackTick = (int) attack;
                s.crit = crit;
                continue;
            }
            float health = e.getHealth();
            float absorption = e.getAbsorptionAmount();
            boolean hurt = e.hurtTime > s.hurtTime;
            float damage = Math.max(0, s.health - health);
            if (e.hurtTime > 0) damage += Math.max(0, s.absorption - absorption);
            float heal = Math.max(0, health - s.health);
            boolean mine = tick - s.attackTick <= ATTACK_WINDOW;
            boolean died = s.health > 0 && health <= 0;
            boolean hit = mine && (hurt || damage > 0.01f);
            boolean crit = hit && s.crit;

            if (e.tickCount > 10 && !e.isInvisibleTo(mc.player)) {
                if (numbers.isEnabled()) {
                    if (damage > 0.01f) numbers.spawn(e, damage, crit, false);
                    else if (heal > 0.01f) numbers.spawn(e, heal, false, true);
                }
                if (particles.isEnabled() && (hit || (died && mine))) particles.onHit(e, crit, died);
            }
            if (hit) s.attackTick = -1000;
            s.health = health;
            s.absorption = absorption;
            s.hurtTime = e.hurtTime;
            s.seen = tick;
        }
        if (tick % 200 == 0) STATES.values().removeIf(s -> tick - s.seen > 100);
    }
}
