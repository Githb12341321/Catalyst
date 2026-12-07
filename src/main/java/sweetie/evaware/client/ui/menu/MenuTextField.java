package sweetie.evaware.client.ui.menu;

import lombok.Getter;
import lombok.Setter;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;
import sweetie.evaware.api.system.interfaces.QuickImports;
import sweetie.evaware.api.utils.animation.AnimationUtil;
import sweetie.evaware.api.utils.animation.Easing;
import sweetie.evaware.api.utils.color.ColorUtil;
import sweetie.evaware.api.utils.color.UIColors;
import sweetie.evaware.api.utils.math.MouseUtil;
import sweetie.evaware.api.utils.render.RenderUtil;
import sweetie.evaware.api.utils.render.ScissorUtil;
import sweetie.evaware.api.utils.render.fonts.Font;
import sweetie.evaware.api.utils.render.fonts.Fonts;

import java.awt.*;
import java.util.function.Consumer;
import java.util.function.Predicate;

@Getter
public class MenuTextField implements QuickImports {
    private final String placeholder;
    private final int maxLength;
    private final boolean masked;
    private final Predicate<Character> charFilter;

    @Setter private Runnable onEnter;
    @Setter private Consumer<String> onChange;

    private String text = "";
    private int cursorPos = 0;
    private float scrollX = 0f;
    @Setter private boolean focused = false;

    @Setter private float x, y, width, height;
    private final AnimationUtil focusAnimation = new AnimationUtil();

    public MenuTextField(String placeholder, int maxLength, boolean masked, Predicate<Character> charFilter) {
        this.placeholder = placeholder;
        this.maxLength = maxLength;
        this.masked = masked;
        this.charFilter = charFilter;
    }

    public void setText(String value) {
        String safe = value == null ? "" : value;
        if (safe.length() > maxLength) safe = safe.substring(0, maxLength);
        this.text = safe;
        this.cursorPos = safe.length();
        this.scrollX = 0f;
        if (onChange != null) onChange.accept(this.text);
    }

    public void render(MatrixStack matrices, float alphaRatio, float fontSize) {
        focusAnimation.update();
        focusAnimation.run(focused ? 1.0 : 0.0, 220, Easing.EXPO_OUT, true);
        float focusAnim = (float) focusAnimation.getValue();

        int a = MathHelper.clamp((int) (alphaRatio * 255f), 0, 255);
        float round = Math.min(height * 0.30f, 7f);

        Color fill = UIColors.widgetBlur(Math.max(120, (int) ((170 + 35 * focusAnim) * alphaRatio)));
        Color border = ColorUtil.setAlpha(
                ColorUtil.interpolate(UIColors.inactiveTextColor(), UIColors.primary(), 0.25f + 0.75f * focusAnim),
                (int) ((35 + 145 * focusAnim) * alphaRatio)
        );
        MenuBackground.drawGlassSurface(matrices, x, y, width, height, round, fill, border);

        Font font = Fonts.SF_MEDIUM;
        float padX = Math.max(7f, height * 0.34f);
        float innerW = Math.max(8f, width - padX * 2f);
        float textY = y + height * 0.5f - fontSize * 0.5f;

        String display = getDisplayText();
        String beforeCursor = display.substring(0, Math.min(cursorPos, display.length()));
        float cursorOffset = font.getWidth(beforeCursor, fontSize);
        float totalW = font.getWidth(display, fontSize);

        if (cursorOffset - scrollX > innerW - 3f) {
            scrollX = cursorOffset - innerW + 3f;
        } else if (cursorOffset - scrollX < 0f) {
            scrollX = Math.max(0f, cursorOffset);
        }
        if (totalW <= innerW) {
            scrollX = 0f;
        }

        ScissorUtil.start(matrices, x + padX - 1f, y + 1f, innerW + 2f, height - 2f);
        if (text.isEmpty()) {
            font.drawText(matrices, placeholder, x + padX, textY, fontSize, UIColors.inactiveTextColor((int) (a * 0.85f)));
        } else {
            font.drawText(matrices, display, x + padX - scrollX, textY, fontSize, UIColors.textColor(a));
        }

        if (focused && (System.currentTimeMillis() % 1000L) < 520L) {
            float cx = x + padX + cursorOffset - scrollX;
            float ch = fontSize * 1.15f;
            float cy = y + height * 0.5f - ch * 0.5f;
            RenderUtil.RECT.draw(matrices, cx, cy, 1.1f, ch, 0f, UIColors.primary(a));
        }
        ScissorUtil.stop(matrices);
    }

