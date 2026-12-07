package sweetie.evaware.api.utils.render.display;

import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import sweetie.evaware.api.utils.render.pipeline.EvaPipelines;
import sweetie.evaware.api.utils.render.pipeline.EvaRenderer;
import sweetie.evaware.api.utils.render.pipeline.EvaUniform;

import java.awt.*;

public class RectRender {
    private static final float SMOOTHNESS = 0.8f;

    public void draw(MatrixStack matrixStack, float x, float y, float width, float height, float radius, Color color) {
        draw(matrixStack, x, y, width, height, new Vector4f(radius, radius, radius, radius), color);
    }

    public void draw(MatrixStack matrixStack, float x, float y, float width, float height, Vector4f radius, Color color) {
        Matrix4f matrix = matrixStack.peek().getPositionMatrix();

        float horizontalPadding = -SMOOTHNESS / 2.0F + SMOOTHNESS * 2.0F;
        float verticalPadding = SMOOTHNESS / 2.0F + SMOOTHNESS;
        float adjustedX = x - horizontalPadding / 2.0F;
        float adjustedY = y - verticalPadding / 2.0F;
        float adjustedWidth = width + horizontalPadding;
        float adjustedHeight = height + verticalPadding;

        EvaRenderer renderer = EvaRenderer.getInstance();
        BufferBuilder builder = renderer.begin(EvaPipelines.RECT);
        int colorInt = color.getRGB();

        builder.vertex(matrix, adjustedX, adjustedY, 0f).color(colorInt);
        builder.vertex(matrix, adjustedX, adjustedY + adjustedHeight, 0f).color(colorInt);
        builder.vertex(matrix, adjustedX + adjustedWidth, adjustedY + adjustedHeight, 0f).color(colorInt);
        builder.vertex(matrix, adjustedX + adjustedWidth, adjustedY, 0f).color(colorInt);

        renderer.submit(builder, EvaPipelines.RECT, EvaUniform.of(
                radius.x, radius.z, radius.w, radius.y,
                width, height, SMOOTHNESS, 0f
        ));
    }
}
