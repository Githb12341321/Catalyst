package sweetie.evaware.api.utils.render.pipeline;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.RenderSetup;
import net.minecraft.util.Identifier;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.WeakHashMap;

/** Preserve each skin/armor material while allowing its vertex alpha to fade. */
public final class GhostLayers {
    private static final Map<RenderLayer, RenderLayer> LAYERS = new WeakHashMap<>();
    private static final Map<RenderPipeline, RenderPipeline> PIPELINES = new IdentityHashMap<>();

    private GhostLayers() {}

    public static RenderLayer translucent(RenderLayer source) {
        return LAYERS.computeIfAbsent(source, layer -> {
            RenderSetup setup = layer.renderSetup;
            var builder = RenderSetup.builder(PIPELINES.computeIfAbsent(layer.getRenderPipeline(), GhostLayers::pipeline))
                    .translucent().expectedBufferSize(layer.getExpectedBufferSize())
                    .layeringTransform(setup.layeringTransform).outputTarget(setup.outputTarget)
                    .textureTransform(setup.textureTransform).outlineMode(RenderSetup.OutlineMode.NONE);
            setup.textures.forEach((name, texture) -> builder.texture(name, texture.location(), texture.sampler()));
            if (setup.useLightmap) builder.useLightmap();
            if (setup.useOverlay) builder.useOverlay();
            return RenderLayer.of("mogg_ghost", builder.build());
        });
    }

    private static RenderPipeline pipeline(RenderPipeline source) {
        var id = source.getLocation();
        var builder = RenderPipeline.builder()
                .withLocation(Identifier.of("catalyst", "mogg/" + id.getNamespace() + "/" + id.getPath()))
                .withVertexShader(source.getVertexShader()).withFragmentShader(source.getFragmentShader())
                .withVertexFormat(source.getVertexFormat(), source.getVertexFormatMode())
                .withDepthTestFunction(source.getDepthTestFunction()).withDepthWrite(false)
                .withPolygonMode(source.getPolygonMode()).withCull(source.isCull())
                .withColorLogic(source.getColorLogic()).withColorWrite(source.isWriteColor(), source.isWriteAlpha())
                .withDepthBias(source.getDepthBiasScaleFactor(), source.getDepthBiasConstant())
                .withBlend(BlendFunction.TRANSLUCENT);
        source.getShaderDefines().flags().forEach(builder::withShaderDefine);
        source.getShaderDefines().values().forEach((name, value) -> {
            // A cutout threshold of .1 would make a fading skin abruptly vanish.
            if (name.equals("ALPHA_CUTOUT")) builder.withShaderDefine(name, .001f);
            else {
                try { builder.withShaderDefine(name, Integer.parseInt(value)); }
                catch (NumberFormatException ignored) { builder.withShaderDefine(name, Float.parseFloat(value)); }
            }
        });
        source.getSamplers().forEach(builder::withSampler);
        source.getUniforms().forEach(uniform -> {
            if (uniform.textureFormat() == null) builder.withUniform(uniform.name(), uniform.type());
            else builder.withUniform(uniform.name(), uniform.type(), uniform.textureFormat());
        });
        return RenderPipelines.register(builder.build());
    }
}
