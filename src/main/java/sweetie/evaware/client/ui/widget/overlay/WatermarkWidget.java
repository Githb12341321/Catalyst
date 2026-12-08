package sweetie.evaware.client.ui.widget.overlay;

import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.util.math.MatrixStack;
import sweetie.evaware.api.system.backend.ClientInfo;
import sweetie.evaware.api.utils.color.UIColors;
import sweetie.evaware.api.utils.render.RenderUtil;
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
        float height = scaled(20f);
        float headSize = height - pad * 1.4f;
        float fontSize = scaled(7.6f);
        float subSize = scaled(6.9f);

        int fps = mc.getCurrentFps();
        int ping = getPing();
        String playerName = mc.player.getName().getString();
        String brand = ClientInfo.NAME;
        String stats = playerName + "  /  " + fps + " fps  /  " + ping + " ms";

        float brandW = getSemiBoldFont().getWidth(brand, fontSize);
        float statsW = getMediumFont().getWidth(stats, subSize);
        float sepW = Math.max(0.75f, scaled(0.8f));
        float gap = scaled(5f);

        float width = pad + headSize + gap + brandW + gap + sepW + gap + statsW + pad * 1.2f;
        float round = scaled(3.5f);

        drawGlassCard(matrixStack, x, y, width, height, round, 255, false);

        float headX = x + pad;
        float headY = y + (height - headSize) / 2f;
        RenderUtil.TEXTURE_RECT.drawHead(matrixStack, mc.player, headX, headY, headSize, headSize, scaled(1.2f), scaled(2f), Color.WHITE);

        float textX = headX + headSize + gap;
        float brandY = y + (height - fontSize) / 2f;
        getSemiBoldFont().drawText(matrixStack, brand, textX, brandY, fontSize, UIColors.textColor());

        float sepX = textX + brandW + gap;
        RenderUtil.RECT.draw(matrixStack, sepX, y + scaled(4.5f), sepW, height - scaled(9f), 0f, new Color(46, 50, 66));

        float statsX = sepX + sepW + gap;
        float statsY = y + (height - subSize) / 2f;
        getMediumFont().drawText(matrixStack, stats, statsX, statsY, subSize, UIColors.inactiveTextColor());

        getDraggable().setWidth(width);
        getDraggable().setHeight(height);
    }

    private int getPing() {
        if (mc.getNetworkHandler() == null || mc.player == null) return 0;
        PlayerListEntry entry = mc.getNetworkHandler().getPlayerListEntry(mc.player.getUuid());
        return entry != null ? entry.getLatency() : 0;
    }
}
