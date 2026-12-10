package sweetie.evaware.api.utils.render.pipeline;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.vertex.VertexFormat;
import lombok.experimental.UtilityClass;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import sweetie.evaware.api.system.backend.ClientInfo;

@UtilityClass
public class EvaPipelines {
    public final String UBO = "EvaParams";

    public final RenderPipeline RECT = RenderPipelines.register(gui("rect", "rect/rect", VertexFormats.POSITION_COLOR).build());
    public final RenderPipeline GRADIENT_RECT = RenderPipelines.register(gui("gradient_rect", "rect/gradient_rect", VertexFormats.POSITION_COLOR).build());
    public final RenderPipeline TEXTURE_RECT = RenderPipelines.register(gui("texture_rect", "rect/texture_rect", VertexFormats.POSITION_TEXTURE_COLOR).withSampler("Sampler0").build());
    public final RenderPipeline BLURRED_RECT = RenderPipelines.register(gui("blurred_rect", "rect/blurred_rect", VertexFormats.POSITION_TEXTURE_COLOR).withSampler("Sampler0").build());
    public final RenderPipeline TEXT = RenderPipelines.register(gui("text", "text", VertexFormats.POSITION_TEXTURE_COLOR).withSampler("Sampler0").build());

    public final RenderPipeline BLUR_DOWNSCALE = fullscreen("blur_downscale", "post/blur/downscale");
    public final RenderPipeline BLUR_UPSCALE = fullscreen("blur_upscale", "post/blur/upscale");
    public final RenderPipeline MOTION_BLUR = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.POST_EFFECT_PROCESSOR_SNIPPET)
            .withLocation(id("pipeline/motion_blur"))
            .withVertexShader(Identifier.ofVanilla("core/screenquad"))
            .withFragmentShader(shader("post/motionblur/motion_blur"))
            .withSampler("MainSampler")
            .withSampler("MainDepthSampler")
            .withUniform(UBO, UniformType.UNIFORM_BUFFER)
            .build());

    public final RenderPipeline SKY_SHADER = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.POST_EFFECT_PROCESSOR_SNIPPET)
            .withLocation(id("pipeline/sky_shader"))
            .withVertexShader(Identifier.ofVanilla("core/screenquad"))
            .withFragmentShader(shader("post/sky/sky"))
            .withSampler("SkySampler")
            .withSampler("MainDepthSampler")
            .withBlend(BlendFunction.TRANSLUCENT)
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
            .withDepthWrite(false)
            .withUniform(UBO, UniformType.UNIFORM_BUFFER)
            .build());

    public void register() {
    }

    private RenderPipeline.Builder gui(String name, String shader, VertexFormat format) {
        return RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
                .withLocation(id("pipeline/" + name))
                .withVertexShader(shader(shader))
                .withFragmentShader(shader(shader))
                .withUniform(UBO, UniformType.UNIFORM_BUFFER)
                .withBlend(BlendFunction.TRANSLUCENT)
                .withCull(false)
                .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
                .withDepthWrite(false)
                .withVertexFormat(format, VertexFormat.DrawMode.QUADS);
    }

    private RenderPipeline fullscreen(String name, String shader) {
        return RenderPipelines.register(RenderPipeline.builder(RenderPipelines.POST_EFFECT_PROCESSOR_SNIPPET)
                .withLocation(id("pipeline/" + name))
                .withVertexShader(Identifier.ofVanilla("core/screenquad"))
                .withFragmentShader(shader(shader))
                .withSampler("InSampler")
                .withUniform(UBO, UniformType.UNIFORM_BUFFER)
                .build());
    }

    private Identifier shader(String path) {
        return Identifier.of(ClientInfo.MOD_ID, "core/" + path);
    }

    private Identifier id(String path) {
        return Identifier.of(ClientInfo.MOD_ID, path);
    }
}
