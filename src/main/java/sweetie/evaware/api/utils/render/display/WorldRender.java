package sweetie.evaware.api.utils.render.display;

import net.minecraft.client.render.RenderLayer;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import sweetie.evaware.api.system.interfaces.QuickImports;
import sweetie.evaware.api.utils.render.pipeline.EvaLayers;

public class WorldRender implements QuickImports {
    public VertexConsumer buffer(RenderLayer layer) {
        return mc.getBufferBuilders().getEntityVertexConsumers().getBuffer(layer);
    }

    public VertexConsumer textured(Identifier texture) {
        return buffer(EvaLayers.textured(texture));
    }

    public VertexConsumer lines() {
        return buffer(EvaLayers.DEBUG_LINES);
    }

    public void startRender(MatrixStack matrixStack) {
        matrixStack.push();
    }

    public void endRender(MatrixStack matrixStack) {
        mc.getBufferBuilders().getEntityVertexConsumers().draw();
        matrixStack.pop();
    }
}
