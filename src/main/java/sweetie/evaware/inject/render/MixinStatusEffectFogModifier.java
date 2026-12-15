package sweetie.evaware.inject.render;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.render.fog.StatusEffectFogModifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import sweetie.evaware.client.features.modules.render.RemovalsModule;

@Mixin(StatusEffectFogModifier.class)
public class MixinStatusEffectFogModifier {
    @ModifyReturnValue(method = "shouldApply", at = @At("RETURN"))
    private boolean removeBadEffectFog(boolean original) {
        return original && !RemovalsModule.getInstance().isBadEffects();
    }
}
