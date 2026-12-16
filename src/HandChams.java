package com.example.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.QuadInstance;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.BlendFunction;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.DepthStencilState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.OrderedSubmitNodeCollector;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Chams / контур / свечение для рук и предметов от первого лица. */
public class HandChams extends Module {

    private static HandChams instance;

    private final ModeSetting renderMode;
    private final ModeSetting colorMode;
    private final ColorSetting primary;
    private final ColorSetting secondary;
    private final SliderSetting outlineWidth;
    private final SliderSetting fillAlpha;
    private final BooleanSetting hands;
    private final BooleanSetting items;

    public HandChams() {
        super("HandChams", Category.VISUALS);
        renderMode = add(new ModeSetting("Render Mode", "Outline + Fill", "Outline Only", "Chams / Glass", "Pulse Glow"));
        colorMode = add(new ModeSetting("Color Mode", "Static", "Gradient", "Astolfo", "Rainbow", "Client"));
        primary = add(new ColorSetting("Color", 0x7B61FF));
        secondary = add(new ColorSetting("Second Color", 0x38E0FF));
        outlineWidth = add(new SliderSetting("Outline Width", 0.5f, 8.0f, 2.0f));
        fillAlpha = add(new SliderSetting("Fill Alpha", 0.0f, 1.0f, 0.25f));
        hands = add(new BooleanSetting("Hands", true));
        items = add(new BooleanSetting("Items", true));

        primary.visibleWhen(() -> colorMode.is("Static") || colorMode.is("Gradient"));
        secondary.visibleWhen(() -> colorMode.is("Gradient"));
        outlineWidth.visibleWhen(() -> !renderMode.is("Chams / Glass"));
        fillAlpha.visibleWhen(() -> !renderMode.is("Outline Only"));
        Layer.values(); // регистрация пайплайнов при запуске, а не в первом кадре
        instance = this;
    }

    // ==========================================
    // Перехват отправки геометрии
    // ==========================================

    /** Вызывается из миксина: подменяет коллектор на время отрисовки одной руки. */
    public static SubmitNodeCollector wrap(SubmitNodeCollector collector, ItemStack stack) {
        HandChams module = instance;
        if (module == null || !module.isEnabled()) return collector;
        // Голая рука рисуется только с пустым слотом или картой
        boolean armVisible = stack.isEmpty() || stack.has(DataComponents.MAP_ID);
        return (SubmitNodeCollector) module.proxy(SubmitNodeCollector.class, collector, collector, armVisible);
    }

    private Object proxy(Class<?> type, Object target, SubmitNodeCollector root, boolean armVisible) {
        InvocationHandler handler = (self, method, args) -> {
            boolean replaced = args != null && method.getName().startsWith("submit")
                    && capture(method.getName(), args, root, armVisible);
            if (replaced) return null;

            Object result;
            try {
                result = method.invoke(target, args);
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
            if (method.getName().equals("order") && result instanceof OrderedSubmitNodeCollector) {
                return proxy(OrderedSubmitNodeCollector.class, result, root, armVisible);
            }
            return result;
        };
        return Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler);
    }

