package sweetie.evaware.client.features.modules.render.motionblur;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.DynamicUniformStorage;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.SimpleFramebuffer;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.jetbrains.annotations.Nullable;
import sweetie.evaware.api.event.Listener;
import sweetie.evaware.api.event.events.render.Render3DEvent;
import sweetie.evaware.api.utils.other.TextUtil;
import sweetie.evaware.api.utils.render.pipeline.EvaMotionBlurUniform;
import sweetie.evaware.api.utils.render.pipeline.EvaPipelines;
import sweetie.evaware.api.utils.render.pipeline.EvaTextures;

import java.util.OptionalDouble;
import java.util.OptionalInt;

public class ShaderMotionBlur {
    private final MotionBlurModule config;

    private @Nullable DynamicUniformStorage<EvaMotionBlurUniform> uniforms;
    private @Nullable SimpleFramebuffer target;

    private final Matrix4f mvInverse = new Matrix4f();
    private final Matrix4f projInverse = new Matrix4f();
    private final Matrix4f prevModelView = new Matrix4f();
    private final Matrix4f prevProjection = new Matrix4f();
    private final Vector3f cameraPos = new Vector3f();
    private final Vector3f prevCameraPos = new Vector3f();

    private long lastNano;
    private float currentFPS = 0.0f;
    private float strength = 0.0f;

    public ShaderMotionBlur(MotionBlurModule config) {
        this.config = config;
    }

    public void registerShaderCallbacks() {
        Render3DEvent.getInstance().subscribe(new Listener<>(-1, event -> {
            long now = System.nanoTime();
            float deltaTime = (now - lastNano) / 1_000_000_000.0f;
            lastNano = now;

            currentFPS = (deltaTime > 0 && deltaTime < 1.0f) ? 1.0f / deltaTime : 0.0f;

            if (shouldRenderMotionBlur()) {
                applyMotionBlur();
            }
        }));
    }

    private boolean shouldRenderMotionBlur() {
        if (config.strength.getValue() == 0 || !config.isEnabled()) {
            return false;
        }
        if (FabricLoader.getInstance().isModLoaded("iris")) {
            TextUtil.sendMessage("Не могу нах включить, потому что Iris стоит!");
            config.setEnabled(false);
            return false;
        }

        return true;
    }

    private void applyMotionBlur() {
        MinecraftClient client = MinecraftClient.getInstance();
        Framebuffer main = client.getFramebuffer();

        MonitorInfoProvider.updateDisplayInfo();
        int displayRefreshRate = MonitorInfoProvider.getRefreshRate();

        float baseStrength = config.strength.getValue();
        strength = baseStrength;
        if (config.useRRC.getValue()) {
            float fpsOverRefresh = (displayRefreshRate > 0) ? currentFPS / displayRefreshRate : 1.0f;
            strength = baseStrength * Math.max(fpsOverRefresh, 1.0f);
        }

        int samples = getSampleAmountForFPS(currentFPS);

        if (uniforms == null) uniforms = new DynamicUniformStorage<>("EvaWare MotionBlur", EvaMotionBlurUniform.SIZE, 2);
        if (target == null || target.textureWidth != main.textureWidth || target.textureHeight != main.textureHeight) {
            if (target != null) target.delete();
            target = new SimpleFramebuffer("EvaWare MotionBlur", main.textureWidth, main.textureHeight, false);
        }

        GpuBufferSlice slice = uniforms.write(new EvaMotionBlurUniform(
                mvInverse, projInverse, prevModelView, prevProjection,
                cameraPos, prevCameraPos,
                main.textureWidth, main.textureHeight, MotionBlurModule.BlurAlgorithm.BACKWARDS.ordinal(),
                strength, 1.0f / samples, samples, samples / 2f
        ));

        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "EvaWare MotionBlur", target.getColorAttachmentView(), OptionalInt.empty(), null, OptionalDouble.empty())) {
            pass.setPipeline(EvaPipelines.MOTION_BLUR);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform(EvaPipelines.UBO, slice);
            pass.bindTexture("MainSampler", main.getColorAttachmentView(), EvaTextures.sampler());
            pass.bindTexture("MainDepthSampler", main.getDepthAttachmentView(), EvaTextures.nearest());
            pass.draw(0, 3);
        }

        target.drawBlit(main.getColorAttachmentView());
        uniforms.clear();
    }

    private int getSampleAmountForFPS(float fps) {
        if (fps > 360) return 8;
        else if (fps > 120) return 10;
        else if (fps > 60) return 12;
        else return 20;
    }

    public void setFrameMotionBlur(Matrix4f modelView, Matrix4f previousModelView, Matrix4f projection, Matrix4f previousProjection, Vector3f camera, Vector3f previousCamera) {
        mvInverse.set(modelView).invert();
        projInverse.set(projection).invert();
        prevModelView.set(previousModelView);
        prevProjection.set(previousProjection);
        cameraPos.set(camera);
        prevCameraPos.set(previousCamera);
    }

    public void updateBlurStrength(float value) {
        strength = value;
    }
}
