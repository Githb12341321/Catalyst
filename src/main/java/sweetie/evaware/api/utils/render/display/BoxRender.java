package sweetie.evaware.api.utils.render.display;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.render.*;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import sweetie.evaware.api.system.interfaces.QuickImports;
import sweetie.evaware.api.utils.render.pipeline.EvaLayers;

import java.awt.*;
import java.util.ArrayList;
import java.util.List;

public class BoxRender implements QuickImports {
    private final List<OutlinedBox> outlinedBoxes = new ArrayList<>();
    private final List<FilledBox> filledBoxes = new ArrayList<>();
    private final List<StripedBox> stripedBoxes = new ArrayList<>();

    public enum Render {
        FILL, OUTLINE, STRIPED
    }

    public void setup3DRender(MatrixStack matrixStack) {
        Camera camera = mc.gameRenderer.getCamera();
        Vec3d cameraPos = camera.getCameraPos();
        Frustum frustum = new Frustum(matrixStack.peek().getPositionMatrix(), new org.joml.Matrix4f());
        frustum.setPosition(cameraPos.x, cameraPos.y, cameraPos.z);

        VertexConsumerProvider.Immediate immediate = mc.getBufferBuilders().getEntityVertexConsumers();

        renderFilledBoxes(filledBoxes, frustum, immediate);
        renderStripedBoxes(stripedBoxes, frustum, immediate);
        renderOutlinedBoxes(outlinedBoxes, frustum, immediate);

        immediate.draw(EvaLayers.QUADS);
        immediate.draw(EvaLayers.LINES);

        filledBoxes.clear();
        stripedBoxes.clear();
        outlinedBoxes.clear();
    }

    private void renderFilledBoxes(List<FilledBox> boxes, Frustum frustum, VertexConsumerProvider.Immediate immediate) {
        if (boxes.isEmpty()) return;

        VertexConsumer buffer = immediate.getBuffer(EvaLayers.QUADS);

        for (FilledBox action : boxes) {
            Box box = new Box(action.pos, action.pos.add(action.params));
            if (!frustum.isVisible(box)) continue;

            renderFilledBox(action.pos, action.params, matrixFrom(action.pos.x, action.pos.y, action.pos.z), buffer, action.color);
        }
    }

    private void renderStripedBoxes(List<StripedBox> boxes, Frustum frustum, VertexConsumerProvider.Immediate immediate) {
        if (boxes.isEmpty()) return;

        VertexConsumer buffer = immediate.getBuffer(EvaLayers.LINES);

        for (StripedBox action : boxes) {
            Box box = new Box(action.pos, action.pos.add(action.params));
            if (!frustum.isVisible(box)) continue;

            renderDashedOutlinedBox(action.pos, action.params, matrixFrom(action.pos.x, action.pos.y, action.pos.z), buffer, action.color, action.gapDistance, action.lineWidth);
        }
    }

    private void renderOutlinedBoxes(List<OutlinedBox> boxes, Frustum frustum, VertexConsumerProvider.Immediate immediate) {
        if (boxes.isEmpty()) return;

        VertexConsumer buffer = immediate.getBuffer(EvaLayers.LINES);

        for (OutlinedBox action : boxes) {
            Box box = new Box(action.pos, action.pos.add(action.params));
            if (!frustum.isVisible(box)) continue;

            renderOutlinedBox(action.pos, action.params, matrixFrom(action.pos.x, action.pos.y, action.pos.z), buffer, action.color, action.lineWidth);
        }
    }

    private void renderDashedOutlinedBox(Vec3d pos, Vec3d params, MatrixStack matrices, VertexConsumer buffer, Color color, float gapDistance, float lineWidth) {
        Vec3d camPos = mc.gameRenderer.getCamera().getCameraPos();
        float x = (float)(pos.x - camPos.x);
        float y = (float)(pos.y - camPos.y);
        float z = (float)(pos.z - camPos.z);

        float w = (float)params.x;
        float h = (float)params.y;
        float d = (float)params.z;

        float x1 = x - w, y1 = y - h, z1 = z - d;
        float x2 = x + w, y2 = y + h, z2 = z + d;

        float totalSegment = gapDistance + gapDistance;

        renderDashedLine(matrices, buffer, color, x1, y1, z1, x2, y1, z1, gapDistance, gapDistance, lineWidth);
        renderDashedLine(matrices, buffer, color, x2, y1, z1, x2, y1, z2, gapDistance, gapDistance, lineWidth);
        renderDashedLine(matrices, buffer, color, x2, y1, z2, x1, y1, z2, gapDistance, gapDistance, lineWidth);
        renderDashedLine(matrices, buffer, color, x1, y1, z2, x1, y1, z1, gapDistance, gapDistance, lineWidth);

        renderDashedLine(matrices, buffer, color, x1, y2, z1, x2, y2, z1, gapDistance, gapDistance, lineWidth);
        renderDashedLine(matrices, buffer, color, x2, y2, z1, x2, y2, z2, gapDistance, gapDistance, lineWidth);
        renderDashedLine(matrices, buffer, color, x2, y2, z2, x1, y2, z2, gapDistance, gapDistance, lineWidth);
        renderDashedLine(matrices, buffer, color, x1, y2, z2, x1, y2, z1, gapDistance, gapDistance, lineWidth);

        renderDashedLine(matrices, buffer, color, x1, y1, z1, x1, y2, z1, gapDistance, gapDistance, lineWidth);
        renderDashedLine(matrices, buffer, color, x2, y1, z1, x2, y2, z1, gapDistance, gapDistance, lineWidth);
        renderDashedLine(matrices, buffer, color, x1, y1, z2, x1, y2, z2, gapDistance, gapDistance, lineWidth);
        renderDashedLine(matrices, buffer, color, x2, y1, z2, x2, y2, z2, gapDistance, gapDistance, lineWidth);
    }

