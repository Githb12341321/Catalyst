package sweetie.evaware.api.utils.render.display;

import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.texture.TextureSetup;
import net.minecraft.client.util.math.MatrixStack;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import sweetie.evaware.api.system.interfaces.QuickImports;
import sweetie.evaware.api.utils.color.ColorUtil;
import sweetie.evaware.api.utils.render.KawaseBlurProgram;
import sweetie.evaware.api.utils.render.pipeline.EvaPipelines;
import sweetie.evaware.api.utils.render.pipeline.EvaRenderer;
import sweetie.evaware.api.utils.render.pipeline.EvaTextures;
import sweetie.evaware.api.utils.render.pipeline.EvaUniform;
import sweetie.evaware.client.features.modules.render.InterfaceModule;

import java.awt.*;

public class BlurRectRender implements QuickImports {
    private static final float SMOOTHNESS = 0.8f;

    public void draw(MatrixStack matrixStack, float x, float y, float width, float height, float radius, Color color, float mix) {
        draw(matrixStack, x, y, width, height, new Vector4f(radius, radius, radius, radius), color, color, color, color, mix);
    }

    public void draw(MatrixStack matrixStack, float x, float y, float width, float height, float radius, Color color) {
        draw(matrixStack, x, y, width, height, radius, color, InterfaceModule.getGlassy());
    }

    public void draw(MatrixStack matrixStack, float x, float y, float width, float height, Vector4f radius, Color color) {
        draw(matrixStack, x, y, width, height, radius, color, color, color, color, InterfaceModule.getGlassy());
    }

    public void draw(MatrixStack matrixStack, float x, float y, float width, float height, Vector4f radius, Color topLeft, Color topRight, Color bottomLeft, Color bottomRight) {
        draw(matrixStack, x, y, width, height, radius, topLeft, topRight, bottomLeft, bottomRight, InterfaceModule.getGlassy());
    }

    public void draw(MatrixStack matrixStack, float x, float y, float width, float height, Vector4f radius, Color topLeft, Color topRight, Color bottomLeft, Color bottomRight, float mix) {
        if (KawaseBlurProgram.fbos.isEmpty()) return;

        float[] tl = ColorUtil.normalize(topLeft);
        float[] bl = ColorUtil.normalize(bottomLeft);
        float[] br = ColorUtil.normalize(bottomRight);
        float[] tr = ColorUtil.normalize(topRight);
        float alpha = (tl[3] + bl[3] + br[3] + tr[3]) / 4f;

        Matrix4f matrix = matrixStack.peek().getPositionMatrix();
        Framebuffer fbo = KawaseBlurProgram.fbos.getFirst();

        float horizontalPadding = -SMOOTHNESS / 2.0F + SMOOTHNESS * 2.0F;
        float verticalPadding = SMOOTHNESS / 2.0F + SMOOTHNESS;
        float adjustedX = x - horizontalPadding / 2.0F;
        float adjustedY = y - verticalPadding / 2.0F;
        float adjustedWidth = width + horizontalPadding;
        float adjustedHeight = height + verticalPadding;

        float uLeft, uRight, vTop, vBottom;

        if (mix != 1) {
            int texW = fbo.textureWidth;
            int texH = fbo.textureHeight;
            double scale = (double) texW / mc.getWindow().getScaledWidth();
            float fx = (float) (x * scale);
            float fy = (float) (y * scale);
            float fw = (float) (width * scale);
            float fh = (float) (height * scale);
            uLeft = fx / texW;
            uRight = (fx + fw) / texW;
            vTop = 1f - (fy / texH);
            vBottom = 1f - ((fy + fh) / texH);
        } else {
            uLeft = uRight = vTop = vBottom = 0f;
        }

        EvaRenderer renderer = EvaRenderer.getInstance();
        BufferBuilder builder = renderer.begin(EvaPipelines.BLURRED_RECT);

        builder.vertex(matrix, adjustedX, adjustedY, 0f).texture(uLeft, vTop).color(topLeft.getRGB());
        builder.vertex(matrix, adjustedX, adjustedY + adjustedHeight, 0f).texture(uLeft, vBottom).color(bottomLeft.getRGB());
        builder.vertex(matrix, adjustedX + adjustedWidth, adjustedY + adjustedHeight, 0f).texture(uRight, vBottom).color(bottomRight.getRGB());
        builder.vertex(matrix, adjustedX + adjustedWidth, adjustedY, 0f).texture(uRight, vTop).color(topRight.getRGB());

        renderer.submit(builder, EvaPipelines.BLURRED_RECT, TextureSetup.of(fbo.getColorAttachmentView(), EvaTextures.sampler()), EvaUniform.of(
                radius.x, radius.z, radius.w, radius.y,
                width, height, SMOOTHNESS, mix,
                tl[0], tl[1], tl[2], tl[3],
                bl[0], bl[1], bl[2], bl[3],
                br[0], br[1], br[2], br[3],
                tr[0], tr[1], tr[2], tr[3],
                alpha, 0f, 0f, 0f
        ));
    }
}
