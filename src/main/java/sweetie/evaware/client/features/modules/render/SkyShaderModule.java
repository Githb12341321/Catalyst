package sweetie.evaware.client.features.modules.render;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTextureView;
import lombok.Getter;
import net.minecraft.block.enums.CameraSubmersionType;
import net.minecraft.client.gl.DynamicUniformStorage;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.util.Identifier;
import net.minecraft.world.World;
import net.minecraft.world.dimension.DimensionType;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import sweetie.evaware.api.event.Listener;
import sweetie.evaware.api.event.events.render.Render3DEvent;
import sweetie.evaware.api.module.Category;
import sweetie.evaware.api.module.Module;
import sweetie.evaware.api.module.ModuleRegister;
import sweetie.evaware.api.module.setting.ModeSetting;
import sweetie.evaware.api.module.setting.SliderSetting;
import sweetie.evaware.api.system.files.FileUtil;
import sweetie.evaware.api.utils.render.pipeline.EvaPipelines;
import sweetie.evaware.api.utils.render.pipeline.EvaSkyUniform;
import sweetie.evaware.api.utils.render.pipeline.EvaTextures;

import java.util.OptionalDouble;
import java.util.OptionalInt;

/**
 * Replaces the overworld sky with an animated equirectangular panorama.
 * The full-screen pass runs after the world is drawn and only writes where
 * the depth buffer is still at the far plane, so terrain and clouds stay
 * untouched.
 */
@ModuleRegister(name = "Sky Shader", category = Category.RENDER)
public class SkyShaderModule extends Module {
    @Getter private static final SkyShaderModule instance = new SkyShaderModule();

    private final ModeSetting mode = new ModeSetting("Mode")
            .value("Galaxy")
            .values("Galaxy", "Sunset", "Aurora");
    private final SliderSetting speed = new SliderSetting("Speed")
            .value(0.35f).range(0f, 2f).step(0.05f);
    private final SliderSetting rotation = new SliderSetting("Rotation")
            .value(0f).range(0f, 360f).step(5f);
    private final SliderSetting brightness = new SliderSetting("Brightness")
            .value(1f).range(0.2f, 1.8f).step(0.05f);
    private final SliderSetting opacity = new SliderSetting("Opacity")
            .value(1f).range(0.3f, 1f).step(0.05f);

    private final Matrix4f projection = new Matrix4f();
    private final Matrix4f view = new Matrix4f();

    private @Nullable DynamicUniformStorage<EvaSkyUniform> uniforms;
    private boolean hasFrame;
    private long startNanos = System.nanoTime();

    public SkyShaderModule() {
        addSettings(mode, speed, rotation, brightness, opacity);

        Render3DEvent.getInstance().subscribe(new Listener<>(event -> render()));
    }

    /**
     * Called from the world renderer before the frame is drawn, while the
     * camera matrices for this frame are known.
     */
    public void captureFrame(Matrix4f view, Matrix4f projection) {
        this.view.set(view);
        this.projection.set(projection);
        this.hasFrame = true;
    }

    @Override
    public void onEnable() {
        startNanos = System.nanoTime();
        hasFrame = false;
    }

    @Override
    public void onEvent() {
    }

    private int debugCalls;
    private int debugDrawn;

    private void render() {
        debugCalls++;
        if (debugCalls % 120 == 0) {
            var cam = mc.gameRenderer.getCamera();
            System.out.println("[SkyDebug] calls=" + debugCalls + " drawn=" + debugDrawn
                    + " enabled=" + isEnabled() + " hasFrame=" + hasFrame
                    + " world=" + (mc.world != null)
                    + " dim=" + (mc.world == null ? "-" : mc.world.getRegistryKey().getValue())
                    + " skybox=" + (mc.world == null ? "-" : mc.world.getDimension().skybox())
                    + " submersion=" + (cam == null ? "-" : cam.getSubmersionType())
                    + " depthAtt=" + (mc.getFramebuffer() != null && mc.getFramebuffer().useDepthAttachment));
        }
        if (!isEnabled() || !hasFrame) return;
        if (mc.world == null || mc.player == null) return;
        if (mc.world.getRegistryKey() != World.OVERWORLD) return;
        if (mc.world.getDimension().skybox() != DimensionType.Skybox.OVERWORLD) return;

        var camera = mc.gameRenderer.getCamera();
        if (!camera.isReady() || camera.getSubmersionType() != CameraSubmersionType.NONE) return;

        Framebuffer main = mc.getFramebuffer();
        if (main == null || !main.useDepthAttachment) return;

        GpuTextureView skyTexture = EvaTextures.view(texture());
        if (skyTexture == null) return;
        debugDrawn++;

        if (uniforms == null) {
            uniforms = new DynamicUniformStorage<>("Offline Sky Shader", EvaSkyUniform.SIZE, 2);
        }

        float seconds = (System.nanoTime() - startNanos) / 1_000_000_000.0f;
        GpuBufferSlice slice = uniforms.write(new EvaSkyUniform(
                new Matrix4f(projection).invert(),
                new Matrix4f(view).invert(),
                seconds,
                (float) Math.toRadians(rotation.getValue()),
                brightness.getValue(),
                opacity.getValue()
        ));

        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder()
                .createRenderPass(() -> "Offline Sky Shader", main.getColorAttachmentView(),
                        OptionalInt.empty(), null, OptionalDouble.empty())) {
            pass.setPipeline(EvaPipelines.SKY_SHADER);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform(EvaPipelines.UBO, slice);
            pass.bindTexture("SkySampler", skyTexture, EvaTextures.repeated());
            pass.bindTexture("MainDepthSampler", main.getDepthAttachmentView(), EvaTextures.nearest());
            pass.draw(0, 3);
        } finally {
            uniforms.clear();
        }
        if (debugDrawn <= 3) {
            System.out.println("[SkyDebug] drew pass #" + debugDrawn + " tex=" + texture() + " opacity=" + opacity.getValue());
        }
    }

    private Identifier texture() {
        String name = switch (mode.getValue()) {
            case "Sunset" -> "sunset";
            case "Aurora" -> "aurora";
            default -> "galaxy";
        };
        return FileUtil.getImage("sky/" + name);
    }
}
