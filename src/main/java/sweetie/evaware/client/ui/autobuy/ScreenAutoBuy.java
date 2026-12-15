package sweetie.evaware.client.ui.autobuy;

import lombok.Getter;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import sweetie.evaware.api.system.interfaces.QuickImports;

public class ScreenAutoBuy extends Screen implements QuickImports {
    @Getter private static final ScreenAutoBuy instance = new ScreenAutoBuy();

    protected ScreenAutoBuy() {
        super(Text.of(""));
    }

    @Override
    public void close() {
        super.close();
    }

    @Override
    protected void init() {
        super.init();
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {

    }

    @Override public boolean shouldCloseOnEsc() { return true; }
    @Override public void renderBackground(DrawContext context, int mouseX, int mouseY, float delta) {}
    @Override public boolean shouldPause() { return false; }
    @Override protected void applyBlur(DrawContext context) {}
}
