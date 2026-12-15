package sweetie.evaware.client.features.modules.player;

import lombok.Getter;
import net.minecraft.item.Items;
import net.minecraft.util.Hand;
import sweetie.evaware.api.event.Listener;
import sweetie.evaware.api.event.events.player.other.UpdateEvent;
import sweetie.evaware.api.module.Category;
import sweetie.evaware.api.module.Module;
import sweetie.evaware.api.module.ModuleRegister;
import sweetie.evaware.api.module.setting.BooleanSetting;
import sweetie.evaware.api.module.setting.SliderSetting;
import sweetie.evaware.api.utils.pve.ChestLooting;
import sweetie.evaware.api.utils.pve.FishingCycle;

@ModuleRegister(name = "AutoFish", category = Category.PLAYER)
public class AutoFishModule extends Module {
    @Getter private static final AutoFishModule instance = new AutoFishModule();
    private final BooleanSetting autoCast = new BooleanSetting("Auto cast").value(true);
    private final BooleanSetting stopFull = new BooleanSetting("Stop when full").value(true);
    private final BooleanSetting protectRod = new BooleanSetting("Protect rod").value(true);
    private final SliderSetting reaction = new SliderSetting("Reaction ms").value(150f).range(0f, 700f).step(25f);
    private final SliderSetting castDelay = new SliderSetting("Recast ms").value(800f).range(250f, 3000f).step(50f);
    private final SliderSetting timeout = new SliderSetting("Recast timeout seconds").value(60f).range(0f, 120f).step(5f);
    private final FishingCycle cycle = new FishingCycle();

    public AutoFishModule() { addSettings(autoCast, stopFull, protectRod, reaction, castDelay, timeout); }
    @Override public void onEnable() { pause(); }
    @Override public void onDisable() { pause(); }
    private void pause() { cycle.reset(ChestLooting.now(), castDelay.getValue().longValue()); }
    private Hand rodHand() {
        if (mc.player.getMainHandStack().isOf(Items.FISHING_ROD)) return Hand.MAIN_HAND;
        return mc.player.getOffHandStack().isOf(Items.FISHING_ROD) ? Hand.OFF_HAND : null;
    }
    private boolean available() {
        if (mc.player == null || mc.world == null || mc.interactionManager == null || mc.currentScreen != null
                || !mc.player.isAlive() || mc.player.isUsingItem()) return false;
        Hand hand = rodHand();
        if (hand == null) return false;
        var rod = mc.player.getStackInHand(hand);
        if (protectRod.getValue() && rod.isDamageable() && rod.getMaxDamage() - rod.getDamage() <= 2) return false;
        return !stopFull.getValue() || mc.player.getInventory().getEmptySlot() >= 0;
    }
    @Override public void onEvent() {
        addEvents(UpdateEvent.getInstance().subscribe(new Listener<>(event -> {
            if (!available()) { pause(); return; }
            var bobber = mc.player.fishHook;
            if (bobber != null && bobber.caughtFish) cycle.splash(ChestLooting.now(), bobber.getId(), reaction.getValue().longValue());
            FishingCycle.Action action = cycle.tick(ChestLooting.now(), bobber == null ? -1 : bobber.getId(),
                    autoCast.getValue(), castDelay.getValue().longValue(), timeout.getValue().longValue() * 1000L);
            if (action != FishingCycle.Action.NONE) {
                Hand hand = rodHand();
                mc.interactionManager.interactItem(mc.player, hand);
                mc.player.swingHand(hand);
            }
        })));
    }
}
