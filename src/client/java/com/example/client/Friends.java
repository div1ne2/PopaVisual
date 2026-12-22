package com.example.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;

public class Friends extends Module {

    private static Friends instance;

    private final KeyMapping quickKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
            "key.popavisuals.friend", InputConstants.Type.MOUSE, InputConstants.MOUSE_BUTTON_MIDDLE,
            KeyMapping.Category.register(Identifier.fromNamespaceAndPath("popavisuals", "friends"))));

    public final ModeSetting quickAdd = add(new ModeSetting("Quick Add", "On", "Off"));
    public final BindSetting quickBind = add(new BindSetting("Add / Remove", quickKey));
    public final ModeSetting noDamage = add(new ModeSetting("No Friend Damage", "On", "Off"));
    public final ModeSetting protect = add(new ModeSetting("Protect Nicknames", "Off", "On"));
    public final ModeSetting aliasPrefix = add(new ModeSetting("Alias", "Friend", "Teammate", "Player"));
    public final ModeSetting ignoreEnemy = add(new ModeSetting("Ignore Enemy WP", "On", "Off"));
    public final ModeSetting highlight = add(new ModeSetting("Highlight", "On", "Off"));
    public final ModeSetting style = add(new ModeSetting("Style", "Outline", "Box", "Both"));
    public final ModeSetting accent = add(new ModeSetting("Accent", "Custom", "HUD Theme"));
    public final ColorSetting color = add(new ColorSetting("Color", 0x2DD4BF));
    public final SliderSetting opacity = add(new SliderSetting("Box Opacity", 0.1f, 1.0f, 0.6f));
    public final ModeSetting walls = add(new ModeSetting("Through Walls", "On", "Off"));
    public final ModeSetting tag = add(new ModeSetting("Friend Tag", "On", "Off"));
    public final ModeSetting shareWaypoints = add(new ModeSetting("Share Waypoints", "Off", "On"));
    public final ModeSetting shareCosmetics = add(new ModeSetting("Share Cosmetics", "Off", "On"));

    private final FriendSyncManager sync = new FriendSyncManager.Lan();
    private RenderType through;

    public Friends() {
        super("Friends", Category.UTILITIES);
        setEnabled(true);
        instance = this;
        aliasPrefix.visibleWhen(() -> protect.is("On"));
        quickBind.visibleWhen(() -> quickAdd.is("On"));
        color.visibleWhen(() -> accent.is("Custom"));
    }

    public static Friends instance() {
        return instance;
    }

    public FriendSyncManager sync() {
        return sync;
    }

    public boolean protectNames() {
        return isEnabled() && protect.is("On");
    }

    private int rgb() {
        return accent.is("Custom") ? color.get() : ClickGuiScreen.themeColor() & 0xFFFFFF;
    }

    /** true: Waypoints не должен вешать метку по этому нажатию. */
    public boolean blocksWaypoint(Entity target, String waypointKey) {
        if (!isEnabled() || !(target instanceof Player)) return false;
        if (ignoreEnemy.is("On") && FriendManager.isFriend(target)) return true;
        // общая клавиша: клик добавляет в друзья, с Shift ставит метку
        Minecraft mc = Minecraft.getInstance();
        return quickAdd.is("On") && quickBind.keyName().equals(waypointKey)
                && mc.player != null && !mc.player.isShiftKeyDown();
    }

    /** Для FriendGlowMixin. */
    public static boolean outlines(Entity entity) {
        Friends f = instance;
        if (f == null || !f.isEnabled() || !f.highlight.is("On") || f.style.is("Box")) return false;
        if (!entity.level().isClientSide() || !FriendManager.isFriend(entity)) return false;
        Minecraft mc = Minecraft.getInstance();
        return f.walls.is("On") || (mc.player != null && mc.player.hasLineOfSight(entity));
    }

    public static int outlineColor() {
        return instance.rgb();
    }

    /** Один раз из ModuleManager. */
    public void register(Waypoints waypoints) {
        FriendManager.register();

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            boolean pressed = false;
            while (quickKey.consumeClick()) pressed = true;
            if (pressed) quickToggle(mc);
            if (isEnabled() && ignoreEnemy.is("On") && !FriendManager.names().isEmpty()) {
                waypoints.removeFriendEnemies();
            }
            sync.tick(mc, this, waypoints);
        });

        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) ->
                level.isClientSide() && isEnabled() && noDamage.is("On") && FriendManager.isFriend(entity)
                        ? InteractionResult.FAIL : InteractionResult.PASS);

        registerBox();
        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT,
                Identifier.fromNamespaceAndPath("popavisuals", "friend_tags"), this::renderTags);
    }

    private void quickToggle(Minecraft mc) {
        if (!isEnabled() || !quickAdd.is("On") || mc.gui.screen() != null || mc.player == null) return;
        if (mc.player.isShiftKeyDown()) return;
        if (!(mc.hitResult instanceof EntityHitResult hit) || !(hit.getEntity() instanceof Player target)) return;
        String name = target.getScoreboardName();
        boolean removed = FriendManager.isFriend(name);
        if (removed) {
            String shown = FriendManager.displayName(name);
            FriendManager.remove(name);
            mc.player.sendSystemMessage(Component.literal("§d[Friends] §eУдалён: " + shown));
        } else if (FriendManager.add(name)) {
            mc.player.sendSystemMessage(Component.literal(
                    "§d[Friends] §aДобавлен: " + FriendManager.displayName(name)));
        }
    }

    // ---------- 3D-бокс ----------

    private void registerBox() {
        var normal = DepthStencilState.DEFAULT.depthTest();
        var always = normal;
        for (var op : normal.getDeclaringClass().getEnumConstants()) {
            if (op.name().startsWith("ALWAYS")) always = op;
        }
        RenderPipeline pipeline = RenderPipelines.register(
                RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
                        .withLocation(Identifier.fromNamespaceAndPath("popavisuals", "pipeline/friend_through"))
                        .withColorTargetState(new ColorTargetState(BlendFunction.LIGHTNING))
                        .withDepthStencilState(new DepthStencilState(always, false))
                        .withCull(false)
                        .build());
        through = RenderType.create("popavisuals_friend_through",
                RenderSetup.builder(pipeline).createRenderSetup());

        GlowRender glow = new GlowRender();
        LevelRenderEvents.COLLECT_SUBMITS.register(context -> {
            if (!isEnabled() || !highlight.is("On") || style.is("Outline")) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.level == null) return;
            Vec3 camera = context.levelState().cameraRenderState.pos;
            context.submitNodeCollector().submitCustomGeometry(context.poseStack(),
                    walls.is("On") ? through : GlowRender.TYPE,
                    (pose, buffer) -> boxes(mc, glow.begin(pose, buffer, camera, null)));
        });
    }

    private void boxes(Minecraft mc, GlowRender g) {
        if (mc.level == null) return;
        float partial = GlowRender.partialTick();
        int rgb = rgb();
        int fill = ((int) (opacity.get() * 60) << 24) | rgb;
        int line = ((int) (opacity.get() * 255) << 24) | rgb;
        for (Player p : mc.level.players()) {
            if (!FriendManager.isFriend(p) || p.isSpectator()) continue;
            AABB b = p.getBoundingBox().move(p.getPosition(partial).subtract(p.position())).inflate(0.05);
            Vec3[] v = new Vec3[8];
            // бит 0: x, бит 1: y, бит 2: z
            for (int i = 0; i < 8; i++) {
                v[i] = g.local(new Vec3((i & 1) == 0 ? b.minX : b.maxX,
                        (i & 2) == 0 ? b.minY : b.maxY,
                        (i & 4) == 0 ? b.minZ : b.maxZ));
            }
            int[][] faces = {{0, 1, 3, 2}, {4, 5, 7, 6}, {0, 1, 5, 4}, {2, 3, 7, 6}, {0, 2, 6, 4}, {1, 3, 7, 5}};
            for (int[] f : faces) g.quad(v[f[0]], fill, v[f[1]], fill, v[f[2]], fill, v[f[3]], fill);
            for (int i = 0; i < 8; i++) {
                for (int bit = 1; bit <= 4; bit <<= 1) {
                    if ((i & bit) == 0) {
                        g.neon(new Vec3[]{v[i], v[i | bit]}, new float[]{0.008f, 0.008f}, new int[]{line, line});
                    }
                }
            }
        }
    }

    // ---------- Метка Friend над головой ----------

    private void renderTags(GuiGraphicsExtractor g, DeltaTracker delta) {
        if (!isEnabled() || !tag.is("On")) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        CameraRenderState camera = mc.gameRenderer.gameRenderState().levelRenderState.cameraRenderState;
        Matrix4f matrix = new Matrix4f(camera.projectionMatrix).mul(camera.viewRotationMatrix);
        float partial = delta.getGameTimeDeltaPartialTick(false);
        float scale = (float) mc.getWindow().getGuiScale();
        float width = mc.getWindow().getWidth() / scale;
        float height = mc.getWindow().getHeight() / scale;
        int accentColor = 0xFF000000 | rgb();
        Vector4f clip = new Vector4f();

        for (Player p : mc.level.players()) {
            if (!FriendManager.isFriend(p) || p.isSpectator()) continue;
            if (walls.is("Off") && !mc.player.hasLineOfSight(p)) continue;
            Vec3 at = p.getPosition(partial).add(0, p.getBbHeight() + 0.8, 0);
            matrix.transform(clip.set((float) (at.x - camera.pos.x), (float) (at.y - camera.pos.y),
                    (float) (at.z - camera.pos.z), 1.0f));
            if (clip.w <= 0.05f) continue;
            int x = Math.round((clip.x / clip.w * 0.5f + 0.5f) * width);
            int y = Math.round((0.5f - clip.y / clip.w * 0.5f) * height);

            String label = FriendManager.displayName(p.getScoreboardName())
                    + " · " + Math.round(mc.player.distanceTo(p)) + "m";
            int w = mc.font.width(label) + 22;
            int left = x - w / 2;
            SmoothIconRenderer.roundedRect(g, left, y - 14, w, 14, 5, 0xB40F0F14);
            // значок человека
            SmoothIconRenderer.roundedRect(g, left + 7, y - 11, 4, 4, 2, accentColor);
            SmoothIconRenderer.roundedRect(g, left + 5, y - 6, 8, 4, 2, accentColor);
            g.text(mc.font, label, left + 17, y - 11, 0xFFFFFFFF, false);
        }
    }
}
