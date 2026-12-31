package com.example.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;

public final class ConfigManager {

    private static final Logger LOG = LoggerFactory.getLogger("PopaVisuals/Config");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static final Path ROOT = FabricLoader.getInstance().getConfigDir().resolve("popavisuals");
    private static final Path CONFIGS = ROOT.resolve("configs");
    private static final Path ACTIVE_FILE = ROOT.resolve("active.txt");
    private static final Path WAYPOINTS_FILE = ROOT.resolve("waypoints.json");
    private static final Path FRIENDS_FILE = ROOT.resolve("friends.json");

    private static final String DEFAULT = "default";
    private static final Pattern VALID_NAME = Pattern.compile("[\\p{L}\\p{N}_-]{1,32}");
    private static final int AUTOSAVE_TICKS = 100; // 5 секунд

    /** Что уже лежит на диске: пишем файл, только если содержимое изменилось. */
    private static final Map<Path, String> WRITTEN = new HashMap<>();

    private static String active = DEFAULT;
    private static boolean ready;
    private static int ticks;

    private ConfigManager() {}

    // ==========================================
    // Инициализация
    // ==========================================

    public static void init() {
        // Загрузка на CLIENT_STARTED: в onInitializeClient options ещё не созданы,
        // а options.txt затёр бы бинды из конфига
        ClientLifecycleEvents.CLIENT_STARTED.register(client -> startup());
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> save());