    private String getDisplayText() {
        if (!masked || text.isEmpty()) return text;
        return "*".repeat(text.length());
    }

    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button != 0) return false;
        boolean hit = MouseUtil.isHovered(mouseX, mouseY, x, y, width, height);
        focused = hit;
        if (hit) {
            cursorPos = text.length();
        }
        return hit;
    }

    public boolean keyPressed(int keyCode, int modifiers) {
        if (!focused) return false;

        boolean ctrl = (modifiers & GLFW.GLFW_MOD_CONTROL) != 0;

        if (ctrl && keyCode == GLFW.GLFW_KEY_V) {
            paste(mc.keyboard.getClipboard());
            return true;
        }
        if (ctrl && keyCode == GLFW.GLFW_KEY_C) {
            if (!text.isEmpty() && !masked) {
                mc.keyboard.setClipboard(text);
            }
            return true;
        }
        if (ctrl && keyCode == GLFW.GLFW_KEY_A) {
            cursorPos = text.length();
            return true;
        }
        if (ctrl && keyCode == GLFW.GLFW_KEY_BACKSPACE) {
            setText("");
            return true;
        }

        switch (keyCode) {
            case GLFW.GLFW_KEY_BACKSPACE -> {
                if (cursorPos > 0 && !text.isEmpty()) {
                    text = text.substring(0, cursorPos - 1) + text.substring(cursorPos);
                    cursorPos--;
                    if (onChange != null) onChange.accept(text);
                }
                return true;
            }
            case GLFW.GLFW_KEY_DELETE -> {
                if (cursorPos < text.length()) {
                    text = text.substring(0, cursorPos) + text.substring(cursorPos + 1);
                    if (onChange != null) onChange.accept(text);
                }
                return true;
            }
            case GLFW.GLFW_KEY_LEFT -> {
                cursorPos = Math.max(0, cursorPos - 1);
                return true;
            }
            case GLFW.GLFW_KEY_RIGHT -> {
                cursorPos = Math.min(text.length(), cursorPos + 1);
                return true;
            }
            case GLFW.GLFW_KEY_HOME -> {
                cursorPos = 0;
                return true;
            }
            case GLFW.GLFW_KEY_END -> {
                cursorPos = text.length();
                return true;
            }
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
                if (onEnter != null) onEnter.run();
                return true;
            }
            case GLFW.GLFW_KEY_ESCAPE -> {
                focused = false;
                return true;
            }
        }
        return false;
    }

    public boolean charTyped(char chr) {
        if (!focused) return false;
        if (chr < 32 || chr == 127) return false;
        if (charFilter != null && !charFilter.test(chr)) return false;
        if (text.length() >= maxLength) return true;

        text = text.substring(0, cursorPos) + chr + text.substring(cursorPos);
        cursorPos++;
        if (onChange != null) onChange.accept(text);
        return true;
    }

    private void paste(String clipboard) {
        if (clipboard == null || clipboard.isEmpty()) return;
        StringBuilder filtered = new StringBuilder();
        for (int i = 0; i < clipboard.length(); i++) {
            char c = clipboard.charAt(i);
            if (c < 32 || c == 127) continue;
            if (charFilter != null && !charFilter.test(c)) continue;
            if (text.length() + filtered.length() >= maxLength) break;
            filtered.append(c);
        }
        if (filtered.isEmpty()) return;
        text = text.substring(0, cursorPos) + filtered + text.substring(cursorPos);
        cursorPos += filtered.length();
        if (onChange != null) onChange.accept(text);
    }
}
