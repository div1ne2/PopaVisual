package com.example.client;

import com.google.gson.Gson;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Список друзей: ники без учёта регистра, команды .friend/.f, подмена ников. */
public final class FriendManager {

    private record Friend(String name, String alias, Pattern pattern) {}

    private record Saved(String name, String alias) {}

    private static final Map<String, Friend> FRIENDS = new LinkedHashMap<>();
    private static final Pattern VALID_NAME = Pattern.compile("[\\p{L}\\p{N}_.*-]{1,32}");

    private FriendManager() {}

    public static void register() {
        ClientSendMessageEvents.ALLOW_CHAT.register(FriendManager::onSend);
        ClientReceiveMessageEvents.MODIFY_GAME.register((message, overlay) -> mask(message));
        // чат игроков подписан и не изменяется: прячем оригинал и выводим копию
        ClientReceiveMessageEvents.ALLOW_CHAT.register((message, signed, sender, params, time) -> {
            Component masked = mask(message);
            if (masked == message) return true;
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null) return true;
            mc.player.sendSystemMessage(masked);
            return false;
        });
    }

    private static String key(String name) {
        return name.toLowerCase(Locale.ROOT);
    }

    private static Friend friend(String name, String alias) {
        Pattern p = Pattern.compile("(?<![A-Za-z0-9_])" + Pattern.quote(name) + "(?![A-Za-z0-9_])",
                Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
        return new Friend(name, alias, p);
    }

    public static boolean isFriend(String name) {
        return name != null && FRIENDS.containsKey(key(name));
    }

    /** Только другие игроки: себя другом не считаем. */
    public static boolean isFriend(Entity entity) {
        return entity instanceof Player p && entity != Minecraft.getInstance().player
                && isFriend(p.getScoreboardName());
    }

    public static List<String> names() {
        List<String> out = new ArrayList<>(FRIENDS.size());
        for (Friend f : FRIENDS.values()) out.add(f.name());
        return out;
    }

    public static boolean add(String name) {
        if (name == null || !VALID_NAME.matcher(name).matches()) return false;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.player.getScoreboardName().equalsIgnoreCase(name)) return false;
        if (FRIENDS.putIfAbsent(key(name), friend(name, null)) != null) return false;
        ConfigManager.save();
        return true;
    }

    public static boolean remove(String name) {
        if (FRIENDS.remove(key(name)) == null) return false;
        ConfigManager.save();
        return true;
    }

    public static void clear() {
        FRIENDS.clear();
        ConfigManager.save();
    }

    public static boolean isOnline(String name) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getConnection() == null) return false;
        for (PlayerInfo info : mc.getConnection().getOnlinePlayers()) {
            if (info.getProfile().name().equalsIgnoreCase(name)) return true;
        }
        return false;
    }

    /** Ник для показа: алиас при включённой защите, иначе настоящий. */
    public static String displayName(String name) {
        Friends module = Friends.instance();
        if (module == null || !module.protectNames()) return name;
        int index = 1;
        for (Map.Entry<String, Friend> e : FRIENDS.entrySet()) {
            if (e.getKey().equals(key(name))) {
                String alias = e.getValue().alias();
                return alias != null ? alias : module.aliasPrefix.get() + " #" + index;
            }
            index++;
        }
        return name;
    }

    private static String replaceNames(String text) {
        for (Friend f : FRIENDS.values()) {
            Matcher m = f.pattern().matcher(text);
            if (m.find()) text = m.replaceAll(Matcher.quoteReplacement(displayName(f.name())));
        }
        return text;
    }

    /** Возвращает тот же объект, если менять нечего. */
    public static Component mask(Component message) {
        Friends module = Friends.instance();
        if (module == null || !module.protectNames() || FRIENDS.isEmpty()) return message;
        String plain = message.getString();
        if (replaceNames(plain).equals(plain)) return message;
        MutableComponent out = Component.empty();
        message.visit((style, part) -> {
            // hover/click содержат настоящий ник
            Style safe = style.withHoverEvent(null).withClickEvent(null).withInsertion(null);
            out.append(Component.literal(replaceNames(part)).withStyle(safe));
            return Optional.empty();
        }, Style.EMPTY);
        return out;
    }

    public static String exportJson(Gson gson) {
        return gson.toJson(FRIENDS.values().stream().map(f -> new Saved(f.name(), f.alias())).toList());
    }

    public static void importJson(Gson gson, String json) {
        Saved[] loaded = gson.fromJson(json, Saved[].class);
        FRIENDS.clear();
        if (loaded == null) return;
        for (Saved s : loaded) {
            if (s != null && s.name() != null && VALID_NAME.matcher(s.name()).matches()) {
                FRIENDS.put(key(s.name()), friend(s.name(), s.alias()));
            }
        }
    }

    // ---------- Команды ----------

    /** false = сообщение не уходит на сервер. */
    private static boolean onSend(String message) {
        String[] args = message.trim().split("\\s+");
        if (!args[0].equalsIgnoreCase(".friend") && !args[0].equalsIgnoreCase(".f")) return true;
        String action = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "";
        String name = args.length > 2 ? args[2] : null;
        try {
            switch (action) {
                case "add" -> say(name != null && add(name)
                        ? "§aДобавлен: " + displayName(name)
                        : "§cНе добавлен (нет ника, уже в списке или это вы)");
                case "remove", "del" -> say(name != null && remove(name) ? "§eДруг удалён" : "§cНет в списке");
                case "alias" -> {
                    if (name == null || !isFriend(name)) {
                        say("§cНет в списке");
                    } else {
                        String alias = args.length > 3 ? args[3] : null;
                        FRIENDS.put(key(name), friend(FRIENDS.get(key(name)).name(), alias));
                        ConfigManager.save();
                        say(alias == null ? "§7Алиас сброшен" : "§aАлиас: " + alias);
                    }
                }
                case "list" -> {
                    say("§fДрузья (" + FRIENDS.size() + "):");
                    for (String n : names()) {
                        say((isOnline(n) ? " §a● " : " §8● ") + "§7" + displayName(n)
                                + (isOnline(n) ? " §a(online)" : ""));
                    }
                }
                case "clear" -> {
                    clear();
                    say("§eСписок очищен");
                }
                default -> say("§7.f add|remove <ник> · alias <ник> [имя] · list · clear");
            }
        } catch (RuntimeException e) {
            say("§cОшибка команды");
        }
        return false;
    }

    private static void say(String text) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) mc.player.sendSystemMessage(Component.literal("§d[Friends] " + text));
    }
}