        // страховка от краша: бинды, команды, метки попадают на диск не позже чем через 5 с
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (++ticks >= AUTOSAVE_TICKS) {
                ticks = 0;
                save();
            }
        });
    }

    private static void startup() {
        try {
            Files.createDirectories(CONFIGS);
            if (Files.exists(ACTIVE_FILE)) {
                String saved = Files.readString(ACTIVE_FILE, StandardCharsets.UTF_8).trim();
                if (VALID_NAME.matcher(saved).matches() && Files.exists(file(saved))) active = saved;
            }
        } catch (IOException e) {
            LOG.error("Не удалось подготовить папку конфигов", e);
        }

        if (Files.exists(file(active))) {
            try {
                apply(read(file(active)));
            } catch (Exception e) {
                LOG.error("Конфиг {} повреждён", active, e);
                backup(file(active));
            }
        }
        loadWaypoints();
        loadFriends();
        ready = true;
        save();
    }

    // ==========================================
    // Сохранение и загрузка
    // ==========================================

    /** Сохраняет текущее состояние в активный конфиг. До загрузки ничего не пишет. */
    public static boolean save() {
        if (!ready) return false;
        try {
            write(file(active), GSON.toJson(serialize()));
            write(ACTIVE_FILE, active);
            Waypoints waypoints = waypoints();
            if (waypoints != null) write(WAYPOINTS_FILE, waypoints.exportJson(GSON));
            write(FRIENDS_FILE, FriendManager.exportJson(GSON));
            return true;
        } catch (Exception e) {
            LOG.error("Ошибка сохранения конфига {}", active, e);
            return false;
        }
    }

    private static JsonObject serialize() {
        JsonObject modules = new JsonObject();
        for (Module m : ModuleManager.MODULES) {
            JsonObject json = new JsonObject();
            json.addProperty("enabled", m.isEnabled());
            json.addProperty("keyBind", m.getKeyBind());

            JsonObject settings = new JsonObject();
            Map<String, Integer> seen = new HashMap<>();
            for (Module.Setting s : m.getSettings()) {
                String key = key(s, seen);
                if (s instanceof Module.BooleanSetting flag) settings.addProperty(key, flag.get());
                else if (s instanceof Module.ModeSetting mode) settings.addProperty(key, mode.get());
                else if (s instanceof Module.SliderSetting slider) settings.addProperty(key, slider.get());
                else if (s instanceof Module.ColorSetting color) {
                    settings.addProperty(key, color.serialize());
                } else if (s instanceof Module.BindSetting bind) settings.addProperty(key, bind.keyName());
            }
            json.add("settings", settings);
            if (m.getCategory() == Module.Category.HUD && !(m instanceof InterfaceModule)) {
                if (!(m instanceof CoordsHUD c) || c.hasCustomPos()) {
                    json.addProperty("x", m.getX());
                    json.addProperty("y", m.getY());
                }
                json.addProperty("scale", HudDragManager.getScale(m));
            }
            modules.add(m.getName(), json);
        }
        JsonObject root = new JsonObject();
        root.add("modules", modules);
        JsonObject ui = new JsonObject();
        ui.addProperty("theme", ClickGuiScreen.isLightMode() ? "light" : "dark");
        ui.addProperty("palette", ClickGuiScreen.palette().name());
        ui.addProperty("accent", ClickGuiScreen.accentSetting().serialize());
        root.add("ui", ui);
        return root;
    }

    private static void applyUi(JsonObject root) {
        try {
            JsonObject ui = root.getAsJsonObject("ui");
            if (ui == null) return; // старый конфиг: оставляем текущий вид
            if (ui.has("theme")) ClickGuiScreen.setLightMode("light".equals(ui.get("theme").getAsString()));
            if (ui.has("palette")) ClickGuiScreen.setPalette(ui.get("palette").getAsString());
            if (ui.has("accent")) ClickGuiScreen.accentSetting().load(ui.get("accent").getAsString());
        } catch (Exception e) {
            LOG.warn("Неверный раздел ui", e);
        }
    }

    private static void apply(JsonObject root) {
        applyUi(root);
        JsonObject modules = root.getAsJsonObject("modules");
        for (Module m : ModuleManager.MODULES) {
            if (!modules.has(m.getName())) continue; // нового модуля нет в старом конфиге
            try {
                JsonObject json = modules.getAsJsonObject(m.getName());
                if (json.has("enabled")) m.setEnabled(json.get("enabled").getAsBoolean());
                JsonElement bindJson = json.get("keyBind");
                m.setKeyBind(bindJson == null || bindJson.isJsonNull() ? null : bindJson.getAsString());

                if (json.has("x") && json.has("y")) {
                    m.setPosition(json.get("x").getAsInt(), json.get("y").getAsInt());
                }
                if (json.has("scale")) HudDragManager.restoreScale(m, json.get("scale").getAsFloat());

                JsonObject settings = json.getAsJsonObject("settings");
                if (settings == null) continue;
                Map<String, Integer> seen = new HashMap<>();
                for (Module.Setting s : m.getSettings()) {
                    String key = key(s, seen);
                    if (settings.has(key)) applySetting(m, s, settings.get(key));
                }
            } catch (Exception e) {
                LOG.warn("Пропущен модуль {}", m.getName(), e);
            }
        }
    }

    private static void applySetting(Module m, Module.Setting s, JsonElement value) {
        try {
            if (s instanceof Module.BooleanSetting flag) flag.set(value.getAsBoolean());
            else if (s instanceof Module.ModeSetting mode) mode.set(value.getAsString());
            else if (s instanceof Module.SliderSetting slider) slider.set(value.getAsFloat());
            else if (s instanceof Module.ColorSetting color) {
                color.load(value.getAsString());
            } else if (s instanceof Module.BindSetting bind) bind.load(value.getAsString());
        } catch (Exception e) {
            LOG.warn("Неверное значение {} / {}", m.getName(), s.name, e);
        }
    }

    /** Одинаковые имена настроек внутри модуля получают суффикс #2, #3. */
    private static String key(Module.Setting s, Map<String, Integer> seen) {
        int n = seen.merge(s.name, 1, Integer::sum);
        return n == 1 ? s.name : s.name + "#" + n;
    }

    private static JsonObject read(Path path) throws IOException {
        JsonObject root = JsonParser.parseString(Files.readString(path, StandardCharsets.UTF_8)).getAsJsonObject();
        if (!root.has("modules") || !root.get("modules").isJsonObject()) {
            throw new IOException("Нет раздела modules");
        }
        return root;
    }

    private static void loadWaypoints() {
        Waypoints waypoints = waypoints();
        if (waypoints == null || !Files.exists(WAYPOINTS_FILE)) return;
        try {
            waypoints.importJson(GSON, Files.readString(WAYPOINTS_FILE, StandardCharsets.UTF_8));
        } catch (Exception e) {
            LOG.error("Файл меток повреждён", e);
            backup(WAYPOINTS_FILE);
        }
    }

    private static void loadFriends() {
        if (!Files.exists(FRIENDS_FILE)) return;
        try {
            FriendManager.importJson(GSON, Files.readString(FRIENDS_FILE, StandardCharsets.UTF_8));
        } catch (Exception e) {
            LOG.error("Файл друзей повреждён", e);
            backup(FRIENDS_FILE);
        }
    }

    private static Waypoints waypoints() {
        for (Module m : ModuleManager.MODULES) {
            if (m instanceof Waypoints w) return w;
        }
        return null;
    }

    // ==========================================
    // Файлы
    // ==========================================

    private static Path file(String name) {
        return CONFIGS.resolve(name + ".json");
    }

    /** Запись через временный файл: краш посреди записи не портит конфиг. */
    private static void write(Path path, String content) throws IOException {
        if (content.equals(WRITTEN.get(path))) return;
        Files.createDirectories(path.getParent());
        Path tmp = path.resolveSibling(path.getFileName() + ".tmp");
        Files.writeString(tmp, content, StandardCharsets.UTF_8);
        try {
            Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
        }
        WRITTEN.put(path, content);
    }

    /** Битый файл откладываем в .broken, чтобы автосохранение его не уничтожило. */
    private static void backup(Path path) {
        try {
            Files.move(path, path.resolveSibling(path.getFileName() + ".broken"),
                    StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            LOG.error("Не удалось сделать копию {}", path, e);
        }
    }

    private static List<String> list() throws IOException {
        try (Stream<Path> files = Files.list(CONFIGS)) {
            List<String> names = new ArrayList<>(files
                    .map(p -> p.getFileName().toString())
                    .filter(n -> n.endsWith(".json"))
                    .map(n -> n.substring(0, n.length() - 5))
                    .toList());
            names.sort(String.CASE_INSENSITIVE_ORDER);
            return names;
        }
    }

    // ==========================================
    // Команды: .cfg и .config
    // ==========================================

    /** Вызывается из ChatCommands для .cfg и .config. */
    static void onCommand(String message) {
        String[] args = message.trim().split("\\s+");
        try {
            command(args);
        } catch (Exception e) {
            LOG.error("Ошибка команды {}", message, e);
            say("§cОшибка, подробности в логе");
        }
    }

    private static void command(String[] args) throws IOException {
        String action = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "";
        switch (action) {
            case "list" -> {
                say("§fКонфиги:");
                for (String n : list()) {
                    line(n.equalsIgnoreCase(active) ? " §a● " + n + " §8(активный)" : " §8● §7" + n);
                }
            }
            case "folder" -> {
                Files.createDirectories(CONFIGS);
                openFolder(CONFIGS);
                say("§7Открываю папку конфигов");
            }
            case "save", "load", "delete", "del" -> {
                if (args.length != 3 || !VALID_NAME.matcher(args[2]).matches()) {
                    say("§cИмя: одно слово до 32 символов (буквы, цифры, _ и -)");
                    return;
                }
                String name = args[2].toLowerCase(Locale.ROOT);
                if (action.equals("save")) saveAs(name);
                else if (action.equals("load")) load(name);
                else delete(name);
            }
            default -> say("§7.cfg save|load|delete <имя> §8| §7.cfg list §8| §7.cfg folder");
        }
    }

    private static void openFolder(Path dir) throws IOException {
        String os = System.getProperty("os.name").toLowerCase(Locale.ROOT);
        String program = os.contains("win") ? "explorer.exe" : os.contains("mac") ? "open" : "xdg-open";
        new ProcessBuilder(program, dir.toAbsolutePath().toString()).start();
    }

    private static void saveAs(String name) {
        String previous = active;
        active = name;
        WRITTEN.remove(file(name));
        if (save()) {
            say("§aКонфиг \"" + name + "\" успешно сохранён!");
        } else {
            active = previous;
            say("§cНе удалось сохранить \"" + name + "\"");
        }
    }

    private static void load(String name) {
        if (!Files.exists(file(name))) {
            say("§cКонфиг \"" + name + "\" не найден");
            return;
        }
        // перед переключением дописываем изменения в прежний конфиг
        if (!name.equalsIgnoreCase(active)) save();
        try {
            apply(read(file(name)));
        } catch (Exception e) {
            LOG.error("Не удалось загрузить {}", name, e);
            say("§cКонфиг \"" + name + "\" повреждён");
            return;
        }
        active = name;
        WRITTEN.remove(file(name));
        save();
        say("§aКонфиг \"" + name + "\" загружен!");
    }

    private static void delete(String name) throws IOException {
        if (name.equals(DEFAULT)) {
            say("§cКонфиг default удалить нельзя");
            return;
        }
        if (!Files.deleteIfExists(file(name))) {
            say("§cКонфиг \"" + name + "\" не найден");
            return;
        }
        WRITTEN.remove(file(name));
        say("§eКонфиг \"" + name + "\" удалён");
        if (name.equalsIgnoreCase(active)) {
            // не даём настройкам удалённого конфига перезаписать default
            active = DEFAULT;
            if (Files.exists(file(DEFAULT))) load(DEFAULT);
            else save();
        }
    }

    private static void say(String text) {
        line("§d[PopaVisuals] " + text);
    }

    private static void line(String text) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) mc.player.sendSystemMessage(Component.literal(text));
    }
}
