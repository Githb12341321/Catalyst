package sweetie.evaware.client.features.modules.render;

import lombok.Getter;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;
import sweetie.evaware.api.event.EventListener;
import sweetie.evaware.api.event.Listener;
import sweetie.evaware.api.event.events.player.other.UpdateEvent;
import sweetie.evaware.api.event.events.player.world.AttackEvent;
import sweetie.evaware.api.event.events.render.Render3DEvent;
import sweetie.evaware.api.module.Category;
import sweetie.evaware.api.module.Module;
import sweetie.evaware.api.module.ModuleRegister;
import sweetie.evaware.api.module.setting.BooleanSetting;
import sweetie.evaware.api.module.setting.SliderSetting;
import sweetie.evaware.api.system.files.FileUtil;
import sweetie.evaware.api.utils.color.ColorUtil;
import sweetie.evaware.api.utils.color.UIColors;
import sweetie.evaware.api.utils.math.MathUtil;
import sweetie.evaware.api.utils.render.RenderUtil;

import java.awt.*;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * High-impact TikTok-ready combat visual bursts on kills and crits.
 */
@ModuleRegister(name = "Kill Effects", category = Category.RENDER)
public class KillEffectsModule extends Module {
    @Getter private static final KillEffectsModule instance = new KillEffectsModule();

    private static final Identifier STAR_TEX = FileUtil.getImage("particles/star");
    private static final Identifier GLOW_TEX = FileUtil.getImage("particles/glow");
    private static final Identifier RING_TEX = FileUtil.getImage("circle/glow_fat");

    private final BooleanSetting onCritBurst = new BooleanSetting("Crit burst").value(true);
    private final SliderSetting burstCount = new SliderSetting("Particles").value(24f).range(8f, 48f).step(2f);

    private final List<LivingEntity> trackedTargets = new ArrayList<>();
    private final List<BurstParticle> particles = new ArrayList<>();
    private final List<Shockwave> shockwaves = new ArrayList<>();

    public KillEffectsModule() {
        addSettings(onCritBurst, burstCount);
        setEnabled(true);
    }

    @Override
    public void onDisable() {
        trackedTargets.clear();
        particles.clear();
        shockwaves.clear();
    }

