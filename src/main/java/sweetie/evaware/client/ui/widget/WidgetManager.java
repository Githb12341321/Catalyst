package sweetie.evaware.client.ui.widget;

import lombok.Getter;
import net.minecraft.client.gui.screen.ChatScreen;
import sweetie.evaware.api.event.Listener;
import sweetie.evaware.api.event.events.render.Render2DEvent;
import sweetie.evaware.api.system.interfaces.QuickImports;
import sweetie.evaware.client.features.modules.render.InterfaceModule;
import sweetie.evaware.client.ui.widget.overlay.*;

import java.util.ArrayList;
import java.util.List;

@Getter
public class WidgetManager implements QuickImports {
    @Getter private final static WidgetManager instance = new WidgetManager();

    private final List<Widget> widgets = new ArrayList<>();
    private final WidgetScaleMenu scaleMenu = new WidgetScaleMenu();

    public void load() {
        register(
                new WatermarkWidget(),
                new HvHHotkeysWidget(),
                new HvHPotionsWidget(),
                new KeybindsWidget(),
                new PotionsWidget(),
                new StaffsWidget(),
                new CooldownsWidget(),

                new ArmorWidget(),

                new TargetInfoWidget(),
                new TargetWidget(),
                new NotificationsWidget(),

                new MediaPlayerWidget()
        );

        InterfaceModule.getInstance().init();

        Render2DEvent.getInstance().subscribe(new Listener<>(event -> {
            if (InterfaceModule.getInstance().isEnabled()) {
                for (Widget widget : widgets) {
                    if (widget.isEnabled()) {
                        widget.prepareLayout();
                        widget.render(event);
                    }
                }
                scaleMenu.render(event.matrixStack());
            } else if (scaleMenu.isOpen()) {
                scaleMenu.close();
            }
        }));
    }

    public boolean handleClick(double mouseX, double mouseY, int button) {
        if (!(mc.currentScreen instanceof ChatScreen)) {
            if (scaleMenu.isOpen()) scaleMenu.close();
            return false;
        }

        if (scaleMenu.handleClick(mouseX, mouseY, button)) {
            return true;
        }

        if (button == 1) {
            for (int i = widgets.size() - 1; i >= 0; i--) {
                Widget widget = widgets.get(i);
                if (widget.isEnabled() && widget.getDraggable().isHovering()) {
                    scaleMenu.open(widget, mouseX, mouseY);
                    return true;
                }
            }
            scaleMenu.close();
            return false;
        }

        for (Widget widget : widgets) {
            if (widget.isEnabled() && widget.handleClick(mouseX, mouseY, button)) {
                return true;
            }
        }
        return false;
    }

    public boolean handleRelease(int button) {
        return scaleMenu.handleRelease(button);
    }

    public boolean handleScroll(double mouseX, double mouseY, double vertical) {
        return scaleMenu.handleScroll(mouseX, mouseY, vertical);
    }

    public void register(Widget... widgets) {
        this.widgets.addAll(List.of(widgets));
    }
}
