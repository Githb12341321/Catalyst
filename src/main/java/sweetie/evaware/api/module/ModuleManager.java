package sweetie.evaware.api.module;

import lombok.Getter;
import sweetie.evaware.client.features.modules.combat.*;
import sweetie.evaware.client.features.modules.combat.elytratarget.ElytraTargetModule;
import sweetie.evaware.client.features.modules.movement.*;
import sweetie.evaware.client.features.modules.movement.fly.FlightModule;
import sweetie.evaware.client.features.modules.movement.nitrofirework.NitroFireworkModule;
import sweetie.evaware.client.features.modules.movement.noslow.NoSlowModule;
import sweetie.evaware.client.features.modules.movement.speed.SpeedModule;
import sweetie.evaware.client.features.modules.movement.spider.SpiderModule;
import sweetie.evaware.client.features.modules.other.*;
import sweetie.evaware.client.features.modules.player.*;
import sweetie.evaware.client.features.modules.render.*;
import sweetie.evaware.client.features.modules.render.motionblur.MotionBlurModule;
import sweetie.evaware.client.features.modules.render.nametags.NameTagsModule;
import sweetie.evaware.client.features.modules.render.particles.ParticlesModule;
import sweetie.evaware.client.features.modules.render.targetesp.TargetEspModule;

import java.util.ArrayList;
import java.util.List;

@Getter
public class ModuleManager {
    @Getter private final static ModuleManager instance = new ModuleManager();

    private final List<Module> modules = new ArrayList<>();

    public void load() {
        register(
                SprintModule.getInstance(),
                AirStuckModule.getInstance(),
                AntiBotModule.getInstance(),
                CriticalsModule.getInstance(),
                ClickGUIModule.getInstance(),
                AmbienceModule.getInstance(),
                StrafeModule.getInstance(),
                NoJumpDelayModule.getInstance(),
                AuraModule.getInstance(),
                AutoRespawnModule.getInstance(),
                InterfaceModule.getInstance(),
                AutoLeaveModule.getInstance(),
                NameTagsModule.getInstance(),
                AutoToolModule.getInstance(),
                ChestStealerModule.getInstance(),
                AutoFishModule.getInstance(),
                NeuroBaritoneModule.getInstance(),
                AutoWardenModule.getInstance(),
                AppleFarmerModule.getInstance(),
                TPAcceptModule.getInstance(),
                VelocityModule.getInstance(),
                NoSlowModule.getInstance(),
                AutoTotemModule.getInstance(),
                AutoGAppleModule.getInstance(),
                InventoryMoveModule.getInstance(),
                ItemSwapModule.getInstance(),
                RemovalsModule.getInstance(),
                ClickPearlModule.getInstance(),
                ElytraSwapModule.getInstance(),
                ElytraMotionModule.getInstance(),
                NitroFireworkModule.getInstance(),
                SwingAnimationModule.getInstance(),
                ViewModelModule.getInstance(),
                SpeedModule.getInstance(),
                AutoBuffModule.getInstance(),
                JoinerModule.getInstance(),
                CameraClipModule.getInstance(),
                PointersModule.getInstance(),
                MouseTweaksModule.getInstance(),
                NoDesyncModule.getInstance(),
                TimerModule.getInstance(),
                AssistantModule.getInstance(),
                ElytraTargetModule.getInstance(),
                AutoExplosionModule.getInstance(),
                CrystalAuraModule.getInstance(),
                NoWebModule.getInstance(),
                NoClipModule.getInstance(),
                PredictionsModule.getInstance(),
                NoFriendHurtModule.getInstance(),
                NoEntityTraceModule.getInstance(),
                ParticlesModule.getInstance(),
                RecorderModule.getInstance(),
                HitboxDesyncModule.getInstance(),
                FastBreakModule.getInstance(),
                TapeMouseModule.getInstance(),
                SeeInvisiblesModule.getInstance(),
                HealthResolverModule.getInstance(),
                StreamerModule.getInstance(),
                JumpCircleModule.getInstance(),
                ToggleSoundsModule.getInstance(),
                MotionBlurModule.getInstance(),
                DisablerModule.getInstance(),
                UnHookModule.getInstance(),
                NightVisionModule.getInstance(),
                SkyShaderModule.getInstance(),
                NoServerPackModule.getInstance(),
                AuctionHelperModule.getInstance(),
                TrailsModule.getInstance(),
                CrosshairModule.getInstance(),
                TargetEspModule.getInstance(),
                MediaPlayerModule.getInstance(),
                KillEffectsModule.getInstance(),
                SpiderModule.getInstance(),
                FlightModule.getInstance(),
                RouletteModule.getInstance()
        );

        modules.sort((a, b) -> a.getName().compareToIgnoreCase(b.getName()));
    }

    public void register(Module... modules) {
        this.modules.addAll(List.of(modules));
    }
}