    @Override
    public void onEvent() {
        EventListener attackEvent = AttackEvent.getInstance().subscribe(new Listener<>(event -> {
            if (mc.player == null || !(event.entity() instanceof LivingEntity entity)) return;
            if (!trackedTargets.contains(entity)) {
                trackedTargets.add(entity);
            }
            boolean isCrit = !mc.player.isOnGround() && mc.player.fallDistance > 0.0 && !mc.player.isSprinting();
            if (onCritBurst.getValue() && isCrit) {
                spawnBurst(entity.getEntityPos().add(0, entity.getHeight() * 0.55, 0),
                        Math.max(6, burstCount.getValue().intValue() / 3), 0.14f, 550L, false);
            }
        }));

        EventListener updateEvent = UpdateEvent.getInstance().subscribe(new Listener<>(event -> {
            if (mc.world == null) return;
            Iterator<LivingEntity> it = trackedTargets.iterator();
            while (it.hasNext()) {
                LivingEntity target = it.next();
                if (!target.isAlive() || target.getHealth() <= 0f) {
                    Vec3d center = target.getEntityPos().add(0, target.getHeight() * 0.5, 0);
                    spawnBurst(center, burstCount.getValue().intValue(), 0.24f, 1100L, true);
                    shockwaves.add(new Shockwave(target.getEntityPos().add(0, 0.08, 0), System.currentTimeMillis()));
                    it.remove();
                } else if (target.isRemoved()) {
                    it.remove();
                }
            }

            long now = System.currentTimeMillis();
            particles.removeIf(p -> now - p.spawnTime > p.lifeMs);
            shockwaves.removeIf(s -> now - s.spawnTime > 850L);
        }));

        EventListener renderEvent = Render3DEvent.getInstance().subscribe(new Listener<>(event -> {
            if (particles.isEmpty() && shockwaves.isEmpty()) return;

            MatrixStack matrices = event.matrixStack();
            Camera camera = mc.gameRenderer.getCamera();
            double camX = camera.getCameraPos().x;
            double camY = camera.getCameraPos().y;
            double camZ = camera.getCameraPos().z;
            long now = System.currentTimeMillis();

            RenderUtil.WORLD.startRender(matrices);

            for (Shockwave wave : shockwaves) {
                float t = Math.min(1f, (now - wave.spawnTime) / 850f);
                float radius = 0.25f + t * 2.4f;
                int alpha = Math.max(0, Math.min(255, (int) ((1f - t) * 230f)));
                Color c1 = ColorUtil.setAlpha(UIColors.primary(), alpha);
                Color c2 = ColorUtil.setAlpha(UIColors.secondary(), alpha);

                matrices.push();
                matrices.translate(wave.pos.x - camX, wave.pos.y - camY, wave.pos.z - camZ);
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(90f));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(t * 220f));
                Matrix4f m = matrices.peek().getPositionMatrix();
                VertexConsumer buf = RenderUtil.WORLD.textured(RING_TEX);
                buf.vertex(m, radius, -radius, 0).texture(0f, 1f).color(c1.getRGB());
                buf.vertex(m, -radius, -radius, 0).texture(1f, 1f).color(c2.getRGB());
                buf.vertex(m, -radius, radius, 0).texture(1f, 0f).color(c1.getRGB());
                buf.vertex(m, radius, radius, 0).texture(0f, 0f).color(c2.getRGB());
                matrices.pop();
            }

            for (BurstParticle p : particles) {
                p.step();
                float lifeRatio = Math.min(1f, (now - p.spawnTime) / (float) p.lifeMs);
                int alpha = Math.max(0, Math.min(255, (int) ((1f - lifeRatio * lifeRatio) * 255f)));
                Color col = ColorUtil.setAlpha(UIColors.gradient(p.colorSeed), alpha);

                matrices.push();
                matrices.translate(p.x - camX, p.y - camY, p.z - camZ);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-camera.getYaw()));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(camera.getPitch()));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(lifeRatio * 180f + p.colorSeed));
                float sz = p.size * (1f - lifeRatio * 0.45f);
                matrices.translate(-sz / 2f, -sz / 2f, 0f);

                Matrix4f m = matrices.peek().getPositionMatrix();
                VertexConsumer buf = RenderUtil.WORLD.textured(p.star ? STAR_TEX : GLOW_TEX);
                buf.vertex(m, 0f, sz, 0f).texture(0f, 1f).color(col.getRGB());
                buf.vertex(m, sz, sz, 0f).texture(1f, 1f).color(col.getRGB());
                buf.vertex(m, sz, 0f, 0f).texture(1f, 0f).color(col.getRGB());
                buf.vertex(m, 0f, 0f, 0f).texture(0f, 0f).color(col.getRGB());
                matrices.pop();
            }

            RenderUtil.WORLD.endRender(matrices);
        }));

        addEvents(attackEvent, updateEvent, renderEvent);
    }

    private void spawnBurst(Vec3d center, int count, float speed, long lifeMs, boolean upwardSoul) {
        long now = System.currentTimeMillis();
        for (int i = 0; i < count; i++) {
            double vx = MathUtil.randomInRange(-speed, speed);
            double vy = upwardSoul ? MathUtil.randomInRange(0.06f, speed * 1.4f) : MathUtil.randomInRange(-speed * 0.5f, speed * 0.9f);
            double vz = MathUtil.randomInRange(-speed, speed);
            particles.add(new BurstParticle(
                    center.x, center.y, center.z,
                    vx, vy, vz,
                    upwardSoul ? 0.28f : 0.19f,
                    i * 25,
                    lifeMs,
                    now,
                    i % 2 == 0
            ));
        }
    }

    private record Shockwave(Vec3d pos, long spawnTime) {}

    private static class BurstParticle {
        double x, y, z, vx, vy, vz;
        final float size;
        final int colorSeed;
        final long lifeMs;
        final long spawnTime;
        final boolean star;

        BurstParticle(double x, double y, double z, double vx, double vy, double vz,
                      float size, int colorSeed, long lifeMs, long spawnTime, boolean star) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.vx = vx;
            this.vy = vy;
            this.vz = vz;
            this.size = size;
            this.colorSeed = colorSeed;
            this.lifeMs = lifeMs;
            this.spawnTime = spawnTime;
            this.star = star;
        }

        void step() {
            x += vx;
            y += vy;
            z += vz;
            vx *= 0.93;
            vy = vy * 0.94 + 0.002;
            vz *= 0.93;
        }
    }
}
