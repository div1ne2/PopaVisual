package com.example.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

public class Waypoints extends Module {

    private static final double ENTITY_RANGE = 200.0;
    private static final double BLOCK_RANGE = 300.0;
    private static final int ENEMY_COLOR = 0xFF4D6A;
    private static final int BASE_COLOR = 0x5CE08A;
    private static final int LOOT_COLOR = 0xFFC857;

    private final KeyMapping placeKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.popavisuals.waypoint", InputConstants.Type.MOUSE, InputConstants.MOUSE_BUTTON_MIDDLE,
            KeyMapping.Category.register(Identifier.fromNamespaceAndPath("popavisuals", "waypoints"))));

    public final BindSetting bind = add(new BindSetting("Place / Remove", placeKey));
    public final ModeSetting beam = add(new ModeSetting("Beam", "On", "Off"));
    public final ModeSetting ring = add(new ModeSetting("Ground Ring", "On", "Off"));
    public final ModeSetting accent = add(new ModeSetting("Accent", "HUD Theme", "Custom"));
    public final ColorSetting custom = add(new ColorSetting("Color", 0x7B61FF));
    public final SliderSetting maxDistance = add(new SliderSetting("Max Distance", 100.0f, 5000.0f, 1500.0f));
    public final SliderSetting scale = add(new SliderSetting("Scale", 0.6f, 1.8f, 1.0f));

    private final List<Waypoint> list = new ArrayList<>();
    private int counter;

    public Waypoints() {
        super("Waypoints", Category.VISUALS);
        custom.visibleWhen(() -> accent.is("Custom"));
    }

    public List<Waypoint> all() {
        return list;
    }

    public int color(Waypoint.Type type) {
        return switch (type) {
            case ENEMY -> ENEMY_COLOR;
            case BASE -> BASE_COLOR;
            case LOOT -> LOOT_COLOR;
            case POINT -> accent.is("Custom") ? custom.get() : ClickGuiScreen.themeColor() & 0xFFFFFF;
        };
    }

    // ==========================================
    // Регистрация (один раз из ExampleModClient)
    // ==========================================

    public void register() {
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            boolean pressed = false;
            // клики вычитываются всегда, чтобы не копились при выключенном модуле
            while (placeKey.consumeClick()) pressed = true;

            list.removeIf(Waypoint::isDead);
            if (client.level == null || client.player == null) return;
            for (Waypoint w : list) w.track(client.level);
            if (pressed && isEnabled() && client.gui.screen() == null) onPlaceKey(client);
        });

        WaypointRenderer.register(this);
        registerCommands();
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> list.clear());
    }

    // ==========================================
    // Постановка по взгляду
    // ==========================================

    private void onPlaceKey(Minecraft mc) {
        Waypoint hovered = hovered(mc);
        if (hovered != null) {
            hovered.remove();
            return;
        }

        Vec3 from = mc.player.getEyePosition(1.0f);
        Vec3 to = from.add(mc.player.getViewVector(1.0f).scale(BLOCK_RANGE));
        BlockHitResult block = mc.level.clip(new ClipContext(
                from, to, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, mc.player));
        boolean hitBlock = block.getType() != HitResult.Type.MISS;

        // сущность засчитывается, только если она ближе блока
        double best = ENTITY_RANGE * ENTITY_RANGE;
        if (hitBlock) best = Math.min(best, from.distanceToSqr(block.getLocation()));
        Entity target = null;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e == mc.player || !e.isAlive() || e.isSpectator()) continue;
            if (!(e instanceof Player) && !(e instanceof Enemy)) continue;
            Vec3 hit = e.getBoundingBox().inflate(0.3).clip(from, to).orElse(null);
            if (hit == null) continue;
            double d = from.distanceToSqr(hit);
            if (d < best) {
                best = d;
                target = e;
            }
        }

        if (target != null) {
            for (Waypoint w : list) {
                if (!w.isRemoving() && w.isEntity(target)) {
                    w.remove();
                    return;
                }
            }
            Waypoint w = new Waypoint(target.getName().getString(), Waypoint.Type.ENEMY,
                    mc.level.dimension(), target.position());
            w.follow(target);
            list.add(w);
        } else if (hitBlock) {
            boolean loot = mc.level.getBlockEntity(block.getBlockPos()) instanceof Container;
            list.add(new Waypoint((loot ? "Loot #" : "Point #") + ++counter,
                    loot ? Waypoint.Type.LOOT : Waypoint.Type.POINT,
                    mc.level.dimension(), block.getLocation()));
        }
    }

    /** Метка под прицелом: по плашке или по направлению взгляда (~2°). */
    private Waypoint hovered(Minecraft mc) {
        float cx = mc.getWindow().getGuiScaledWidth() / 2.0f;
        float cy = mc.getWindow().getGuiScaledHeight() / 2.0f;
        Vec3 eye = mc.player.getEyePosition(1.0f);
        Vec3 look = mc.player.getViewVector(1.0f);
        long now = System.currentTimeMillis();

        Waypoint found = null;
        double nearest = Double.MAX_VALUE;
        for (Waypoint w : list) {
            if (w.isRemoving() || !w.visible || w.dimension != mc.level.dimension()) continue;
            Vec3 delta = w.anchor(mc.level, 1.0f).subtract(eye);
            double dist = delta.length();
            boolean onPlate = now - w.drawnAt < 200
                    && cx >= w.left - 3 && cx <= w.right + 3
                    && cy >= w.top - 3 && cy <= w.bottom + 3;
            boolean onRay = delta.normalize().dot(look) > 0.99939;
            if ((onPlate || onRay) && dist < nearest) {
                nearest = dist;
                found = w;
            }
        }
        return found;
    }

    // ==========================================
    // Действия из ClickGUI
    // ==========================================

    public List<Waypoint> active() {
        return list.stream().filter(w -> !w.isRemoving()).toList();
    }

    public void addMyPosition() {
        addPoint("Point #" + ++counter);
    }

    public void removeAll() {
        list.forEach(Waypoint::remove);
    }

    private boolean addPoint(String name) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return false;
        setEnabled(true);
        list.add(new Waypoint(name, Waypoint.Type.POINT, mc.level.dimension(), mc.player.position()));
        return true;
    }

    // ==========================================
    // Команды: /wp и .wp
    // ==========================================

    private void registerCommands() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> dispatcher.register(
                ClientCommands.literal("wp")
                        .then(ClientCommands.literal("add")
                                .then(ClientCommands.argument("name", StringArgumentType.greedyString())
                                        .executes(ctx -> {
                                            addHere(StringArgumentType.getString(ctx, "name"));
                                            return 1;
                                        })))
                        .then(ClientCommands.literal("remove")
                                .then(ClientCommands.argument("name", StringArgumentType.greedyString())
                                        .executes(ctx -> {
                                            removeByName(StringArgumentType.getString(ctx, "name"));
                                            return 1;
                                        })))
                        .then(ClientCommands.literal("clear")
                                .executes(ctx -> {
                                    clear();
                                    return 1;
                                }))));

        ClientSendMessageEvents.ALLOW_CHAT.register(message -> {
            String[] args = message.trim().split("\\s+", 3);
            if (!args[0].equalsIgnoreCase(".wp")) return true;
            String action = args.length > 1 ? args[1].toLowerCase(java.util.Locale.ROOT) : "";
            if (action.equals("add") && args.length == 3) addHere(args[2]);
            else if (action.equals("remove") && args.length == 3) removeByName(args[2]);
            else if (action.equals("clear")) clear();
            else say(".wp add <имя> | .wp remove <имя> | .wp clear");
            return false;
        });
    }

    private void addHere(String name) {
        if (addPoint(name)) say("Метка добавлена: " + name);
    }

    private void removeByName(String name) {
        int removed = 0;
        for (Waypoint w : list) {
            if (!w.isRemoving() && w.name.equalsIgnoreCase(name)) {
                w.remove();
                removed++;
            }
        }
        say(removed > 0 ? "Метка удалена: " + name : "Метка не найдена: " + name);
    }

    private void clear() {
        removeAll();
        say("Все метки удалены");
    }

    private static void say(String text) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) mc.player.sendSystemMessage(Component.literal("§d[WP] §7" + text));
    }
}
