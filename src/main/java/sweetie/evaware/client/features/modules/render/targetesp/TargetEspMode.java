package sweetie.evaware.client.features.modules.render.targetesp;

import lombok.Getter;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import org.joml.Vector2f;
import org.joml.Vector3f;
import sweetie.evaware.api.event.events.render.Render2DEvent;
import sweetie.evaware.api.event.events.render.Render3DEvent;
import sweetie.evaware.api.system.interfaces.QuickImports;
import sweetie.evaware.api.utils.animation.AnimationUtil;
import sweetie.evaware.api.utils.animation.Easing;
import sweetie.evaware.api.utils.color.ColorUtil;
import sweetie.evaware.api.utils.color.UIColors;
import sweetie.evaware.api.utils.math.MathUtil;
import sweetie.evaware.api.utils.math.ProjectionUtil;
import sweetie.evaware.api.utils.render.RenderUtil;
import sweetie.evaware.client.features.modules.combat.AuraModule;

import java.awt.*;

public abstract class TargetEspMode implements QuickImports {
    public static final AnimationUtil showAnimation = new AnimationUtil();
    public static final AnimationUtil sizeAnimation = new AnimationUtil();
    public static LivingEntity currentTarget = null;
    public float prevShowAnimation = 0f;
    public float prevSizeAnimation = 0f;

    public AuraModule aura() {
        return AuraModule.getInstance();
    }

    public void updateTarget() {
        if (currentTarget != null && (mc.world == null || currentTarget.getEntityWorld() != mc.world)) {
            currentTarget = null;
        }
        if (aura().target != null) {
            currentTarget = aura().target;
        }
    }

    public void updateAnimation(long duration, String mode, float size, float in, float out) {
        prevShowAnimation = (float) showAnimation.getValue();
        prevSizeAnimation = (float) sizeAnimation.getValue();

        sizeAnimation.update();
        double dyingSize = switch (mode) {
            case "In" -> in;
            case "Out" -> out;
            default -> size;
        };
        sizeAnimation.run(reason() ? size : dyingSize, duration, Easing.SINE_OUT);

        showAnimation.update();
        showAnimation.run(reason() ? 1.0 : 0.0, duration, Easing.SINE_OUT);
    }

    public boolean reason() {
        return aura().isEnabled() && aura().target != null;
    }

    public boolean canDraw() {
        if (mc.player == null || mc.world == null) return false;
        return showAnimation.getValue() > 0.0;
    }

    public static void updatePositions() {
        float animationValue = (float) showAnimation.getValue();
        float animationTarget = (float) showAnimation.getToValue();

        boolean useLastPosition = TargetEspModule.getInstance().lastPosition.getValue();
        boolean preventUpdate = useLastPosition && animationTarget == 0.0 && animationValue <= 0.9f;

        if (currentTarget != null && !preventUpdate) {
            lastTargetX = MathUtil.interpolate((float) currentTarget.lastRenderX, (float) currentTarget.getX());
            lastTargetY = MathUtil.interpolate((float) currentTarget.lastRenderY, (float) currentTarget.getY());
            lastTargetZ = MathUtil.interpolate((float) currentTarget.lastRenderZ, (float) currentTarget.getZ());
        }

        targetX = lastTargetX;
        targetY = lastTargetY;
        targetZ = lastTargetZ;
    }

    protected float getHurtFactor() {
        if (currentTarget == null || !TargetEspModule.getInstance().hurtColor.getValue()) {
            return 0f;
        }
        return currentTarget.hurtTime > 0 ? Math.min(1f, currentTarget.hurtTime / 10f) : 0f;
    }

    protected Color resolveColor(int indexOffset, int alpha) {
        Color base = UIColors.gradient(indexOffset, alpha);
        float hurt = getHurtFactor();
        if (hurt <= 0.01f) return base;
        return ColorUtil.interpolate(base, new Color(255, 65, 90, alpha), hurt * 0.85f);
    }

    protected float getInterpolatedSize() {
        return (float) MathUtil.interpolate(prevSizeAnimation, sizeAnimation.getValue());
    }

    protected int getAlpha() {
        return MathHelper.clamp((int) (showAnimation.getValue() * 255.0), 0, 255);
    }

    protected Box getInterpolatedBox(float scaleXZ, float scaleY) {
        double hw = (currentTarget.getWidth() * 0.5) * scaleXZ;
        double h = currentTarget.getHeight() * scaleY;
        return new Box(
                getTargetX() - hw, getTargetY(), getTargetZ() - hw,
                getTargetX() + hw, getTargetY() + h, getTargetZ() + hw
        );
    }

