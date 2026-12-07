package sweetie.evaware.api.utils.render.pipeline;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.vertex.VertexFormat;
import lombok.experimental.UtilityClass;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderSetup;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;
import sweetie.evaware.api.system.backend.ClientInfo;

import java.util.function.Function;

@UtilityClass
public class EvaLayers {
    private final RenderPipeline LINES_PIPELINE = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.RENDERTYPE_LINES_SNIPPET)
            .withLocation(id("pipeline/esp_lines"))
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
            .withDepthWrite(false)
            .build());

    private final RenderPipeline QUADS_PIPELINE = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.POSITION_COLOR_SNIPPET)
            .withLocation(id("pipeline/esp_quads"))
            .withCull(false)
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
            .withDepthWrite(false)
            .build());

    private final RenderPipeline TEXTURED_PIPELINE = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.TRANSFORMS_AND_PROJECTION_SNIPPET)
            .withLocation(id("pipeline/esp_textured"))
            .withVertexShader(Identifier.ofVanilla("core/position_tex_color"))
            .withFragmentShader(Identifier.ofVanilla("core/position_tex_color"))
            .withSampler("Sampler0")
            .withBlend(BlendFunction.LIGHTNING)
            .withCull(false)
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
            .withDepthWrite(false)
            .withVertexFormat(VertexFormats.POSITION_TEXTURE_COLOR, VertexFormat.DrawMode.QUADS)
            .build());

    private final RenderPipeline DEBUG_LINES_PIPELINE = RenderPipelines.register(RenderPipeline.builder(RenderPipelines.POSITION_COLOR_SNIPPET)
            .withLocation(id("pipeline/esp_debug_lines"))
            .withVertexFormat(VertexFormats.POSITION_COLOR, VertexFormat.DrawMode.DEBUG_LINES)
            .withCull(false)
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
            .withDepthWrite(false)
            .build());

    public final RenderLayer LINES = RenderLayer.of("evaware_esp_lines", RenderSetup.builder(LINES_PIPELINE).translucent().build());
    public final RenderLayer QUADS = RenderLayer.of("evaware_esp_quads", RenderSetup.builder(QUADS_PIPELINE).translucent().build());
    public final RenderLayer DEBUG_LINES = RenderLayer.of("evaware_debug_lines", RenderSetup.builder(DEBUG_LINES_PIPELINE).translucent().build());

    private final Function<Identifier, RenderLayer> TEXTURED = Util.memoize(texture ->
            RenderLayer.of("evaware_esp_textured", RenderSetup.builder(TEXTURED_PIPELINE).texture("Sampler0", texture).translucent().build()));

    public void register() {
    }

    public RenderLayer textured(Identifier texture) {
        return TEXTURED.apply(texture);
    }

    private Identifier id(String path) {
        return Identifier.of(ClientInfo.MOD_ID, path);
    }
}
