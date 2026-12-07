package sweetie.evaware.api.utils.render;

import lombok.experimental.UtilityClass;
import net.minecraft.client.util.math.MatrixStack;
import sweetie.evaware.api.utils.render.pipeline.EvaRenderer;

@UtilityClass
public class ScissorUtil {
    public void start(MatrixStack matrixStack, float x, float y, float width, float height) {
        matrixStack.push();
        EvaRenderer.getInstance().pushScissor(x, y, width, height);
    }

    public void stop(MatrixStack matrixStack) {
        EvaRenderer.getInstance().popScissor();
        matrixStack.pop();
    }
}
