package sweetie.evaware.client.features.modules.combat.elytratarget;

import lombok.Getter;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.Items;
import sweetie.evaware.api.event.EventListener;
import sweetie.evaware.api.event.Listener;
import sweetie.evaware.api.event.events.other.RotationUpdateEvent;
import sweetie.evaware.api.event.events.player.other.UpdateEvent;
import sweetie.evaware.api.module.Category;
import sweetie.evaware.api.module.Module;
import sweetie.evaware.api.module.ModuleRegister;
import sweetie.evaware.api.module.setting.BooleanSetting;
import sweetie.evaware.api.module.setting.SliderSetting;
import sweetie.evaware.api.utils.math.TimerUtil;
import sweetie.evaware.api.utils.player.InventoryUtil;
import sweetie.evaware.client.features.modules.combat.AuraModule;

@ModuleRegister(name = "Elytra Target", category = Category.COMBAT)
public class ElytraTargetModule extends Module {
    @Getter private static final ElytraTargetModule instance = new ElytraTargetModule();
    public final ElytraRotationProcessor elytraRotationProcessor = new ElytraRotationProcessor(this);

    private final BooleanSetting autoFirework = new BooleanSetting("Auto firework").value(false);
    private final SliderSetting fireworkDelay = new SliderSetting("Firework delay").value(400f).range(200f, 2000f).step(10f)
            .setVisible(autoFirework::getValue);
    private final BooleanSetting boostOnlyWhenBehind = new BooleanSetting("Boost when behind").value(true)
            .setVisible(autoFirework::getValue);
    private final SliderSetting boostDistance = new SliderSetting("Boost dist").value(14f).range(4f, 40f).step(1f)
            .setVisible(() -> autoFirework.getValue() && boostOnlyWhenBehind.getValue());
    private final BooleanSetting legitFirework = new BooleanSetting("Legit firework").value(false)
            .setVisible(autoFirework::getValue);

    private final InventoryUtil.ItemUsage fireworkUsage = new InventoryUtil.ItemUsage(Items.FIREWORK_ROCKET, this);
    private final TimerUtil fireworkTimer = new TimerUtil();

    public ElytraTargetModule() {
        addSettings(elytraRotationProcessor.getSettings());
        addSettings(autoFirework, fireworkDelay, boostOnlyWhenBehind, boostDistance, legitFirework);
        fireworkUsage.setUseRotation(false);
    }

    @Override
    public void onEvent() {
        EventListener rotationUpdateEvent = RotationUpdateEvent.getInstance().subscribe(new Listener<>(event -> {
            elytraRotationProcessor.processRotation();
        }));

        EventListener updateEvent = UpdateEvent.getInstance().subscribe(new Listener<>(event -> {
            handleAutoFirework();
        }));

        addEvents(rotationUpdateEvent, updateEvent);
    }

    private void handleAutoFirework() {
        if (!autoFirework.getValue() || mc.player == null || mc.world == null) return;
        if (!elytraRotationProcessor.using()) return;
        if (mc.player.isUsingItem() || mc.currentScreen != null) return;

        LivingEntity target = AuraModule.getInstance().target;
        if (target == null) return;

        double dist = mc.player.getEyePos().distanceTo(target.getEntityPos());
        if (dist <= 3.5) return;

        if (boostOnlyWhenBehind.getValue()
                && !ElytraChase.shouldBoost(mc.player.getVelocity(), target, dist, boostDistance.getValue())) {
            return;
        }

        if (fireworkTimer.finished(fireworkDelay.getValue().longValue())) {
            fireworkUsage.handleUse(legitFirework.getValue());
            fireworkTimer.reset();
        }
    }

    @Override
    public void onDisable() {
        elytraRotationProcessor.reset();
    }
}
