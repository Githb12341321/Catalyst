package sweetie.evaware.inject.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import sweetie.evaware.client.ui.menu.CustomMainMenuScreen;

@Mixin(TitleScreen.class)
public abstract class MixinTitleScreen extends Screen {
    protected MixinTitleScreen(Text title) {
        super(title);
    }

    @Inject(method = "init", at = @At("RETURN"))
    private void addCatalystMenuButton(CallbackInfo ci) {
        this.addDrawableChild(ButtonWidget.builder(Text.literal("Catalyst GUI"), button -> {
            CustomMainMenuScreen.setUseVanillaMenu(false);
            MinecraftClient.getInstance().setScreen(CustomMainMenuScreen.getInstance());
        }).dimensions(this.width - 104, 8, 96, 20).build());
    }
}
