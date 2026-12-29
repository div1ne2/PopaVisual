package com.example.client;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.EggItem;
import net.minecraft.world.item.EnderpearlItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SnowballItem;
import net.minecraft.world.item.ThrowablePotionItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

import java.util.Locale;

/** Линии, маркеры и подсветка в мире + плашки вражеских пёрлов на HUD. */
public final class TrajectoryRenderer {

    private static final int SEGMENTS = 40;
    private static final float[] COS = new float[SEGMENTS + 1];
    private static final float[] SIN = new float[SEGMENTS + 1];

    static {
        for (int i = 0; i <= SEGMENTS; i++) {
            double a = Math.PI * 2 * i / SEGMENTS;
            COS[i] = (float) Math.cos(a);
            SIN[i] = (float) Math.sin(a);
        }
    }

    private static final FontDescription FONT =
            new FontDescription.Resource(Identifier.fromNamespaceAndPath("popavisuals", "inter"));

    private final Trajectories module;
    private final TrajectorySimulator.Path aim = new TrajectorySimulator.Path();

    private final float[] points = new float[(TrajectorySimulator.MAX_TICKS + 1) * 3];
    private final float[] widths = new float[TrajectorySimulator.MAX_TICKS + 1];
    private final int[] colors = new int[TrajectorySimulator.MAX_TICKS + 1];
    private final float[] seg = new float[6];
    private final float[] segWidth = new float[2];
    private final int[] segColor = new int[2];

    // камера последнего кадра для World-to-Screen
    private final Matrix4f view = new Matrix4f();
    private final Matrix4f projection = new Matrix4f();
    private final Vector4f clip = new Vector4f();
    private double camX, camY, camZ;

    private TrajectoryRenderer(Trajectories module) {
        this.module = module;
    }

    public static void register(Trajectories module) {
        TrajectoryRenderer r = new TrajectoryRenderer(module);
        LevelRenderEvents.COLLECT_SUBMITS.register(context -> {
            var camera = context.levelState().cameraRenderState;
            r.view.set(camera.viewRotationMatrix);
            r.projection.set(camera.projectionMatrix);
            r.camX = camera.pos.x;
            r.camY = camera.pos.y;
            r.camZ = camera.pos.z;
        });
        GlowRender.register(module, r::render);
        HudElementRegistry.attachElementAfter(VanillaHudElements.HOTBAR,
                Identifier.fromNamespaceAndPath("popavisuals", "trajectory_tags"),
                (graphics, delta) -> r.renderTags(graphics));
    }

    // ---------- Мир ----------

