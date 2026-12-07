package sweetie.evaware.client.ui.widget.overlay;

import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.util.math.MatrixStack;
import sweetie.evaware.api.system.backend.ClientInfo;
import sweetie.evaware.api.utils.color.ColorUtil;
import sweetie.evaware.api.utils.color.UIColors;
import sweetie.evaware.api.utils.media.MediaService;
import sweetie.evaware.api.utils.render.RenderUtil;
import sweetie.evaware.client.features.modules.render.MediaPlayerModule;
import sweetie.evaware.client.ui.widget.Widget;

import java.awt.*;

public class WatermarkWidget extends Widget {
    @Override
    public String getName() {
        return "Watermark";
    }

    public WatermarkWidget() {
        super(8f, 8f);
        setEnabled(true);
    }

    @Override
    public void render(MatrixStack matrixStack) {
        if (mc.player == null) return;

        float x = getDraggable().getX();
        float y = getDraggable().getY();
        float pad = scaled(4.5f);
        float height = scaled(22f);
        float headSize = height - pad * 1.4f;
        float fontSize = scaled(7.8f);
        float subSize = scaled(7.0f);

        int fps = mc.getCurrentFps();
        int ping = getPing();
        String playerName = mc.player.getName().getString();
        String brand = ClientInfo.NAME;
        String stats = playerName + "  •  " + fps + " fps  •  " + ping + " ms";

        float brandW = getSemiBoldFont().getWidth(brand, fontSize);
        float statsW = getMediumFont().getWidth(stats, subSize);
        float dotSize = scaled(3.2f);
        float sepW = scaled(1f);
        float gap = scaled(5f);

        float width = pad + headSize + gap + brandW + gap + sepW + gap + statsW + pad * 1.2f;
        float round = scaled(6.5f);

        drawGlassCard(matrixStack, x, y, width, height, round, 255, false);

        float headX = x + pad;
        float headY = y + (height - headSize) / 2f;
        RenderUtil.TEXTURE_RECT.drawHead(matrixStack, mc.player, headX, headY, headSize, headSize, scaled(1.2f), scaled(2.5f), Color.WHITE);

        // Live online / beat indicator dot on corner of head
        float beat = MediaPlayerModule.getInstance().isEnabled() && MediaPlayerModule.getInstance().beatPulse.getValue()
                ? MediaService.getInstance().getBeatPulse() : 0f;
        Color dotColor = ColorUtil.interpolate(UIColors.positiveColor(), UIColors.secondary(), beat);
        RenderUtil.RECT.draw(matrixStack, headX + headSize - dotSize * 0.7f, headY + headSize - dotSize * 0.7f,
                dotSize, dotSize, dotSize * 0.5f, dotColor);

        float textX = headX + headSize + gap;
        float brandY = y + (height - fontSize) / 2f;
        getSemiBoldFont().drawGradientText(matrixStack, brand, textX, brandY, fontSize, UIColors.primary(), UIColors.secondary(), brandW / 3.5f);

        float sepX = textX + brandW + gap;
        RenderUtil.RECT.draw(matrixStack, sepX, y + scaled(5f), sepW, height - scaled(10f), sepW * 0.5f,
                ColorUtil.setAlpha(UIColors.inactiveTextColor(), 85));

        float statsX = sepX + sepW + gap;
        float statsY = y + (height - subSize) / 2f;
        getMediumFont().drawText(matrixStack, stats, statsX, statsY, subSize, UIColors.textColor());

        getDraggable().setWidth(width);
        getDraggable().setHeight(height);
    }

    private int getPing() {
        if (mc.getNetworkHandler() == null || mc.player == null) return 0;
        PlayerListEntry entry = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
        return entry != null ? entry.getLatency() : 0;
    }
}
