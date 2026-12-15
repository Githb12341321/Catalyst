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

    protected String headerTitle() { return getName().equals("Keybinds") ? "Hotkeys" : getName(); }
    protected String headerIcon() { return getName().toLowerCase(java.util.Locale.ROOT); }
    protected boolean valueFirst() { return getName().equals("Potions") || getName().equals("Keybinds") || getName().equals("Staffs"); }

    protected void drawRowIcon(MatrixStack matrices, ContainerElement element, float x, float y, float size, int alpha) {
        RenderUtil.RECT.draw(matrices, x, y, size, size, size * .5f, hudAccent((int) (alpha * .20f)));
        RenderUtil.RECT.draw(matrices, x + size * .27f, y + size * .27f, size * .46f, size * .46f,
                size * .23f, hudAccent(alpha));
    }

    @Override
    public void render(MatrixStack matrixStack) {
        if (mc.player == null) return;
        List<ContainerElement> elements = containerElements();
        widthAnimation.update();
        heightAnimation.update();
        showAnimation.update();
        boolean preview = mc.currentScreen instanceof ChatScreen;
        showAnimation.run(shouldShow() || preview ? 1.0 : 0.0, getDuration(), getEasing());
        int alpha = fullAlpha();
        float x = getDraggable().getX();
        float y = getDraggable().getY();
        float headerH = scaled(12f);
        float rowH = scaled(10.5f);
        float font = scaled(5.5f);
        float pad = scaled(4f);
        width = Math.max(scaled(66f), getSemiBoldFont().getWidth(headerTitle(), scaled(5.6f)) + scaled(25f));
        for (ContainerElement element : elements) {
            float valueWidth = getMediumFont().getWidth(element.getSecond().text(), font);
            float texts = getMediumFont().getWidth(element.getFirst(), font)
                    + (valueFirst() ? Math.max(scaled(22f), valueWidth + scaled(5f)) : valueWidth + scaled(8f));
            width = Math.max(width, texts + scaled(17f));
        }
        containerHeight = 0f;
        for (ContainerElement element : elements) containerHeight += rowH * (float) element.getAnimation().getValue();
        height = headerH + scaled(2f) + containerHeight;
        widthAnimation.run(width, getDuration(), getEasing());
        heightAnimation.run(height, getDuration(), getEasing());
        float animWidth = (float) widthAnimation.getValue();
        float animHeight = (float) heightAnimation.getValue();
        getDraggable().setWidth(animWidth);
        getDraggable().setHeight(animHeight);
        if (alpha <= 2 || animWidth < scaled(20f)) return;

        drawHudHeader(matrixStack, headerTitle(), headerIcon(), x, y, animWidth, alpha);
        ScissorUtil.start(matrixStack, x, y + headerH, animWidth, Math.max(0f, animHeight - headerH));
        float rowY = y + headerH + scaled(1.5f);
        for (ContainerElement element : elements) {
            float anim = (float) element.getAnimation().getValue();
            int rowAlpha = (int) (alpha * anim);
            RenderUtil.RECT.draw(matrixStack, x + scaled(1f), rowY, Math.max(1f, animWidth - scaled(2f)),
                    rowH - scaled(.7f), scaled(2.5f), new Color(14, 17, 27, (int) (rowAlpha * .29f)));
            drawRowIcon(matrixStack, element, x + pad, rowY + scaled(2.2f), scaled(5.5f), rowAlpha);
            float textX = x + scaled(13f);
            float textY = rowY + (rowH - font) / 2f;
            String first = element.getFirst();
            String second = element.getSecond().text();
            if (valueFirst()) {
                // A fixed value column keeps timers and key bindings aligned.
                float valueW = Math.max(scaled(22f), getMediumFont().getWidth(second, font) + scaled(5f));
                getMediumFont().drawText(matrixStack, second, textX, textY, font, hudText(rowAlpha));
                float nameX = textX + valueW;
                ScissorUtil.start(matrixStack, nameX, rowY, Math.max(1f, animWidth - (nameX - x) - pad), rowH);
                getMediumFont().drawText(matrixStack, first, nameX, textY, font, hudText(rowAlpha));
                ScissorUtil.stop(matrixStack);
            } else {
                float secondW = getMediumFont().getWidth(second, font);
                float nameW = Math.max(1f, animWidth - (textX - x) - secondW - pad * 2f);
                ScissorUtil.start(matrixStack, textX, rowY, nameW, rowH);
                getMediumFont().drawText(matrixStack, first, textX, textY, font, hudText(rowAlpha));
                ScissorUtil.stop(matrixStack);
                getMediumFont().drawText(matrixStack, second, x + animWidth - pad - secondW, textY, font, hudText(rowAlpha));
            }
            rowY += rowH * anim;
        }
        ScissorUtil.stop(matrixStack);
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
        if (currentData.isEmpty() && mc.currentScreen instanceof ChatScreen) {
            currentData = switch (getName()) {
                case "Keybinds" -> Map.of("Example Module", new ContainerElement.ColoredString("E"));
                case "Potions" -> {
                    Map<String, ContainerElement.ColoredString> preview = new LinkedHashMap<>();
                    preview.put("Speed II", new ContainerElement.ColoredString("0:41"));
                    preview.put("Strength II", new ContainerElement.ColoredString("0:39"));
                    preview.put("Invisibility", new ContainerElement.ColoredString("8:10"));
                    preview.put("Night Vision", new ContainerElement.ColoredString("0:14"));
                    yield preview;
                }
                case "Staffs" -> {
                    Map<String, ContainerElement.ColoredString> preview = new LinkedHashMap<>();
                    preview.put("Helper Example", new ContainerElement.ColoredString("00:00"));
                    preview.put("Tester Example", new ContainerElement.ColoredString("00:00"));
                    preview.put("Moder Example", new ContainerElement.ColoredString("00:00"));
                    yield preview;
                }
                case "Cooldowns" -> Map.of("Ender Pearl", new ContainerElement.ColoredString("0:10"));
                default -> Collections.emptyMap();
            };
        }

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
