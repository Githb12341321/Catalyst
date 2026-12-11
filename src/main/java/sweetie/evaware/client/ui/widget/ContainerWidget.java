package sweetie.evaware.client.ui.widget;

import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.text.Text;
import sweetie.evaware.api.utils.animation.AnimationUtil;
import sweetie.evaware.api.utils.animation.Easing;
import sweetie.evaware.api.utils.color.ColorUtil;
import sweetie.evaware.api.utils.color.UIColors;
import sweetie.evaware.api.utils.render.RenderUtil;
import sweetie.evaware.api.utils.render.ScissorUtil;

import java.awt.*;
import java.util.*;
import java.util.List;

@Getter
@Setter
public abstract class ContainerWidget extends Widget {
    public ContainerWidget(float x, float y) {
        super(x, y);
    }

    private final List<ContainerElement> activeElements = new ArrayList<>();

    private final AnimationUtil showAnimation = new AnimationUtil();
    private final AnimationUtil widthAnimation = new AnimationUtil();
    private final AnimationUtil heightAnimation = new AnimationUtil();
    private float width, height, containerHeight;

    public boolean shouldShow() {
        return getActiveElements().stream().anyMatch(e -> e.getAnimation().getValue() > 0.1);
    }

    public List<ContainerElement> containerElements() {
        updateActiveElements();
        return getActiveElements();
    }

    protected abstract Map<String, ContainerElement.ColoredString> getCurrentData();

    protected boolean shouldKeep(ContainerElement element, Map<String, ContainerElement.ColoredString> currentData) {
        return currentData.containsKey(element.getFirst());
    }

    private float getOffset() { return getGap() * 1.3f; }
    private float getDefaultHeight() { return getFontSize(true) + getGap() * 3f; }
    private int fullAlpha() { return (int) (showAnimation.getValue() * 255f); }
    private float getFontSize(boolean header) { return scaled(header ? 8f : 7f); }

    @Override
    public void render(MatrixStack matrixStack) {
        float x = getDraggable().getX();
        float y = getDraggable().getY();

        widthAnimation.update();
        heightAnimation.update();
        showAnimation.update();

        showAnimation.run(shouldShow() || mc.currentScreen instanceof ChatScreen ? 1.0 : 0.0, getDuration(), getEasing());

        float animWidth = (float) widthAnimation.getValue();
        float animHeight = (float) heightAnimation.getValue();
        int alpha = fullAlpha();

        float pad = scaled(6.5f);
        float headerH = scaled(17.5f);
        float titleSize = scaled(7.6f);
        float rowSize = scaled(6.7f);
        float rowH = rowSize + scaled(4.8f);
        float round = scaled(5.5f);

        List<ContainerElement> elements = containerElements();

        // Measure from the widest row plus the header count chip so the card never jumps.
        float contentW = getSemiBoldFont().getWidth(getName(), titleSize) + scaled(30f);
        for (ContainerElement element : elements) {
            float rowText = getMediumFont().getWidth(element.getFirst(), rowSize)
                    + getMediumFont().getWidth(element.getSecond().text(), rowSize);
            contentW = Math.max(contentW, rowText + scaled(24f));
        }
        width = Math.max(scaled(88f), contentW + pad * 2f);

        containerHeight = 0f;
        for (ContainerElement element : elements) {
            if (element.isValid()) containerHeight += rowH * (float) element.getAnimation().getValue();
        }
        height = headerH + (containerHeight > 0.5f ? containerHeight + scaled(5f) : 0f) + pad * 0.9f;

        drawHudCard(matrixStack, x, y, animWidth, animHeight, round, alpha);

        // Header: gradient tick, title, live count chip.
        float tickW = scaled(2.2f);
        float tickH = scaled(8.6f);
        float tickX = x + pad;
        float tickY = y + (headerH - tickH) * 0.5f;
        RenderUtil.GRADIENT_RECT.draw(matrixStack, tickX, tickY, tickW, tickH, tickW * 0.5f,
                UIColors.primary(alpha), UIColors.secondary(alpha), UIColors.primary(alpha), UIColors.secondary(alpha));

        int visibleCount = 0;
        for (ContainerElement element : elements) {
            if (element.isValid() && element.getAnimation().getValue() > 0.25) visibleCount++;
        }

        String countText = String.valueOf(visibleCount);
        float chipFont = scaled(5.8f);
        float chipW = Math.max(scaled(13f), getSemiBoldFont().getWidth(countText, chipFont) + scaled(8f));
        float chipH = scaled(10.5f);
        float chipX = x + animWidth - pad - chipW;
        float chipY = y + (headerH - chipH) * 0.5f;
        float titleX = tickX + tickW + scaled(5f);
        float titleMaxW = Math.max(scaled(10f), chipX - titleX - scaled(5f));

        ScissorUtil.start(matrixStack, titleX, y, titleMaxW, headerH);
        getSemiBoldFont().drawText(matrixStack, getName(), titleX, y + (headerH - titleSize) * 0.5f,
                titleSize, UIColors.textColor(alpha));
        ScissorUtil.stop(matrixStack);

        drawHudChip(matrixStack, chipX, chipY, chipW, chipH, chipH * 0.5f, countText, chipFont,
                UIColors.primary(alpha),
                ColorUtil.setAlpha(UIColors.primary(), (int) (alpha * 0.14f)),
                ColorUtil.setAlpha(UIColors.primary(), (int) (alpha * 0.34f)));

        drawHudDivider(matrixStack, x + pad, y + headerH - scaled(0.4f),
                Math.max(1f, animWidth - pad * 2f), alpha);

        ScissorUtil.start(matrixStack, x, y, animWidth, animHeight);

        float rowY = y + headerH + scaled(4f);
        float baseline = (rowH - rowSize) * 0.5f;
        float nameX = x + pad;
        float valueRight = x + animWidth - pad;

        for (ContainerElement element : elements) {
            String first = element.getFirst();
            String second = element.getSecond().text();
            float anim = (float) element.getAnimation().getValue();
            float slide = scaled(2f) * (1f - anim);
            int elementAlpha = (int) (anim * showAnimation.getValue() * 255f);

            Color valueColor = element.getSecond().color.equals(Color.WHITE)
                    || element.getSecond().color.equals(UIColors.textColor())
                    ? UIColors.inactiveTextColor(elementAlpha)
                    : ColorUtil.setAlpha(element.getSecond().color, elementAlpha);

            // Bullet inherits the value colour so status widgets stay readable at a glance.
            float dot = scaled(3f);
            float dotX = nameX + scaled(0.5f);
            float dotY = rowY + (rowH - dot) * 0.5f;
            RenderUtil.RECT.draw(matrixStack, dotX, dotY, dot, dot, dot * 0.5f,
                    ColorUtil.setAlpha(valueColor, (int) (elementAlpha * 0.85f)));

            float secondW = getMediumFont().getWidth(second, rowSize);
            float nameAreaX = nameX + scaled(8f);
            float nameMaxW = Math.max(scaled(10f), valueRight - secondW - scaled(7f) - nameAreaX);

            ScissorUtil.start(matrixStack, nameAreaX, rowY, nameMaxW, rowH);
            getMediumFont().drawText(matrixStack, first, nameAreaX, rowY + baseline - slide, rowSize,
                    UIColors.textColor(elementAlpha));
            ScissorUtil.stop(matrixStack);

            getMediumFont().drawText(matrixStack, second, valueRight - secondW, rowY + baseline - slide, rowSize, valueColor);

            rowY += rowH * anim;
        }

        ScissorUtil.stop(matrixStack);

        widthAnimation.run(width, getDuration(), getEasing());
        heightAnimation.run(height, getDuration(), getEasing());

        getDraggable().setWidth((float) widthAnimation.getValue());
        getDraggable().setHeight((float) heightAnimation.getValue());
    }