    protected float[] projectBoxBounds(Box box) {
        float minX = Float.MAX_VALUE;
        float minY = Float.MAX_VALUE;
        float maxX = -Float.MAX_VALUE;
        float maxY = -Float.MAX_VALUE;
        boolean anyVisible = false;

        for (int i = 0; i < 8; i++) {
            double cx = (i & 1) == 0 ? box.minX : box.maxX;
            double cy = (i & 2) == 0 ? box.minY : box.maxY;
            double cz = (i & 4) == 0 ? box.minZ : box.maxZ;
            Vector2f p = ProjectionUtil.project(cx, cy, cz);
            if (p.x == Float.MAX_VALUE || p.y == Float.MAX_VALUE) continue;
            anyVisible = true;
            if (p.x < minX) minX = p.x;
            if (p.y < minY) minY = p.y;
            if (p.x > maxX) maxX = p.x;
            if (p.y > maxY) maxY = p.y;
        }

        if (!anyVisible || maxX <= minX || maxY <= minY) return null;
        return new float[]{minX, minY, maxX, maxY};
    }

    protected void drawBillboardQuad(MatrixStack matrices, Camera camera, Identifier texture,
                                     double x, double y, double z, float size, float spinDeg, Color color) {
        matrices.push();
        matrices.translate(x, y, z);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-camera.getYaw()));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(camera.getPitch()));
        if (spinDeg != 0f) {
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(spinDeg));
        }
        matrices.translate(-size * 0.5f, -size * 0.5f, 0f);

        Matrix4f m = matrices.peek().getPositionMatrix();
        int rgb = color.getRGB();
        VertexConsumer buf = RenderUtil.WORLD.textured(texture);
        buf.vertex(m, 0f, size, 0f).texture(0f, 1f).color(rgb);
        buf.vertex(m, size, size, 0f).texture(1f, 1f).color(rgb);
        buf.vertex(m, size, 0f, 0f).texture(1f, 0f).color(rgb);
        buf.vertex(m, 0f, 0f, 0f).texture(0f, 0f).color(rgb);
        matrices.pop();
    }

    protected void drawLine3D(MatrixStack matrices, VertexConsumer buf,
                              float x1, float y1, float z1,
                              float x2, float y2, float z2,
                              Color c1, Color c2, float lineWidth) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        float dz = z2 - z1;
        float len = MathHelper.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1e-5f) return;
        Vector3f n = new Vector3f(dx / len, dy / len, dz / len);
        MatrixStack.Entry entry = matrices.peek();
        Matrix4f model = entry.getPositionMatrix();
        buf.vertex(model, x1, y1, z1).color(c1.getRed(), c1.getGreen(), c1.getBlue(), c1.getAlpha()).normal(entry, n.x, n.y, n.z).lineWidth(lineWidth);
        buf.vertex(model, x2, y2, z2).color(c2.getRed(), c2.getGreen(), c2.getBlue(), c2.getAlpha()).normal(entry, n.x, n.y, n.z).lineWidth(lineWidth);
    }

    protected void drawQuad3D(MatrixStack matrices, VertexConsumer buf,
                              float x1, float y1, float z1, Color c1,
                              float x2, float y2, float z2, Color c2,
                              float x3, float y3, float z3, Color c3,
                              float x4, float y4, float z4, Color c4) {
        Matrix4f model = matrices.peek().getPositionMatrix();
        buf.vertex(model, x1, y1, z1).color(c1.getRed(), c1.getGreen(), c1.getBlue(), c1.getAlpha());
        buf.vertex(model, x2, y2, z2).color(c2.getRed(), c2.getGreen(), c2.getBlue(), c2.getAlpha());
        buf.vertex(model, x3, y3, z3).color(c3.getRed(), c3.getGreen(), c3.getBlue(), c3.getAlpha());
        buf.vertex(model, x4, y4, z4).color(c4.getRed(), c4.getGreen(), c4.getBlue(), c4.getAlpha());
    }

    @Getter private static double targetX = -1;
    @Getter private static double targetY = -1;
    @Getter private static double targetZ = -1;

    private static double lastTargetX = -1;
    private static double lastTargetY = -1;
    private static double lastTargetZ = -1;

    public abstract void onUpdate();
    public void onRender3D(Render3DEvent.Render3DEventData event) {}
    public void onRender2D(Render2DEvent.Render2DEventData event) {}
}
