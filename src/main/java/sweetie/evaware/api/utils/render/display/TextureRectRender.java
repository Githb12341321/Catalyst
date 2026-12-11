package sweetie.evaware.api.utils.render.display;

import com.mojang.blaze3d.textures.GpuTextureView;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.gl.GpuSampler;
import net.minecraft.client.texture.TextureSetup;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.Identifier;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import sweetie.evaware.api.system.interfaces.QuickImports;
import sweetie.evaware.api.utils.render.RenderUtil;
import sweetie.evaware.api.utils.render.pipeline.EvaPipelines;
import sweetie.evaware.api.utils.render.pipeline.EvaRenderer;
import sweetie.evaware.api.utils.render.pipeline.EvaTextures;
import sweetie.evaware.api.utils.render.pipeline.EvaUniform;

import java.awt.*;

public class TextureRectRender implements QuickImports {
    private static final float SMOOTHNESS = 0.8f;

    private static final int FACE_TEXELS = 8;

    public void drawHead(MatrixStack matrixStack, PlayerEntity player, float x, float y, float width, float height, float gap, float radius, Color color) {
        Identifier skin = ((AbstractClientPlayerEntity) player).getSkin().body().texturePath();
        drawHead(matrixStack, skin, x, y, width, height, gap, radius, color);
    }

    public void drawHead(MatrixStack matrixStack, Identifier skin, float x, float y, float width, float height, float gap, float radius, Color color) {
        float u = 8f / 64f;
        float u2 = 40f / 64f;

        double scaleFactor = mc.getWindow().getScaleFactor();
        float cell = Math.max(1f, Math.round(width * scaleFactor / FACE_TEXELS));
        float face = (float) (cell * FACE_TEXELS / scaleFactor);
        float inset = (float) (Math.max(1f, Math.round(gap * scaleFactor)) / scaleFactor);
        float hat = face + inset * 2f;

        float faceX = (float) (Math.round((x + (width - face) / 2f) * scaleFactor) / scaleFactor);
        float faceY = (float) (Math.round((y + (height - face) / 2f) * scaleFactor) / scaleFactor);

        GpuTextureView texture = EvaTextures.view(skin);
        GpuSampler sampler = EvaTextures.nearest();
        draw(matrixStack, faceX, faceY, face, face, new Vector4f(radius), color, u, u, u, u, texture, sampler, true);
        draw(matrixStack, faceX - inset, faceY - inset, hat, hat, new Vector4f(radius), color, u2, u, u, u, texture, sampler, true);
    }

    public void draw(MatrixStack matrixStack, float x, float y, float width, float height, float radius, Color color, float u, float v, float texWidth, float texHeight, GpuTextureView texture) {
        draw(matrixStack, x, y, width, height, new Vector4f(radius, radius, radius, radius), color, u, v, texWidth, texHeight, texture);
    }

    public void draw(MatrixStack matrixStack, float x, float y, float width, float height, float radius, Color color, float u, float v, float texWidth, float texHeight, GpuTextureView texture, GpuSampler sampler) {
        draw(matrixStack, x, y, width, height, new Vector4f(radius, radius, radius, radius), color, u, v, texWidth, texHeight, texture, sampler, false);
    }

    public void draw(MatrixStack matrixStack, float x, float y, float width, float height, float radius, Color color, float u, float v, float texWidth, float texHeight, Identifier texture) {
        draw(matrixStack, x, y, width, height, new Vector4f(radius, radius, radius, radius), color, u, v, texWidth, texHeight, EvaTextures.view(texture));
    }

    public void draw(MatrixStack matrixStack, float x, float y, float width, float height, Vector4f radius, Color color, float u, float v, float texWidth, float texHeight, GpuTextureView texture) {
        boolean rounded = radius.x != 0f || radius.y != 0f || radius.z != 0f || radius.w != 0f;
        GpuSampler sampler = rounded ? EvaTextures.sampler() : EvaTextures.nearest();
        draw(matrixStack, x, y, width, height, radius, color, u, v, texWidth, texHeight, texture, sampler, false);
    }

    private void draw(MatrixStack matrixStack, float x, float y, float width, float height, Vector4f radius, Color color, float u, float v, float texWidth, float texHeight, GpuTextureView texture, GpuSampler sampler, boolean keepUvInsideRegion) {
        Matrix4f matrix = matrixStack.peek().getPositionMatrix();

        boolean rounded = radius.x != 0f || radius.y != 0f || radius.z != 0f || radius.w != 0f;
        float pad = rounded ? SMOOTHNESS : 0f;

        float horizontalPadding = -pad / 2.0F + pad * 2.0F;
        float verticalPadding = pad / 2.0F + pad;
        float adjustedX = x - horizontalPadding / 2.0F;
        float adjustedY = y - verticalPadding / 2.0F;
        float adjustedWidth = width + horizontalPadding;
        float adjustedHeight = height + verticalPadding;

        float uScale = width == 0f ? 0f : texWidth / width;
        float vScale = height == 0f ? 0f : texHeight / height;
        float uMin = keepUvInsideRegion ? u : u - horizontalPadding / 2.0F * uScale;
        float vMin = keepUvInsideRegion ? v : v - verticalPadding / 2.0F * vScale;
        float uMax = keepUvInsideRegion ? u + texWidth : uMin + adjustedWidth * uScale;
        float vMax = keepUvInsideRegion ? v + texHeight : vMin + adjustedHeight * vScale;

        EvaRenderer renderer = EvaRenderer.getInstance();
        BufferBuilder builder = renderer.begin(EvaPipelines.TEXTURE_RECT);
        int colorInt = color.getRGB();

        builder.vertex(matrix, adjustedX, adjustedY, 0f).texture(uMin, vMin).color(colorInt);
        builder.vertex(matrix, adjustedX, adjustedY + adjustedHeight, 0f).texture(uMin, vMax).color(colorInt);
        builder.vertex(matrix, adjustedX + adjustedWidth, adjustedY + adjustedHeight, 0f).texture(uMax, vMax).color(colorInt);
        builder.vertex(matrix, adjustedX + adjustedWidth, adjustedY, 0f).texture(uMax, vMin).color(colorInt);

        renderer.submit(builder, EvaPipelines.TEXTURE_RECT, TextureSetup.of(texture, sampler), EvaUniform.of(
                radius.x, radius.z, radius.w, radius.y,
                width, height, pad, 0f
        ));
    }
}
