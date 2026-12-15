package sweetie.evaware.api.utils.render.pipeline;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTextureView;
import lombok.experimental.UtilityClass;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.GpuSampler;
import net.minecraft.util.Identifier;

@UtilityClass
public class EvaTextures {
    public GpuTextureView view(Identifier texture) {
        return MinecraftClient.getInstance().getTextureManager().getTexture(texture).getGlTextureView();
    }

    public GpuSampler sampler() {
        return RenderSystem.getSamplerCache().get(FilterMode.LINEAR, true);
    }

    /**
     * Linear sampling without mipmaps. Required for single-level dynamic textures
     * (album covers, downloaded art) which do not have a mip chain to sample.
     */
    public GpuSampler samplerNoMipmap() {
        return RenderSystem.getSamplerCache().get(FilterMode.LINEAR, false);
    }

    public GpuSampler nearest() {
        return RenderSystem.getSamplerCache().get(FilterMode.NEAREST, true);
    }

    public GpuSampler repeated() {
        return RenderSystem.getSamplerCache().getRepeated(FilterMode.LINEAR, true);
    }
}
