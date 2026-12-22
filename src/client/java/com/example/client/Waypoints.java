package com.example.client;

import com.google.gson.Gson;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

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

    private record Saved(String world, String name, String type, String dimension,
                         double x, double y, double z, boolean visible) {}

    /** Неподвижные метки всех миров и серверов, как в waypoints.json. */
    private final List<Saved> stored = new ArrayList<>();
    private String world;

    /** Метки друзей: не сохраняются и не пересылаются дальше. */
    private final Set<Waypoint> remote = Collections.newSetFromMap(new IdentityHashMap<>());

    public Waypoints() {
        super("Waypoints", Category.VISUALS);
        custom.visibleWhen(() -> accent.is("Custom"));
    }

    public List<Waypoint> all() {
        return list;
    }

    public List<Waypoint> active() {
        return list.stream().filter(w -> !w.isRemoving()).toList();
    }

    public int color(Waypoint.Type type) {
        return switch (type) {
            case ENEMY -> ENEMY_COLOR;
            case BASE -> BASE_COLOR;
            case LOOT -> LOOT_COLOR;
            case POINT -> accent.is("Custom") ? custom.get() : ClickGuiScreen.themeColor() & 0xFFFFFF;
        };
    }

    /** Один раз из ModuleManager. */
    public void register() {
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
        ClientSendMessageEvents.ALLOW_CHAT.register(this::onChat);
        ClientPlayConnectionEvents.DISCONNECT.register(
                (handler, client) -> client.execute(() -> switchWorld(null)));
        WaypointRenderer.register(this);
    }

    private void tick(Minecraft mc) {
        boolean pressed = false;
        // клики вычитываются всегда, чтобы не копились при выключенном модуле
        while (placeKey.consumeClick()) pressed = true;

        list.removeIf(Waypoint::isDead);
        // при level == null (смена измерения) список не трогаем, выход ловит DISCONNECT
        if (mc.level == null || mc.player == null) return;
        switchWorld(worldKey(mc));
        for (Waypoint w : list) w.track(mc.level);
        if (pressed && isEnabled() && mc.gui.screen() == null) onPlaceKey(mc);
    }

    // ==========================================
    // Сохранение
    // ==========================================

    private static String worldKey(Minecraft mc) {
        if (mc.level == null) return null;
        if (mc.getSingleplayerServer() != null) {
            return "sp:" + mc.getSingleplayerServer().getWorldData().getLevelName();
        }
        ServerData server = mc.getCurrentServer();
        return server != null ? "mp:" + server.ip.toLowerCase(Locale.ROOT) : "other";
    }

    private void switchWorld(String next) {
        if (Objects.equals(world, next)) return;
        sync();
        list.clear();
        remote.clear();
        world = next;
        if (next == null) return;
        for (Saved s : stored) {
            if (!next.equals(s.world()) || s.name() == null) continue;
            try {
                Waypoint w = new Waypoint(s.name(), Waypoint.Type.valueOf(s.type()),
                        ResourceKey.create(Registries.DIMENSION, Identifier.parse(s.dimension())),
                        new Vec3(s.x(), s.y(), s.z()));
                w.visible = s.visible();
                list.add(w);
            } catch (RuntimeException ignored) {
                // испорченная запись
            }
        }
    }

    /** Переносит неподвижные метки текущего мира в общий список. */
    private void sync() {
        if (world == null) return;
        stored.removeIf(s -> world.equals(s.world()));
        for (Waypoint w : list) {
            if (w.isEntityBound() || w.isRemoving() || remote.contains(w)) continue;
            Vec3 p = w.position();
            stored.add(new Saved(world, w.name, w.type.name(), w.dimension.identifier().toString(),
                    p.x, p.y, p.z, w.visible));
        }
    }

    public String exportJson(Gson gson) {
        sync();
        return gson.toJson(stored);
    }

    public void importJson(Gson gson, String json) {
        Saved[] loaded = gson.fromJson(json, Saved[].class);
        stored.clear();
        if (loaded != null) Arrays.stream(loaded).filter(Objects::nonNull).forEach(stored::add);
        list.clear();
        world = null; // метки появятся на следующем тике
    }

    // ==========================================
    // Бинд
    // ==========================================

    private void onPlaceKey(Minecraft mc) {
        Vec3 from = mc.player.getEyePosition(1.0f);
        Vec3 look = mc.player.getViewVector(1.0f);
        BlockHitResult block = mc.level.clip(new ClipContext(from, from.add(look.scale(BLOCK_RANGE)),
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, mc.player));
        boolean hitBlock = block.getType() != HitResult.Type.MISS;

        // 1) сущность под прицелом, не дальше блока
        double reach = ENTITY_RANGE;
        if (hitBlock) reach = Math.min(reach, from.distanceTo(block.getLocation()));
        AABB area = mc.player.getBoundingBox().expandTowards(look.scale(reach)).inflate(1.0);
        EntityHitResult hit = ProjectileUtil.getEntityHitResult(mc.player, from, from.add(look.scale(reach)), area,
                e -> (e instanceof Player || e instanceof Enemy) && e.isAlive() && !e.isSpectator(),
                reach * reach);
        if (hit != null) {
            Friends friends = Friends.instance();
            if (friends != null && friends.blocksWaypoint(hit.getEntity(), bind.keyName())) return;
            toggleEntity(mc, hit.getEntity());
            return;
        }

        // 2) существующая метка под прицелом
        Waypoint hovered = hovered(mc);
        if (hovered != null) {
            hovered.remove();
            return;
        }

        // 3) блок
        if (hitBlock) {
            boolean loot = mc.level.getBlockEntity(block.getBlockPos()) instanceof Container;
            addStatic(uniqueName(loot ? "Loot" : "Point"),
                    loot ? Waypoint.Type.LOOT : Waypoint.Type.POINT, block.getLocation());
        }
    }

    private void toggleEntity(Minecraft mc, Entity target) {
        for (Waypoint w : list) {
            if (!w.isRemoving() && w.isEntity(target)) {
                w.remove();
                return;
            }
        }
        addEntity(mc, target);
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
    // Добавление и удаление
    // ==========================================

    public void addMyPosition() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        setEnabled(true);
        addStatic(uniqueName("Point"), Waypoint.Type.POINT, mc.player.position());
    }

    public void removeAll() {
        list.forEach(Waypoint::remove);
    }

    public String currentWorld() {
        return world;
    }

    /** Свои неподвижные видимые метки для отправки друзьям. */
    public List<Waypoint> shareable() {
        return list.stream()
                .filter(w -> !w.isRemoving() && !w.isEntityBound() && w.visible && !remote.contains(w))
                .toList();
    }

    public Waypoint addRemote(String name, ResourceKey<Level> dimension, Vec3 pos) {
        Waypoint w = new Waypoint(name, Waypoint.Type.BASE, dimension, pos);
        list.add(w);
        remote.add(w);
        return w;
    }

    /** Снимает Enemy-метки, следящие за друзьями. */
    public void removeFriendEnemies() {
        for (Waypoint w : list) {
            if (!w.isRemoving() && w.isEntityBound() && w.type == Waypoint.Type.ENEMY
                    && FriendManager.isFriend(w.name)) {
                w.remove();
            }
        }
    }

    private void addStatic(String name, Waypoint.Type type, Vec3 pos) {
        Minecraft mc = Minecraft.getInstance();
        switchWorld(worldKey(mc));
        list.add(new Waypoint(name, type, mc.level.dimension(), pos));
    }

    private void addEntity(Minecraft mc, Entity target) {
        switchWorld(worldKey(mc));
        String name = target instanceof Player p ? p.getScoreboardName() : target.getName().getString();
        Waypoint w = new Waypoint(name, Waypoint.Type.ENEMY, mc.level.dimension(), target.position());
        w.follow(target);
        list.add(w);
    }

    private String uniqueName(String base) {
        String name = base;
        for (int i = 2; exists(name); i++) name = base + " " + i;
        return name;
    }

    private boolean exists(String name) {
        return list.stream().anyMatch(w -> !w.isRemoving() && w.name.equalsIgnoreCase(name));
    }

    // ==========================================
    // Команды: .wp и .waypoint
    // ==========================================

    /** false = сообщение не уходит на сервер. */
    private boolean onChat(String message) {
        String[] args = message.trim().split("\\s+");
        if (!args[0].equalsIgnoreCase(".wp") && !args[0].equalsIgnoreCase(".waypoint")) return true;

        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return false;
        String action = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "";
        // исключение не должно выпустить команду в общий чат
        try {
            switch (action) {
                case "add" -> commandAdd(mc, args);
                case "enemy", "target" -> commandEnemy(mc, args);
                case "remove" -> commandRemove(args);
                case "clear" -> {
                    removeAll();
                    say("Все метки удалены");
                }
                case "list" -> commandList(mc);
                default -> help();
            }
        } catch (RuntimeException e) {
            say("§cНе удалось выполнить команду");
        }
        return false;
    }

    private void commandAdd(Minecraft mc, String[] args) {
        if (args.length < 5) {
            help();
            return;
        }
        Vec3 me = mc.player.position();
        double x, y, z;
        try {
            x = coordinate(args[2], me.x);
            y = coordinate(args[3], me.y);
            z = coordinate(args[4], me.z);
        } catch (NumberFormatException e) {
            say("§cКоординаты: число или ~, например 100 64 -200 или ~ ~1 ~");
            return;
        }
        String name = args.length > 5 ? join(args, 5) : uniqueName("Point");
        setEnabled(true);
        addStatic(name, Waypoint.Type.POINT, new Vec3(x, y, z));
        say("Метка добавлена: " + name);
    }

    private static double coordinate(String text, double current) {
        boolean relative = text.startsWith("~");
        String number = relative ? text.substring(1) : text;
        double value = relative && number.isEmpty() ? 0.0 : Double.parseDouble(number);
        if (!Double.isFinite(value)) throw new NumberFormatException(text);
        return relative ? current + value : value;
    }

    private void commandEnemy(Minecraft mc, String[] args) {
        if (args.length < 3) {
            help();
            return;
        }
        String name = join(args, 2);
        Entity target = null;
        for (Player p : mc.level.players()) {
            if (p != mc.player && p.getScoreboardName().equalsIgnoreCase(name)) {
                target = p;
                break;
            }
        }
        if (target == null) {
            double best = Double.MAX_VALUE;
            for (Entity e : mc.level.entitiesForRendering()) {
                if (e == mc.player || !e.isAlive() || !e.getName().getString().equalsIgnoreCase(name)) continue;
                double d = e.distanceToSqr(mc.player);
                if (d < best) {
                    best = d;
                    target = e;
                }
            }
        }
        if (target == null) {
            say("§cНе найден рядом: " + name);
            return;
        }
        Friends friends = Friends.instance();
        if (friends != null && friends.isEnabled() && friends.ignoreEnemy.is("On")
                && FriendManager.isFriend(target)) {
            say("§cЭто друг, метка Enemy не ставится");
            return;
        }
        setEnabled(true);
        for (Waypoint w : list) {
            if (!w.isRemoving() && w.isEntity(target)) {
                say("Цель уже отмечена: " + w.name);
                return;
            }
        }
        addEntity(mc, target);
        say("Слежу за: " + name);
    }

    private void commandRemove(String[] args) {
        if (args.length < 3) {
            help();
            return;
        }
        String name = join(args, 2);
        int removed = 0;
        for (Waypoint w : list) {
            if (!w.isRemoving() && w.name.equalsIgnoreCase(name)) {
                w.remove();
                removed++;
            }
        }
        say(removed > 0 ? "Метка удалена: " + name : "Метка не найдена: " + name);
    }

    private void commandList(Minecraft mc) {
        List<Waypoint> active = active();
        if (active.isEmpty()) {
            say("Меток нет");
            return;
        }
        say("Метки (" + active.size() + "):");
        for (Waypoint w : active) {
            Vec3 p = w.position();
            ResourceKey<Level> here = mc.level.dimension();
            String where = w.dimension == here
                    ? Math.round(mc.player.position().distanceTo(p)) + "m"
                    : "другое измерение";
            String seen = w.isEntityBound() && !w.isLive(mc.level) ? " §8(last seen)" : "";
            say("§f" + w.name + " §7" + (int) Math.floor(p.x) + " " + (int) Math.floor(p.y) + " "
                    + (int) Math.floor(p.z) + " · " + where + seen);
        }
    }

    private static String join(String[] args, int from) {
        return String.join(" ", Arrays.copyOfRange(args, from, args.length));
    }

    private static void help() {
        say(".wp add <x> <y> <z> [название] | enemy <ник> | remove <название> | list | clear");
    }

    private static void say(String text) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) mc.player.sendSystemMessage(Component.literal("§d[WP] §7" + text));
    }
}
