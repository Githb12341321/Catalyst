package sweetie.evaware.inject.render;

import com.mojang.blaze3d.buffers.GpuBufferSlice;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.state.WorldRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.util.memory.ObjectAllocator;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import sweetie.evaware.client.features.modules.render.motionblur.MotionBlurModule;
import sweetie.evaware.client.features.modules.render.SkyShaderModule;
import sweetie.evaware.client.features.modules.render.KillEffectsModule;
import sweetie.evaware.api.system.backend.HookGate;

@Mixin(WorldRenderer.class)
public class MixinLevelRenderer {
    @Inject(method = "pushEntityRenders", at = @At("TAIL"))
    private void renderMoggCopies(MatrixStack matrices, WorldRenderState state,
                                  OrderedRenderCommandQueue queue, CallbackInfo ci) {
        if (!HookGate.hidden()) KillEffectsModule.getInstance().submitMoggCopies(matrices, state, queue);
    }

    @Unique private Matrix4f prevModelView = new Matrix4f();
    @Unique private Matrix4f prevProjection = new Matrix4f();
    @Unique private Vector3f prevCameraPos = new Vector3f();

    @Inject(method = "render", at = @At("HEAD"))
    private void setMatrices(ObjectAllocator allocator, RenderTickCounter tickCounter, boolean renderBlockOutline, Camera camera, Matrix4f positionMatrix, Matrix4f basicProjectionMatrix, Matrix4f projectionMatrix, GpuBufferSlice fogBuffer, Vector4f fogColor, boolean renderSky, CallbackInfo ci) {
        MotionBlurModule.getInstance().shader.setFrameMotionBlur(positionMatrix, prevModelView, basicProjectionMatrix, prevProjection, cameraPos(camera), prevCameraPos);
        SkyShaderModule.getInstance().captureFrame(positionMatrix, basicProjectionMatrix);
    }

    @Inject(method = "renderClouds", at = @At("HEAD"), cancellable = true)
    private void hideCloudsWithSkyShader(CallbackInfo ci) {
        if (SkyShaderModule.getInstance().isEnabled()) ci.cancel();
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void setOldMatrices(ObjectAllocator allocator, RenderTickCounter tickCounter, boolean renderBlockOutline, Camera camera, Matrix4f positionMatrix, Matrix4f basicProjectionMatrix, Matrix4f projectionMatrix, GpuBufferSlice fogBuffer, Vector4f fogColor, boolean renderSky, CallbackInfo ci) {
        prevModelView = new Matrix4f(positionMatrix);
        prevProjection = new Matrix4f(basicProjectionMatrix);
        prevCameraPos = cameraPos(camera);
    }

    @Unique
    private Vector3f cameraPos(Camera camera) {
        return new Vector3f(
                (float) (camera.getCameraPos().x % 30000f),
                (float) (camera.getCameraPos().y % 30000f),
                (float) (camera.getCameraPos().z % 30000f)
        );
    }
}
