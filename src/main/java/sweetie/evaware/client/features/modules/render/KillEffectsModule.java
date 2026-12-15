package sweetie.evaware.client.features.modules.render;

import lombok.Getter;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.VertexConsumer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.render.entity.state.LivingEntityRenderState;
import net.minecraft.client.render.state.WorldRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.client.world.ClientWorld;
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
import sweetie.evaware.api.module.setting.ModeSetting;
import sweetie.evaware.api.module.setting.SliderSetting;
import sweetie.evaware.api.system.files.FileUtil;
import sweetie.evaware.api.utils.color.ColorUtil;
import sweetie.evaware.api.utils.color.UIColors;
import sweetie.evaware.api.utils.math.MathUtil;
import sweetie.evaware.api.utils.animation.FadeTimeline;
import sweetie.evaware.api.utils.render.RenderUtil;
import sweetie.evaware.api.utils.render.pipeline.GhostCommandQueue;
import sweetie.evaware.client.features.modules.render.model.MoggModel;

import java.awt.*;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.HashMap;

/** Frozen visual copies with face-level MOGG tags, and optional particle bursts. */
@ModuleRegister(name = "Kill Effects", category = Category.RENDER)
public class KillEffectsModule extends Module {
    @Getter private static final KillEffectsModule instance = new KillEffectsModule();

    private static final Identifier STAR_TEX = FileUtil.getImage("particles/star");
    private static final Identifier GLOW_TEX = FileUtil.getImage("particles/glow");
    private static final Identifier RING_TEX = GLOW_TEX;

    private static final long TARGET_TIMEOUT = 10_000_000_000L;
    private static final long MOGG_FADE_IN = 240_000_000L;
    private static final long MOGG_FADE_OUT = 400_000_000L;
    private final Map<LivingEntity, TrackedTarget> trackedTargets = new HashMap<>();
    private final List<BurstParticle> particles = new ArrayList<>();
    private final List<Shockwave> shockwaves = new ArrayList<>();
    private final List<MoggMark> moggMarks = new ArrayList<>();
    private ClientWorld effectWorld;

    private final ModeSetting mode = new ModeSetting("Mode").value("MOGG").values("MOGG", "Particles", "Both")
            .onAction(this::clearEffects);
    private final SliderSetting moggDuration = new SliderSetting("MOGG duration").value(1.8f).range(.8f, 4f).step(.1f)
            .setVisible(this::hasMogg);
    private final SliderSetting moggSize = new SliderSetting("MOGG size").value(1f).range(.6f, 1.8f).step(.1f)
            .setVisible(this::hasMogg);
    private final BooleanSetting onCritBurst = new BooleanSetting("Crit burst").value(true).setVisible(this::hasParticles);
    private final SliderSetting burstCount = new SliderSetting("Particles").value(24f).range(8f, 48f).step(2f)
            .setVisible(this::hasParticles);

    public KillEffectsModule() {
        addSettings(mode, moggDuration, moggSize, onCritBurst, burstCount);
        setEnabled(true);
    }

    @Override
    public void onDisable() {
        clearEffects();
        effectWorld = null;
    }

    @Override
    public void onEnable() {
        clearEffects();
        effectWorld = mc.world;
    }

    private boolean hasMogg() { return !mode.is("Particles"); }
    private boolean hasParticles() { return !mode.is("MOGG"); }

    private void clearEffects() {
        trackedTargets.clear();
        particles.clear();
        shockwaves.clear();
        moggMarks.clear();
    }

    private boolean ensureWorld() {
        if (effectWorld != mc.world) { clearEffects(); effectWorld = mc.world; }
        return mc.world != null && mc.player != null;
    }