    public void addHeight(float value) {
        containerHeight += value;
        height = getDefaultHeight() + containerHeight + getOffset();
    }

    public void updateWidth(String first, String second, float gap) {
        float fontSize = getFontSize(false);
        float firstWidth = getMediumFont().getWidth(first, fontSize);
        float secondWidth = getMediumFont().getWidth(second, fontSize);
        float total = firstWidth + gap + secondWidth;
        if (total > width) {
            width = total;
        }
    }

    private void updateActiveElements() {
        Easing easing = getEasing();
        long duration = getDuration();

        for (ContainerElement element : activeElements) {
            element.getAnimation().update();
        }

        Map<String, ContainerElement.ColoredString> currentData = getCurrentData();
        if (currentData == null) currentData = Collections.emptyMap();

        Map<String, ContainerElement> lookup = new HashMap<>(activeElements.size() * 2 + 1);
        for (ContainerElement e : activeElements) {
            lookup.put(e.getFirst(), e);
        }

        for (Map.Entry<String, ContainerElement.ColoredString> entry : currentData.entrySet()) {
            String name = entry.getKey();
            ContainerElement.ColoredString value = entry.getValue();

            ContainerElement element = lookup.get(name);
            if (element == null) {
                ContainerElement newElement = new ContainerElement(name, value);
                newElement.getAnimation().run(1.0, duration, easing);
                activeElements.add(newElement);
                lookup.put(name, newElement);
            } else {
                if (!element.getSecond().equals(value)) {
                    element.setSecond(value);
                }
                element.setValid(true);
            }
        }

        Iterator<ContainerElement> iterator = activeElements.iterator();
        while (iterator.hasNext()) {
            ContainerElement element = iterator.next();
            AnimationUtil anim = element.getAnimation();

            if (!shouldKeep(element, currentData)) {
                element.setValid(false);
                anim.run(0.0, duration, easing);
                if (anim.getValue() <= 0.1) {
                    iterator.remove();
                }
            } else if (element.isValid()) {
                anim.run(1.0, duration, easing);
            }
        }
    }

    @Setter
    @Getter
    public static class ContainerElement {
        private String first;
        private ColoredString second;
        private boolean valid = true;

        private final AnimationUtil animation = new AnimationUtil();

        public ContainerElement(String first, ColoredString second) {
            this.first = first;
            this.second = second;
        }

        @Getter
        @Accessors(fluent = true)
        public static class ColoredString {
            private final String text;
            private final Color color;

            public ColoredString(String text, Color color) {
                this.text = text;
                this.color = color;
            }

            public ColoredString(String text) {
                this(text, UIColors.textColor());
            }
        }
    }
}
