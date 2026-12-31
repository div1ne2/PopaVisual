package com.example.client;

import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.BindGroupLayout;
import com.mojang.renderpearl.api.pipeline.ColorTargetState;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.UniformType;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;

import java.util.Optional;

/** Dual Kawase: один расчёт за кадр, все стеклянные панели читают одну текстуру. */
public final class GlassBlur {

    public static final Identifier TEXTURE = id("glass/blurred");

    private static final int LEVELS = 4;
    private static final GpuTexture[] TEXTURES = new GpuTexture[LEVELS];
    private static final GpuTextureView[] VIEWS = new GpuTextureView[LEVELS];
    private static final RenderPipeline DOWN = pipeline("glass_down");
    private static final RenderPipeline UP = pipeline("glass_up");

    private static Output output;
    private static int width, height;
    private static boolean requested;

    private GlassBlur() {}

    /** Вызывается при старте, чтобы пайплайны попали в список до загрузки ресурсов. */
    public static void init() {}

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("popavisuals", path);
    }

    private static RenderPipeline pipeline(String fragment) {
        return RenderPipelines.register(RenderPipeline.builder()
                .withLocation(id("pipeline/" + fragment))
                .withVertexShader(id("core/glass_blur"))
                .withFragmentShader(id("core/" + fragment))
                .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
                .withColorTargetState(new ColorTargetState(Optional.empty(), GpuFormat.RGBA8_UNORM, 0xFFFFFFFF))
                .withBindGroupLayout(BindGroupLayout.builder()
                        .withUniform("InSampler", UniformType.COMBINED_IMAGE_SAMPLER)
                        .build())
                .build());
    }

    /** Фаза extract: готовит текстуры нужного размера и заказывает блюр на этот кадр. */
    static void request() {
        Window window = Minecraft.getInstance().getWindow();
        int w = Math.max(16, window.getWidth());
        int h = Math.max(16, window.getHeight());
        if (w != width || h != height) resize(w, h);
        requested = true;
    }

    private static void resize(int w, int h) {
        width = w;
        height = h;
        int usage = GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_RENDER_ATTACHMENT;
        for (int i = 0; i < LEVELS; i++) {
            if (VIEWS[i] != null) {
                VIEWS[i].close();
                TEXTURES[i].close();
            }
            TEXTURES[i] = RenderSystem.getDevice().createTexture("popavisuals_glass_" + i, usage,
                    GpuFormat.RGBA8_UNORM, Math.max(1, w >> (i + 1)), Math.max(1, h >> (i + 1)), 1, 1);
            VIEWS[i] = RenderSystem.getDevice().createTextureView(TEXTURES[i]);
        }
        if (output == null) {
            output = new Output();
            output.set(TEXTURES[0], VIEWS[0]);
            Minecraft.getInstance().getTextureManager().register(TEXTURE, output);
        } else {
            output.set(TEXTURES[0], VIEWS[0]);
        }
    }

    /** Из GlassBlurMixin: мир уже нарисован, GUI ещё нет. */
    public static void process() {
        if (!requested) return;
        requested = false;
        float strength = InterfaceModule.blur();
        if (strength <= 0.0f) return;

        int levels = strength < 6 ? 2 : strength < 13 ? 3 : 4;
        int firstVertex = Math.round(strength) * 3;
        CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
        GpuTextureView source = Minecraft.getInstance().gameRenderer.mainRenderTarget().getColorTextureView();

        for (int i = 0; i < levels; i++) {
            pass(encoder, DOWN, source, VIEWS[i], firstVertex);
            source = VIEWS[i];
        }
        for (int i = levels - 2; i >= 0; i--) {
            pass(encoder, UP, source, VIEWS[i], firstVertex);
            source = VIEWS[i];
        }
    }

    private static void pass(CommandEncoder encoder, RenderPipeline pipeline,
                             GpuTextureView from, GpuTextureView to, int firstVertex) {
        GpuSampler sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        try (RenderPass pass = encoder.createRenderPass(() -> "PopaVisuals glass blur", to, Optional.empty())) {
            pass.setPipeline(RenderSystem.getCompiledPipeline(pipeline));
            pass.setUniform("InSampler", from, sampler);
            pass.draw(3, 1, firstVertex, 0);
        }
    }

    private static final class Output extends AbstractTexture {
        void set(GpuTexture newTexture, GpuTextureView newView) {
            this.texture = newTexture;
            this.textureView = newView;
            this.sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        }

        @Override
        public void close() {
            // ресурсами владеет GlassBlur
        }
    }
}
