package sweetie.evaware.api.utils.render.pipeline;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.buffers.Std140SizeCalculator;
import net.minecraft.client.gl.DynamicUniformStorage;
import org.joml.Matrix4f;

import java.nio.ByteBuffer;

public record EvaSkyUniform(Matrix4f invProjection, Matrix4f invView,
                            float time, float rotation, float brightness, float opacity) implements DynamicUniformStorage.Uploadable {
    public static final int SIZE = new Std140SizeCalculator()
            .putMat4f().putMat4f().putVec4()
            .get();

    @Override
    public void write(ByteBuffer buffer) {
        Std140Builder.intoBuffer(buffer)
                .putMat4f(invProjection)
                .putMat4f(invView)
                .putVec4(time, rotation, brightness, opacity);
    }
}