    private void renderDashedLine(MatrixStack matrices, VertexConsumer buffer, Color color, float x1, float y1, float z1, float x2, float y2, float z2, float dashLength, float gapDistance, float lineWidth) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float dz = z2 - z1;
        float totalLength = MathHelper.sqrt(dx * dx + dy * dy + dz * dz);
        if (MathHelper.approximatelyEquals(totalLength, 0.0f)) return;

        float t = 0.0f;
        while (t < 1.0f) {
            float tDashStart = t;
            float tDashEnd = Math.min(t + (dashLength / totalLength), 1.0f);
            if (tDashEnd > tDashStart) {
                float dashX1 = x1 + dx * tDashStart;
                float dashY1 = y1 + dy * tDashStart;
                float dashZ1 = z1 + dz * tDashStart;
                float dashX2 = x1 + dx * tDashEnd;
                float dashY2 = y1 + dy * tDashEnd;
                float dashZ2 = z1 + dz * tDashEnd;

                vertexLine(matrices, buffer, dashX1, dashY1, dashZ1, dashX2, dashY2, dashZ2, color, lineWidth);
            }
            t = tDashEnd;

            t = Math.min(t + (gapDistance / totalLength), 1.0f);
        }
    }

    private void renderFilledBox(Vec3d pos, Vec3d params, MatrixStack matrices, VertexConsumer buffer, Color color) {
        Vec3d camPos = mc.gameRenderer.getCamera().getCameraPos();
        float x = (float)(pos.x - camPos.x);
        float y = (float)(pos.y - camPos.y);
        float z = (float)(pos.z - camPos.z);

        float w = (float)params.x;
        float h = (float)params.y;
        float d = (float)params.z;

        float x1 = x - w, y1 = y - h, z1 = z - d;
        float x2 = x + w, y2 = y + h, z2 = z + d;

        vertexQuad(matrices, buffer, x1, y1, z1, x2, y1, z1, x2, y2, z1, x1, y2, z1, color);
        vertexQuad(matrices, buffer, x1, y1, z2, x2, y1, z2, x2, y2, z2, x1, y2, z2, color);
        vertexQuad(matrices, buffer, x1, y1, z1, x1, y1, z2, x1, y2, z2, x1, y2, z1, color);
        vertexQuad(matrices, buffer, x2, y1, z1, x2, y1, z2, x2, y2, z2, x2, y2, z1, color);
        vertexQuad(matrices, buffer, x1, y1, z1, x1, y2, z1, x2, y2, z1, x2, y1, z1, color);
        vertexQuad(matrices, buffer, x1, y1, z2, x1, y2, z2, x2, y2, z2, x2, y1, z2, color);
    }

    private void renderOutlinedBox(Vec3d pos, Vec3d params, MatrixStack matrices, VertexConsumer buffer, Color color, float lineWidth) {
        Vec3d camPos = mc.gameRenderer.getCamera().getCameraPos();
        float x = (float)(pos.x - camPos.x);
        float y = (float)(pos.y - camPos.y);
        float z = (float)(pos.z - camPos.z);

        float w = (float)params.x;
        float h = (float)params.y;
        float d = (float)params.z;

        float x1 = x - w, y1 = y - h, z1 = z - d;
        float x2 = x + w, y2 = y + h, z2 = z + d;

        vertexLine(matrices, buffer, x1, y1, z1, x2, y1, z1, color, lineWidth);
        vertexLine(matrices, buffer, x2, y1, z1, x2, y1, z2, color, lineWidth);
        vertexLine(matrices, buffer, x2, y1, z2, x1, y1, z2, color, lineWidth);
        vertexLine(matrices, buffer, x1, y1, z2, x1, y1, z1, color, lineWidth);

        vertexLine(matrices, buffer, x1, y2, z1, x2, y2, z1, color, lineWidth);
        vertexLine(matrices, buffer, x2, y2, z1, x2, y2, z2, color, lineWidth);
        vertexLine(matrices, buffer, x2, y2, z2, x1, y2, z2, color, lineWidth);
        vertexLine(matrices, buffer, x1, y2, z2, x1, y2, z1, color, lineWidth);

        vertexLine(matrices, buffer, x1, y1, z1, x1, y2, z1, color, lineWidth);
        vertexLine(matrices, buffer, x2, y1, z1, x2, y2, z1, color, lineWidth);
        vertexLine(matrices, buffer, x1, y1, z2, x1, y2, z2, color, lineWidth);
        vertexLine(matrices, buffer, x2, y1, z2, x2, y2, z2, color, lineWidth);
    }

    private void vertexLine(MatrixStack matrices, VertexConsumer buffer, float x1, float y1, float z1, float x2, float y2, float z2, Color lineColor, float lineWidth) {
        MatrixStack.Entry entry = matrices.peek();
        Matrix4f model = entry.getPositionMatrix();
        Vector3f normalVec = getNormalVec(x1, y1, z1, x2, y2, z2);

        buffer.vertex(model, x1, y1, z1).color(lineColor.getRed(), lineColor.getGreen(), lineColor.getBlue(), lineColor.getAlpha()).normal(entry, normalVec.x, normalVec.y, normalVec.z).lineWidth(lineWidth);
        buffer.vertex(model, x2, y2, z2).color(lineColor.getRed(), lineColor.getGreen(), lineColor.getBlue(), lineColor.getAlpha()).normal(entry, normalVec.x, normalVec.y, normalVec.z).lineWidth(lineWidth);
    }

    private Vector3f getNormalVec(float x1, float y1, float z1, float x2, float y2, float z2) {
        float xNormal = x2 - x1;
        float yNormal = y2 - y1;
        float zNormal = z2 - z1;
        float normalSqrt = MathHelper.sqrt(xNormal * xNormal + yNormal * yNormal + zNormal * zNormal);
        return new Vector3f(xNormal / normalSqrt, yNormal / normalSqrt, zNormal / normalSqrt);
    }

    private MatrixStack matrixFrom(double x, double y, double z) {
        MatrixStack matrices = new MatrixStack();
        Camera camera = mc.gameRenderer.getCamera();
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(camera.getPitch()));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(camera.getYaw() + 180.0f));
        matrices.translate(x - camera.getCameraPos().x, y - camera.getCameraPos().y, z - camera.getCameraPos().z);
        return matrices;
    }

    private void vertexQuad(MatrixStack matrices, VertexConsumer buffer, float x1, float y1, float z1, float x2, float y2, float z2, float x3, float y3, float z3, float x4, float y4, float z4, Color color) {
        MatrixStack.Entry entry = matrices.peek();
        Matrix4f model = entry.getPositionMatrix();
        buffer.vertex(model, x1, y1, z1).color(color.getRed(), color.getGreen(), color.getBlue(), color.getAlpha());
        buffer.vertex(model, x2, y2, z2).color(color.getRed(), color.getGreen(), color.getBlue(), color.getAlpha());
        buffer.vertex(model, x3, y3, z3).color(color.getRed(), color.getGreen(), color.getBlue(), color.getAlpha());
        buffer.vertex(model, x4, y4, z4).color(color.getRed(), color.getGreen(), color.getBlue(), color.getAlpha());
    }

    public void drawBox(float x1, float y1, float z1, float x2, float y2, float z2, float lineWidth, Color color, Render renderMode, float gapDistance) {
        Vec3d pos = new Vec3d(x1, y1, z1);
        Vec3d params = new Vec3d(x2 - x1, y2 - y1, z2 - z1);

        switch (renderMode) {
            case FILL -> filledBoxes.add(new FilledBox(pos, params, color));
            case OUTLINE -> outlinedBoxes.add(new OutlinedBox(pos, params, lineWidth, color));
            case STRIPED -> stripedBoxes.add(new StripedBox(pos, params, lineWidth, color, gapDistance));
        }
    }

    public record FilledBox(Vec3d pos, Vec3d params, Color color) {}
    public record OutlinedBox(Vec3d pos, Vec3d params, float lineWidth, Color color) {}
    public record StripedBox(Vec3d pos, Vec3d params, float lineWidth, Color color, float gapDistance) {}
}