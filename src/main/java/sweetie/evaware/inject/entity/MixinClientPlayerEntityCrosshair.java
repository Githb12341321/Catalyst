package sweetie.evaware.inject.entity;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import sweetie.evaware.api.system.backend.SharedClass;
import sweetie.evaware.api.utils.rotation.RaytracingUtil;
import sweetie.evaware.api.utils.rotation.manager.Rotation;
import sweetie.evaware.api.utils.rotation.manager.RotationManager;
import sweetie.evaware.client.features.modules.combat.NoEntityTraceModule;

@Mixin(ClientPlayerEntity.class)
public class MixinClientPlayerEntityCrosshair {
    @ModifyExpressionValue(method = "getCrosshairTarget(Lnet/minecraft/entity/Entity;DDF)Lnet/minecraft/util/hit/HitResult;", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/projectile/ProjectileUtil;raycast(Lnet/minecraft/entity/Entity;Lnet/minecraft/util/math/Vec3d;Lnet/minecraft/util/math/Vec3d;Lnet/minecraft/util/math/Box;Ljava/util/function/Predicate;D)Lnet/minecraft/util/hit/EntityHitResult;"))
    private static EntityHitResult traceEntityHook(EntityHitResult original, Entity cameraEntity, double blockInteractionRange, double entityInteractionRange, float tickProgress) {
        if (original == null || original.getEntity() == null || SharedClass.player() == null) return original;

        if (NoEntityTraceModule.getInstance().shouldCancelResult(original.getEntity())) {
            return null;
        }

        return original;
    }

    @ModifyExpressionValue(method = "getCrosshairTarget(Lnet/minecraft/entity/Entity;DDF)Lnet/minecraft/util/hit/HitResult;", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/Entity;getRotationVec(F)Lnet/minecraft/util/math/Vec3d;"))
    private static Vec3d rotationVectorHook(Vec3d original, Entity cameraEntity, double blockInteractionRange, double entityInteractionRange, float tickProgress) {
        if (cameraEntity != SharedClass.player()) {
            return original;
        }

        Rotation rotation = RotationManager.getInstance().getCurrentRotation();
        return rotation != null ? rotation.getVector() : original;
    }

    @ModifyExpressionValue(method = "getCrosshairTarget(Lnet/minecraft/entity/Entity;DDF)Lnet/minecraft/util/hit/HitResult;", at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/Entity;raycast(DFZ)Lnet/minecraft/util/hit/HitResult;"))
    private static HitResult hookRaycast(HitResult original, Entity cameraEntity, double blockInteractionRange, double entityInteractionRange, float tickProgress) {
        if (cameraEntity != SharedClass.player()) {
            return original;
        }

        Rotation current = RotationManager.getInstance().getCurrentRotation();
        Rotation rotation = current != null ? current : new Rotation(cameraEntity.getYaw(tickProgress), cameraEntity.getPitch(tickProgress));

        return RaytracingUtil.raycast(rotation, Math.max(blockInteractionRange, entityInteractionRange), false, tickProgress);
    }
}
