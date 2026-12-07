package sweetie.evaware.api.utils.render;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import lombok.experimental.UtilityClass;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.util.math.MatrixStack;
import sweetie.evaware.api.event.Listener;
import sweetie.evaware.api.event.events.other.FramebufferResizeEvent;
import sweetie.evaware.api.system.interfaces.QuickImports;
import sweetie.evaware.api.utils.framelimiter.FrameLimiter;
import sweetie.evaware.api.utils.render.pipeline.EvaPipelines;
import sweetie.evaware.api.utils.render.pipeline.EvaRenderer;
import sweetie.evaware.api.utils.render.pipeline.EvaTextures;
import sweetie.evaware.api.utils.render.pipeline.EvaUniform;
import sweetie.evaware.client.features.modules.render.InterfaceModule;

import java.util.ArrayList;
import java.util.List;

@UtilityClass
public class KawaseBlurProgram implements QuickImports {
    private final int blurPasses = InterfaceModule.getPasses();

    public final List<SimpleFramebuffer> fbos = new ArrayList<>();

    private boolean init = false;
    private final FrameLimiter f = new FrameLimiter(false);

    public void load() {
        if (!init) {
            recreate();
            init = true;
        }

        FramebufferResizeEvent.getInstance().subscribe(new Listener<>(event -> recreate()));
    }

    public void recreate() {
        if (mc.getWindow() == null) return;

        fbos.forEach(Framebuffer::delete);
        fbos.clear();

        for (int i = 0; i <= InterfaceModule.getPasses(); i++) {
            fbos.add(createFbo());
        }
    }

    public void render(MatrixStack matrixStack) {
        if (InterfaceModule.getGlassy() == 1f || fbos.isEmpty()) return;

        f.execute(40, () -> {
            int actualPasses = Math.max(fbos.size() - 1, 1);

            applyBlurPass(EvaPipelines.BLUR_DOWNSCALE, mc.getFramebuffer(), fbos.getFirst(), 0);

            for (int i = 0; i < actualPasses; i++) {
                applyBlurPass(EvaPipelines.BLUR_DOWNSCALE, fbos.get(i), fbos.get(i + 1), i + 1);
            }

            for (int i = actualPasses; i > 0; i--) {
                applyBlurPass(EvaPipelines.BLUR_UPSCALE, fbos.get(i), fbos.get(i - 1), i);
            }
        });
    }

    private void applyBlurPass(RenderPipeline pipeline, Framebuffer source, Framebuffer destination, int pass) {
        EvaRenderer.getInstance().fullscreen(pipeline, destination, source.getColorAttachmentView(), EvaTextures.sampler(), EvaUniform.of(
                0f, 0f, 0f, 0f,
                0.5f / source.textureWidth, 0.5f / source.textureHeight, InterfaceModule.getOffset() * (pass / (float) blurPasses), 0f
        ));
    }

    private SimpleFramebuffer createFbo() {
        return new SimpleFramebuffer("EvaWare Blur", mc.getWindow().getFramebufferWidth(), mc.getWindow().getFramebufferHeight(), false);
    }
}