    /** @return true, если оригинал рисовать не нужно (режим Glass). */
    private boolean capture(String name, Object[] args, SubmitNodeCollector root, boolean armVisible) {
        PoseStack poseStack = null;
        Object quads = null;
        ModelPart part = null;
        for (Object arg : args) {
            if (arg instanceof PoseStack stack) poseStack = stack;
            else if (arg instanceof ModelPart modelPart) part = modelPart;
            else if (arg instanceof Model<?> model) part = model.root();
            else if (arg != null && arg.getClass().getSimpleName().equals("ItemQuads")) quads = arg;
        }
        if (poseStack == null) return false;

        Map<Identifier, Mesh> meshes = new HashMap<>();
        if (quads != null && name.equals("submitItem") && items.get()) {
            QuadInstance quadInstance = new QuadInstance();
            for (Object o : allQuads(quads)) {
                BakedQuad quad = (BakedQuad) o;
                Mesh mesh = meshes.computeIfAbsent(quad.materialInfo().sprite().atlasLocation(), k -> new Mesh());
                mesh.consumer().putBakedQuad(poseStack.last(), quad, quadInstance);
            }
        } else if (part != null && armVisible && hands.get()) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null) return false;
            Mesh mesh = meshes.computeIfAbsent(mc.player.getSkin().body().texturePath(), k -> new Mesh());
            part.render(poseStack, mesh.consumer(), 0xF000F0, OverlayTexture.NO_OVERLAY);
        }
        if (meshes.isEmpty()) return false;

        for (Map.Entry<Identifier, Mesh> entry : meshes.entrySet()) {
            draw(root, poseStack, entry.getKey(), entry.getValue().vertices);
        }
        return renderMode.is("Chams / Glass");
    }

    private static final Map<Class<?>, List<Field>> QUAD_FIELDS = new HashMap<>();

    /** ItemQuads хранит все квады и их подмножества; берём самый длинный список. */
    private static List<?> allQuads(Object itemQuads) {
        List<Field> fields = QUAD_FIELDS.computeIfAbsent(itemQuads.getClass(), type -> {
            List<Field> found = new ArrayList<>();
            for (Field field : type.getDeclaredFields()) {
                if (!Modifier.isStatic(field.getModifiers()) && List.class.isAssignableFrom(field.getType())) {
                    field.setAccessible(true);
                    found.add(field);
                }
            }
            return found;
        });
        List<?> best = List.of();
        for (Field field : fields) {
            try {
                List<?> list = (List<?>) field.get(itemQuads);
                if (list != null && list.size() > best.size()) best = list;
            } catch (IllegalAccessException ignored) {
                return List.of();
            }
        }
        return best;
    }

    // ==========================================
    // Сбор вершин
    // ==========================================

    /** x, y, z, u, v уже после всех трансформаций PoseStack. */
    private static final class Mesh {
        final List<float[]> vertices = new ArrayList<>();

        VertexConsumer consumer() {
            return (VertexConsumer) Proxy.newProxyInstance(VertexConsumer.class.getClassLoader(),
                    new Class<?>[]{VertexConsumer.class}, this::handle);
        }

        private Object handle(Object self, Method method, Object[] args) throws Throwable {
            if (method.isDefault()) return InvocationHandler.invokeDefault(self, method, args);
            if (method.getDeclaringClass() == Object.class) {
                return switch (method.getName()) {
                    case "hashCode" -> System.identityHashCode(self);
                    case "equals" -> self == args[0];
                    default -> "HandChamsMesh";
                };
            }
            if (method.getName().equals("addVertex") && args.length == 3) {
                vertices.add(new float[]{(float) args[0], (float) args[1], (float) args[2], 0, 0});
            } else if (method.getName().equals("setUv") && !vertices.isEmpty()) {
                float[] last = vertices.get(vertices.size() - 1);
                last[3] = (float) args[0];
                last[4] = (float) args[1];
            }
            return method.getReturnType().isInstance(self) ? self : null;
        }
    }

    // ==========================================
    // Отрисовка
    // ==========================================

    private void draw(SubmitNodeCollector root, PoseStack poseStack, Identifier texture, List<float[]> vertices) {
        double time = (System.currentTimeMillis() % 1_200_000L) / 1000.0;
        boolean pulsing = renderMode.is("Pulse Glow");
        float pulse = pulsing ? (float) (0.7 + 0.3 * Math.sin(time * 3.0)) : 1.0f;
        float width = outlineWidth.get() * (pulsing ? 0.6f + 0.6f * pulse : 1.0f);
        float fill = fillAlpha.get();

        // order(1): после оригинальной модели, чтобы тест глубины отсекал внутренность контура
        OrderedSubmitNodeCollector out = root.order(1);

        if (renderMode.is("Chams / Glass")) {
            pass(out, poseStack, Layer.GLASS, texture, vertices, 0.25f + 0.65f * fill, 0, 1);
            pass(out, poseStack, Layer.GLOW, texture, vertices, 0.05f + 0.45f * fill, 0, 1);
            return;
        }

        int directions = width > 2.0f ? 16 : 8;
        pass(out, poseStack, Layer.SOLID, texture, vertices, pulse, width, directions);
        float haloAlpha = (renderMode.is("Outline + Fill") ? 0.05f : 0.08f) * pulse;
        pass(out, poseStack, Layer.GLOW, texture, vertices, haloAlpha, width * 2.0f, directions);
        pass(out, poseStack, Layer.GLOW, texture, vertices, haloAlpha * 0.5f, width * 3.0f, directions);

        if (!renderMode.is("Outline Only") && fill > 0.0f) {
            pass(out, poseStack, pulsing ? Layer.GLOW : Layer.SOLID, texture, vertices, fill * pulse, 0, 1);
        }
    }

    /** widthPx задана для высоты экрана 1080 и масштабируется вместе с ней. */
    private void pass(OrderedSubmitNodeCollector out, PoseStack poseStack, Layer layer, Identifier texture,
                      List<float[]> vertices, float alpha, float widthPx, int directions) {
        int[] colors = new int[vertices.size()];
        for (int i = 0; i < colors.length; i++) {
            float[] v = vertices.get(i);
            // Фаза по расстоянию до камеры: перелив не прыгает при повороте головы
            float phase = (float) Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]) * 1.6f;
            colors[i] = color(phase, alpha);
        }
        int widthCode = Math.round(widthPx * 2.0f / 1080.0f * 2000.0f);

        out.submitCustomGeometry(poseStack, layer.type(texture), (pose, buffer) -> {
            for (int d = 0; d < directions; d++) {
                int direction = d * (16 / directions);
                for (int i = 0; i < colors.length; i++) {
                    float[] v = vertices.get(i);
                    buffer.addVertex(v[0], v[1], v[2])
                            .setUv(v[3] + 2 * direction, v[4] + 2 * widthCode)
                            .setColor(colors[i]);
                }
            }
        });
    }

    private int color(float phase, float alpha) {
        double time = (System.currentTimeMillis() % 1_200_000L) / 1000.0;
        float flow = (float) ((phase + time * 0.25) % 1.0);
        int rgb = modeRgb(colorMode.get(), primary.get(), secondary.get(), flow);
        return GlowRender.fade(0xFF000000 | (rgb & 0xFFFFFF), alpha);
    }

    // ==========================================
    // Пайплайны
    // ==========================================

    private enum Layer {
        SOLID("solid", "core/handchams", BlendFunction.TRANSLUCENT, false),
        GLOW("glow", "core/handchams", BlendFunction.LIGHTNING, false),
        GLASS("glass", "core/handchams_glass", BlendFunction.TRANSLUCENT, true);

        private final String id;
        private final RenderPipeline pipeline;
        private final Map<Identifier, RenderType> types = new HashMap<>();

        Layer(String id, String fragment, BlendFunction blend, boolean depthWrite) {
            this.id = id;
            this.pipeline = RenderPipelines.register(RenderPipeline.builder()
                    .withLocation(Identifier.fromNamespaceAndPath("popavisuals", "pipeline/handchams_" + id))
                    .withVertexShader(Identifier.fromNamespaceAndPath("popavisuals", "core/handchams"))
                    .withFragmentShader(Identifier.fromNamespaceAndPath("popavisuals", fragment))
                    .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                    .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                    .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
                    .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
                    .withPrimitiveTopology(PrimitiveTopology.QUADS)
                    .withColorTargetState(new ColorTargetState(blend))
                    .withDepthStencilState(new DepthStencilState(DepthStencilState.DEFAULT.depthTest(), depthWrite))
                    .withCull(false)
                    .build());
        }

        RenderType type(Identifier texture) {
            return types.computeIfAbsent(texture, t -> RenderType.create("popavisuals_handchams_" + id,
                    RenderSetup.builder(pipeline).withTexture("Sampler0", t).createRenderSetup()));
        }
    }
}