    @Override
    public void onEvent() {
        EventListener attackEvent = AttackEvent.getInstance().subscribe(new Listener<>(event -> {
            if (!ensureWorld() || !(event.entity() instanceof LivingEntity entity) || entity == mc.player || !entity.isAlive()) return;
            // Capture before the lethal hit: keep the original skin/equipment and living pose.
            EntityRenderState snapshot = hasMogg()
                    ? mc.getEntityRenderDispatcher().getAndUpdateRenderState(entity, 1f) : null;
            float headYaw = entity.getHeadYaw();
            float headPitch = entity.getPitch();
            if (snapshot instanceof LivingEntityRenderState living) {
                headYaw = living.bodyYaw + living.relativeHeadYaw;
                headPitch = living.pitch;
            }
            trackedTargets.put(entity, new TrackedTarget(System.nanoTime(), snapshot,
                    entity.getEyePos().subtract(entity.getEntityPos()),
                    Vec3d.fromPolar(headPitch, headYaw), headYaw, headPitch));
            boolean isCrit = !mc.player.isOnGround() && mc.player.fallDistance > 0.0 && !mc.player.isSprinting();
            if (hasParticles() && onCritBurst.getValue() && isCrit) {
                spawnBurst(entity.getEntityPos().add(0, entity.getHeight() * 0.55, 0),
                        Math.max(6, burstCount.getValue().intValue() / 3), 0.14f, 550L, false);
            }
        }));

        EventListener updateEvent = UpdateEvent.getInstance().subscribe(new Listener<>(event -> {
            if (!ensureWorld()) return;
            long monotonicNow = System.nanoTime();
            Iterator<Map.Entry<LivingEntity, TrackedTarget>> it = trackedTargets.entrySet().iterator();
            while (it.hasNext()) {
                var tracked = it.next();
                LivingEntity target = tracked.getKey();
                boolean dead = target.getHealth() <= 0f || target.deathTime > 0;
                if (monotonicNow - tracked.getValue().attackedAt > TARGET_TIMEOUT || (!dead && target.isRemoved())) {
                    it.remove();
                } else if (dead) {
                    if (hasMogg()) spawnMogg(target, tracked.getValue(), monotonicNow);
                    if (hasParticles()) {
                        Vec3d center = target.getEntityPos().add(0, target.getHeight() * 0.5, 0);
                        spawnBurst(center, burstCount.getValue().intValue(), 0.24f, 1100L, true);
                        shockwaves.add(new Shockwave(target.getEntityPos().add(0, 0.08, 0), System.currentTimeMillis()));
                    }
                    it.remove();
                }
            }

            long now = System.currentTimeMillis();
            particles.removeIf(p -> now - p.spawnTime > p.lifeMs);
            shockwaves.removeIf(s -> now - s.spawnTime > 850L);
            moggMarks.removeIf(mark -> monotonicNow - mark.created >= mark.lifetime);
        }));

        EventListener renderEvent = Render3DEvent.getInstance().subscribe(new Listener<>(event -> {
            if (!ensureWorld() || (particles.isEmpty() && shockwaves.isEmpty())) return;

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

    private void spawnMogg(LivingEntity target, TrackedTarget tracked, long now) {
        if (tracked.snapshot == null) return;
        float width = Math.max(.3f, Math.min(1.1f, target.getWidth() * .95f)) * moggSize.getValue();
        EntityRenderState state = tracked.snapshot;
        Vec3d position = target.getEntityPos();
        state.x = position.x; state.y = position.y; state.z = position.z;
        state.positionOffset = null;
        state.displayName = null; state.nameLabelPos = null; state.leashDatas = null;
        state.onFire = false; state.outlineColor = 0; state.shadowRadius = 0;
        state.shadowPieces.clear();
        if (state instanceof LivingEntityRenderState living) {
            living.deathTime = 0; living.hurt = false;
        }
        Vec3d eyes = position.add(tracked.eyeOffset).add(tracked.forward.multiply(target.getWidth() * .46));
        moggMarks.add(new MoggMark(state, eyes, tracked.headYaw, tracked.headPitch, width, now,
                (long) (moggDuration.getValue() * 1_000_000_000L)));
        if (moggMarks.size() > 16) moggMarks.removeFirst();
    }

    /** Called during vanilla entity submission so skin, armor and held items render normally. */
    public void submitMoggCopies(MatrixStack matrices, WorldRenderState worldState, OrderedRenderCommandQueue queue) {
        if (!isEnabled() || !hasMogg() || !ensureWorld() || moggMarks.isEmpty()) return;
        long now = System.nanoTime();
        Vec3d camera = worldState.cameraRenderState.pos;
        for (MoggMark mark : moggMarks) {
            float opacity = FadeTimeline.opacity(now - mark.created, mark.lifetime, MOGG_FADE_IN, MOGG_FADE_OUT);
            if (opacity <= .004f) continue;
            EntityRenderState state = mark.snapshot;
            state.squaredDistanceToCamera = camera.squaredDistanceTo(state.x, state.y, state.z);
            mc.getEntityRenderDispatcher().render(state, worldState.cameraRenderState,
                    state.x - camera.x, state.y - camera.y, state.z - camera.z, matrices,
                    new GhostCommandQueue(queue, opacity));
            matrices.push();
            matrices.translate(mark.eyes.x - camera.x, mark.eyes.y - camera.y, mark.eyes.z - camera.z);
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-mark.headYaw));
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(mark.headPitch));
            float size = mark.width * (.88f + .12f * opacity);
            matrices.scale(size, size, size);
            MoggModel.submit(matrices, queue, opacity);
            matrices.pop();
        }
    }

    private record TrackedTarget(long attackedAt, EntityRenderState snapshot, Vec3d eyeOffset,
                                 Vec3d forward, float headYaw, float headPitch) {}

    private record MoggMark(EntityRenderState snapshot, Vec3d eyes, float headYaw, float headPitch,
                            float width, long created, long lifetime) {}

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