    private void render(GlowRender g) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) return;
        float pt = GlowRender.partialTick();

        for (int i = 0; i < module.trackCount; i++) {
            Trajectories.Track t = module.tracks.get(i);
            var e = t.entity;
            if (e.isRemoved() || e.level() != mc.level) continue;
            // начало линии следует за интерполированным положением снаряда
            draw(g, t.path, t.friendly,
                    e.xo + (e.getX() - e.xo) * pt - camX,
                    e.yo + (e.getY() - e.yo) * pt - camY,
                    e.zo + (e.getZ() - e.zo) * pt - camZ,
                    0, 0, 0);
        }

        if (module.handAim.get()) renderAim(g, mc, player, pt);
    }

    private void renderAim(GlowRender g, Minecraft mc, LocalPlayer player, float pt) {
        InteractionHand hand = null;
        if (player.isUsingItem() && player.getUseItem().getItem() instanceof BowItem) {
            hand = player.getUsedItemHand();
        } else if (aimable(player.getMainHandItem())) {
            hand = InteractionHand.MAIN_HAND;
        } else if (aimable(player.getOffhandItem())) {
            hand = InteractionHand.OFF_HAND;
        }
        if (hand == null) return;
        ItemStack stack = player.getItemInHand(hand);

        TrajectorySimulator.Type type;
        double speed, pitchOffset = 0;
        boolean inherit = true, multishot = false;

        if (stack.getItem() instanceof BowItem) {
            if (!module.arrows.get() || !player.isUsingItem() || player.getUsedItemHand() != hand) return;
            float power = BowItem.getPowerForTime(player.getTicksUsingItem());
            if (power < 0.1f) return;
            type = TrajectorySimulator.Type.ARROW;
            speed = 3.0 * power;
        } else if (stack.getItem() instanceof CrossbowItem) {
            ChargedProjectiles loaded = stack.get(DataComponents.CHARGED_PROJECTILES);
            if (!module.arrows.get() || loaded == null || loaded.isEmpty()
                    || loaded.contains(Items.FIREWORK_ROCKET)) return;
            type = TrajectorySimulator.Type.ARROW;
            speed = 3.15;
            inherit = false; // арбалет не наследует скорость стрелка
            multishot = loaded.itemCopies().count() >= 3;
        } else if (stack.getItem() instanceof TridentItem) {
            if (!module.others.get()
                    || EnchantmentHelper.getTridentSpinAttackStrength(stack, player) > 0) return;
            type = TrajectorySimulator.Type.TRIDENT;
            speed = 2.5;
        } else if (stack.getItem() instanceof EnderpearlItem) {
            if (!module.pearls.get()) return;
            type = TrajectorySimulator.Type.PEARL;
            speed = 1.5;
        } else if (stack.getItem() instanceof ThrowablePotionItem) {
            if (!module.others.get()) return;
            type = TrajectorySimulator.Type.POTION;
            speed = 0.5;
            pitchOffset = -20;
        } else {
            if (!module.others.get()) return;
            type = TrajectorySimulator.Type.LIGHT;
            speed = 1.5;
        }

        double yaw = Math.toRadians(player.getViewYRot(pt));
        float viewPitch = player.getViewXRot(pt);
        double pitch = Math.toRadians(viewPitch);
        double sy = Math.sin(yaw), cy = Math.cos(yaw);

        double dirX = -sy * Math.cos(pitch);
        double dirY = -Math.sin(Math.toRadians(viewPitch + pitchOffset));
        double dirZ = cy * Math.cos(pitch);
        double len = Math.sqrt(dirX * dirX + dirY * dirY + dirZ * dirZ);
        dirX /= len;
        dirY /= len;
        dirZ /= len;

        // вектор «вверх» камеры, вокруг него разводятся болты Multishot
        double upX = -sy * Math.sin(pitch), upY = Math.cos(pitch), upZ = cy * Math.sin(pitch);

        double x = player.xo + (player.getX() - player.xo) * pt;
        double y = player.yo + (player.getY() - player.yo) * pt + player.getEyeHeight() - 0.1;
        double z = player.zo + (player.getZ() - player.zo) * pt;

        double mx = 0, my = 0, mz = 0;
        if (inherit) {
            mx = player.getX() - player.xo;
            my = player.onGround() ? 0 : player.getY() - player.yo;
            mz = player.getZ() - player.zo;
        }

        // линия выходит из руки, а не из центра экрана
        boolean right = (player.getMainArm() == HumanoidArm.RIGHT) == (hand == InteractionHand.MAIN_HAND);
        double side = mc.options.getCameraType().isFirstPerson() ? (right ? 0.25 : -0.25) : 0;

        module.simulator.collectTargets(mc.level);
        int shots = multishot ? 3 : 1;
        for (int i = 0; i < shots; i++) {
            double angle = shots == 1 ? 0 : Math.toRadians((i - 1) * 10.0);
            double c = Math.cos(angle), s = Math.sin(angle);
            double vx = dirX * c + (upY * dirZ - upZ * dirY) * s;
            double vy = dirY * c + (upZ * dirX - upX * dirZ) * s;
            double vz = dirZ * c + (upX * dirY - upY * dirX) * s;
            module.simulator.simulate(mc.level, aim, type, x, y, z,
                    vx * speed + mx, vy * speed + my, vz * speed + mz, player, 0);
            draw(g, aim, true, x - camX, y - camY, z - camZ,
                    -cy * side, side == 0 ? 0 : -0.12, -sy * side);
        }
    }

    private static boolean aimable(ItemStack stack) {
        var item = stack.getItem();
        return item instanceof BowItem || item instanceof TridentItem || item instanceof EnderpearlItem
                || item instanceof ThrowablePotionItem || item instanceof SnowballItem || item instanceof EggItem
                || item instanceof CrossbowItem && CrossbowItem.isCharged(stack);
    }

    private int baseColor(boolean friendly, float phase) {
        if (!friendly) return 0xFF000000 | module.enemyColor.get();
        if (module.colorMode.is("Custom Color")) return 0xFF000000 | module.ownColor.get();
        if (module.colorMode.is("Rainbow")) {
            float hue = (System.currentTimeMillis() % 4000L) / 4000.0f + phase * 0.6f;
            return 0xFF000000 | java.awt.Color.HSBtoRGB(hue, 0.7f, 1.0f);
        }
        return 0xFF000000 | ClickGuiScreen.themeColor();
    }

    private float widthAt(double x, double y, double z) {
        double dist = Math.sqrt(x * x + y * y + z * z);
        return (float) (module.lineWidth.get() * Math.max(0.0015, Math.min(0.06, dist * 0.0016)));
    }

    /** Координаты начала уже относительно камеры; off* — визуальный сдвиг к руке. */
    private void draw(GlowRender g, TrajectorySimulator.Path path, boolean friendly,
                      double startX, double startY, double startZ,
                      double offX, double offY, double offZ) {
        int n = path.count;
        if (n < 2) return;
        boolean gradient = module.style.is("Gradient");
        double travelled = 0, px = startX, py = startY, pz = startZ;

        for (int i = 0; i < n; i++) {
            double x = i == 0 ? startX : path.points[i * 3] - camX;
            double y = i == 0 ? startY : path.points[i * 3 + 1] - camY;
            double z = i == 0 ? startZ : path.points[i * 3 + 2] - camZ;
            double ex = x - px, ey = y - py, ez = z - pz;
            travelled += Math.sqrt(ex * ex + ey * ey + ez * ez);
            px = x;
            py = y;
            pz = z;

            double blend = Math.max(0.0, 1.0 - travelled / 6.0);
            points[i * 3] = (float) (x + offX * blend);
            points[i * 3 + 1] = (float) (y + offY * blend);
            points[i * 3 + 2] = (float) (z + offZ * blend);
            widths[i] = widthAt(points[i * 3], points[i * 3 + 1], points[i * 3 + 2]);

            float phase = (float) i / (n - 1);
            int color = baseColor(friendly, phase);
            if (gradient) {
                int end = friendly ? ClickGuiScreen.themeColor2() : 0xFFFFC14D;
                color = Module.lerpColor(color, 0xFF000000 | end, phase);
            }
            colors[i] = GlowRender.fade(color, i == 0 ? 0.25f : 0.9f);
        }

        if (module.style.is("Dashed")) dashed(g, n);
        else g.neon(points, widths, colors, n);

        landing(g, path, baseColor(friendly, 1.0f));
    }

    private void dashed(GlowRender g, int n) {
        final float period = 0.9f, on = 0.55f;
        float s = period - (System.currentTimeMillis() % 600L) / 600.0f * period; // бегущие штрихи
        for (int i = 1; i < n; i++) {
            int a = (i - 1) * 3, b = i * 3;
            float dx = points[b] - points[a], dy = points[b + 1] - points[a + 1], dz = points[b + 2] - points[a + 2];
            float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            float done = 0;
            while (done < len - 1.0e-4f) {
                float inPeriod = s % period;
                boolean visible = inPeriod < on;
                float step = Math.max(1.0e-3f, Math.min((visible ? on : period) - inPeriod, len - done));
                if (visible) {
                    float t0 = done / len, t1 = (done + step) / len;
                    line(g, points[a] + dx * t0, points[a + 1] + dy * t0, points[a + 2] + dz * t0,
                            points[a] + dx * t1, points[a + 1] + dy * t1, points[a + 2] + dz * t1,
                            widths[i], colors[i]);
                }
                done += step;
                s += step;
            }
        }
    }

    private void line(GlowRender g, float x1, float y1, float z1, float x2, float y2, float z2,
                      float width, int color) {
        seg[0] = x1;
        seg[1] = y1;
        seg[2] = z1;
        seg[3] = x2;
        seg[4] = y2;
        seg[5] = z2;
        segWidth[0] = segWidth[1] = width;
        segColor[0] = segColor[1] = color;
        g.ribbon(seg, segWidth, segColor, 2);
    }

    private void box(GlowRender g, float x1, float y1, float z1, float x2, float y2, float z2, int color) {
        float w = widthAt((x1 + x2) * 0.5, (y1 + y2) * 0.5, (z1 + z2) * 0.5) * 0.8f;
        for (int i = 0; i < 4; i++) {
            float x = (i & 1) == 0 ? x1 : x2;
            float z = (i & 2) == 0 ? z1 : z2;
            float y = (i & 1) == 0 ? y1 : y2;
            float z0 = (i & 2) == 0 ? z1 : z2;
            line(g, x, y1, z, x, y2, z, w, color);
            line(g, x1, y, z0, x2, y, z0, w, color);
            line(g, (i & 2) == 0 ? x1 : x2, y, z1, (i & 2) == 0 ? x1 : x2, y, z2, w, color);
        }
    }

    private void landing(GlowRender g, TrajectorySimulator.Path path, int color) {
        if (!path.hitBlock && !path.hitEntity) return;
        int last = (path.count - 1) * 3;
        float x = (float) (path.points[last] - camX) + path.nx * 0.015f;
        float y = (float) (path.points[last + 1] - camY) + path.ny * 0.015f;
        float z = (float) (path.points[last + 2] - camZ) + path.nz * 0.015f;

        if (path.hitEntity && module.highlight.get()) {
            box(g, (float) (path.minX - camX), (float) (path.minY - camY), (float) (path.minZ - camZ),
                    (float) (path.maxX - camX), (float) (path.maxY - camY), (float) (path.maxZ - camZ),
                    GlowRender.fade(color, 0.85f));
        }
        if (module.marker.is("Off")) return;

        float pulse = 1.0f + 0.12f * (float) Math.sin(System.currentTimeMillis() % 100_000L / 140.0);
        float r = 0.4f * pulse;

        if (module.marker.is("Box")) {
            float h = r * 0.6f;
            box(g, x - h, y - h, z - h, x + h, y + h, z + h, GlowRender.fade(color, 0.85f));
            return;
        }

        // оси плоскости грани
        float ax = path.nx != 0 ? 0 : 1, az = path.nx != 0 ? 1 : 0;
        float by = path.ny != 0 ? 0 : 1, bz = path.ny != 0 ? 1 : 0;

        if (module.marker.is("Filled Circle")) {
            disc(g, x, y, z, ax, az, by, bz, 0, r, GlowRender.fade(color, 0.45f), GlowRender.fade(color, 0.2f));
            disc(g, x, y, z, ax, az, by, bz, r, r * 1.25f, GlowRender.fade(color, 0.8f), color & 0xFFFFFF);
        } else {
            disc(g, x, y, z, ax, az, by, bz, r * 0.7f, r, color & 0xFFFFFF, GlowRender.fade(color, 0.9f));
            disc(g, x, y, z, ax, az, by, bz, r, r * 1.35f, GlowRender.fade(color, 0.9f), color & 0xFFFFFF);
        }
    }

    /** Плоское кольцо от r0 до r1 в плоскости осей (ax,0,az) и (0,by,bz). */
    private void disc(GlowRender g, float x, float y, float z, float ax, float az, float by, float bz,
                      float r0, float r1, int inner, int outer) {
        for (int i = 0; i < SEGMENTS; i++) {
            float c0 = COS[i], s0 = SIN[i], c1 = COS[i + 1], s1 = SIN[i + 1];
            g.vertex(x + ax * c0 * r0, y + by * s0 * r0, z + (az * c0 + bz * s0) * r0, inner);
            g.vertex(x + ax * c1 * r0, y + by * s1 * r0, z + (az * c1 + bz * s1) * r0, inner);
            g.vertex(x + ax * c1 * r1, y + by * s1 * r1, z + (az * c1 + bz * s1) * r1, outer);
            g.vertex(x + ax * c0 * r1, y + by * s0 * r1, z + (az * c0 + bz * s0) * r1, outer);
        }
    }

    // ---------- HUD ----------

    private void renderTags(GuiGraphicsExtractor g) {
        if (!module.isEnabled() || !module.pearlTag.get() || !module.enemy.get()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        float pt = GlowRender.partialTick();

        for (int i = 0; i < module.trackCount; i++) {
            Trajectories.Track t = module.tracks.get(i);
            TrajectorySimulator.Path path = t.path;
            if (t.friendly || !t.pearl || t.entity.isRemoved() || !(path.hitBlock || path.hitEntity)) continue;

            int last = (path.count - 1) * 3;
            clip.set((float) (path.points[last] - camX), (float) (path.points[last + 1] + 0.6 - camY),
                    (float) (path.points[last + 2] - camZ), 1.0f);
            view.transform(clip);
            projection.transform(clip);
            if (clip.w <= 0.05f) continue; // за спиной

            int sx = Math.round((clip.x / clip.w * 0.5f + 0.5f) * g.guiWidth());
            int sy = Math.round((0.5f - clip.y / clip.w * 0.5f) * g.guiHeight());

            int tenths = (int) Math.ceil(Math.max(0.0, path.ticks - pt) / 2.0);
            if (t.label == null || t.labelTenths != tenths) {
                t.labelTenths = tenths;
                t.label = t.owner + " • " + String.format(Locale.ROOT, "%.1f", tenths / 10.0) + "s";
            }
            Component text = Component.literal(t.label).withStyle(s -> s.withFont(FONT));
            int w = mc.font.width(text) + 12;
            SmoothIconRenderer.borderedRoundedRect(g, sx - w / 2, sy - 8, w, 16, 6,
                    0xD00F0F14, 0xFF000000 | module.enemyColor.get());
            g.text(mc.font, text, sx - w / 2 + 6, sy - 4, 0xFFFFFFFF, false);
        }
    }
}
