package com.example.client;

import com.google.gson.Gson;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.phys.Vec3;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.StandardProtocolFamily;
import java.net.StandardSocketOptions;
import java.nio.ByteBuffer;
import java.nio.channels.DatagramChannel;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Обмен косметикой и метками между друзьями с этим модом. */
public interface FriendSyncManager {

    void tick(Minecraft mc, Friends friends, Waypoints waypoints);

    /** Косметика, присланная другом, или null. */
    Cosmetics cosmeticsOf(String name);

    /** UDP broadcast: только локальная или виртуальная сеть (Radmin, Hamachi). Без потоков. */
    final class Lan implements FriendSyncManager {

        private static final int PORT = 47811;
        private static final int MAX_BYTES = 8192;
        private static final long TIMEOUT_MS = 5000;
        private static final int MAX_WAYPOINTS = 20;
        private static final Gson GSON = new Gson();

        private record Point(String n, String d, double x, double y, double z) {}

        private record Packet(int v, String name, String world,
                              Map<String, String> cosmetics, List<Point> points) {}

        private static final class Peer {
            long seen;
            Cosmetics cosmetics;
            final Map<Point, Waypoint> marks = new HashMap<>();
        }

        private final Map<String, Peer> peers = new HashMap<>();
        private final ByteBuffer buffer = ByteBuffer.allocate(MAX_BYTES);
        private DatagramChannel channel;
        private int ticks;
        private boolean failed;

        @Override
        public Cosmetics cosmeticsOf(String name) {
            Peer peer = peers.get(name.toLowerCase(Locale.ROOT));
            return peer == null ? null : peer.cosmetics;
        }

        @Override
        public void tick(Minecraft mc, Friends friends, Waypoints waypoints) {
            boolean wanted = friends.isEnabled() && mc.player != null && mc.level != null
                    && (friends.shareWaypoints.is("On") || friends.shareCosmetics.is("On"));
            if (!wanted) {
                close();
                failed = false;
                return;
            }
            if (failed) return;
            try {
                if (channel == null) open();
                receive(mc, waypoints);
                if (++ticks % 20 == 0) send(mc, friends, waypoints);
                expire();
            } catch (IOException e) {
                LoggerFactory.getLogger("PopaVisuals/Sync").warn("Обмен отключён", e);
                close();
                failed = true;
            }
        }

        private void open() throws IOException {
            channel = DatagramChannel.open(StandardProtocolFamily.INET);
            channel.setOption(StandardSocketOptions.SO_REUSEADDR, true);
            channel.setOption(StandardSocketOptions.SO_BROADCAST, true);
            channel.bind(new InetSocketAddress(PORT));
            channel.configureBlocking(false);
        }

        private void close() {
            if (channel != null) {
                try {
                    channel.close();
                } catch (IOException ignored) {
                    // сокет уже закрыт
                }
                channel = null;
            }
            peers.values().forEach(p -> p.marks.values().forEach(Waypoint::remove));
            peers.clear();
        }

        private void send(Minecraft mc, Friends friends, Waypoints waypoints) throws IOException {
            if (FriendManager.names().isEmpty()) return;
            Map<String, String> look = null;
            Cosmetics own = ModuleManager.cosmetics();
            if (friends.shareCosmetics.is("On") && own.isEnabled()) {
                look = new HashMap<>();
                for (Module.Setting s : own.getSettings()) {
                    if (s instanceof Module.ModeSetting m) look.put(s.name, m.get());
                    else if (s instanceof Module.SliderSetting f) look.put(s.name, Float.toString(f.get()));
                    else if (s instanceof Module.ColorSetting c) look.put(s.name, Integer.toString(c.get()));
                }
            }
            List<Point> points = new ArrayList<>();
            if (friends.shareWaypoints.is("On") && waypoints.isEnabled()) {
                for (Waypoint w : waypoints.shareable()) {
                    if (points.size() >= MAX_WAYPOINTS) break;
                    Vec3 p = w.position();
                    points.add(new Point(w.name, w.dimension.identifier().toString(), p.x, p.y, p.z));
                }
            }
            Packet packet = new Packet(1, mc.player.getScoreboardName(), waypoints.currentWorld(), look, points);
            byte[] bytes = GSON.toJson(packet).getBytes(StandardCharsets.UTF_8);
            if (bytes.length <= MAX_BYTES) {
                channel.send(ByteBuffer.wrap(bytes), new InetSocketAddress("255.255.255.255", PORT));
            }
        }

        private void receive(Minecraft mc, Waypoints waypoints) throws IOException {
            for (int i = 0; i < 16; i++) {
                buffer.clear();
                if (channel.receive(buffer) == null) return;
                buffer.flip();
                try {
                    apply(mc, waypoints, GSON.fromJson(
                            StandardCharsets.UTF_8.decode(buffer).toString(), Packet.class));
                } catch (RuntimeException ignored) {
                    // чужой или битый пакет
                }
            }
        }

        private void apply(Minecraft mc, Waypoints waypoints, Packet packet) {
            if (packet == null || packet.v() != 1 || !FriendManager.isFriend(packet.name())
                    || packet.name().equalsIgnoreCase(mc.player.getScoreboardName())) return;
            Peer peer = peers.computeIfAbsent(packet.name().toLowerCase(Locale.ROOT), k -> new Peer());
            peer.seen = System.currentTimeMillis();

            if (packet.cosmetics() == null) {
                peer.cosmetics = null;
            } else {
                if (peer.cosmetics == null) peer.cosmetics = new Cosmetics();
                for (Module.Setting s : peer.cosmetics.getSettings()) {
                    String value = packet.cosmetics().get(s.name);
                    if (value == null) continue;
                    if (s instanceof Module.ModeSetting m) m.set(value);
                    else if (s instanceof Module.SliderSetting f) f.set(Float.parseFloat(value));
                    else if (s instanceof Module.ColorSetting c) c.set(Integer.parseInt(value));
                }
            }

            boolean sameWorld = packet.world() != null && packet.world().equals(waypoints.currentWorld());
            List<Point> points = sameWorld && packet.points() != null
                    ? packet.points().stream().limit(MAX_WAYPOINTS).toList() : List.of();
            peer.marks.entrySet().removeIf(e -> {
                if (points.contains(e.getKey())) return false;
                e.getValue().remove();
                return true;
            });
            for (Point p : points) {
                if (p == null || p.n() == null || p.d() == null) continue;
                Waypoint old = peer.marks.get(p);
                // удалённую вручную метку не возвращаем
                if (old != null && (old.isRemoving() || waypoints.all().contains(old))) continue;
                String title = FriendManager.displayName(packet.name()) + " · "
                        + p.n().substring(0, Math.min(24, p.n().length()));
                peer.marks.put(p, waypoints.addRemote(title,
                        ResourceKey.create(Registries.DIMENSION, Identifier.parse(p.d())),
                        new Vec3(p.x(), p.y(), p.z())));
            }
        }

        private void expire() {
            long now = System.currentTimeMillis();
            peers.entrySet().removeIf(e -> {
                if (now - e.getValue().seen < TIMEOUT_MS && FriendManager.isFriend(e.getKey())) return false;
                e.getValue().marks.values().forEach(Waypoint::remove);
                return true;
            });
        }
    }
}
