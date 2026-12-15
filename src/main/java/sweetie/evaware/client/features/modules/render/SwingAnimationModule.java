package sweetie.evaware.client.features.modules.render;

import lombok.Getter;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.CrossbowItem;
import net.minecraft.item.ItemDisplayContext;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Arm;
import net.minecraft.util.Hand;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import sweetie.evaware.api.module.Category;
import sweetie.evaware.api.module.Module;
import sweetie.evaware.api.module.ModuleRegister;
import sweetie.evaware.api.module.setting.BooleanSetting;
import sweetie.evaware.api.module.setting.SliderSetting;
import sweetie.evaware.api.module.setting.ModeSetting;
import sweetie.evaware.client.features.modules.combat.AuraModule;

@ModuleRegister(name = "Swing Animation", category = Category.RENDER)
public class SwingAnimationModule extends Module {
    @Getter private static final SwingAnimationModule instance = new SwingAnimationModule();

    public final ModeSetting mode = new ModeSetting("Mode").value("Phonk").values(
            "Phonk", "Spin", "Swipe", "Smooth", "Exhibition", "Sigma", "Astolfo",
            "Bonk", "Punch", "Twist", "Wave", "Down", "Uppercut", "Helicopter", "Barrel",
            "Mode 1", "Mode 2", "Mode 3", "Mode 4", "Mode 5"
    );
    private final BooleanSetting auraOnly = new BooleanSetting("Only with aura").value(false);
    public final SliderSetting strength = new SliderSetting("Strength").value(20f).range(20f,75f).step(0.1f).setVisible(() -> !mode.is("Mode 1") && !mode.is("Mode 5"));

    public final BooleanSetting slow = new BooleanSetting("Slow").value(false);
    public final SliderSetting speed = new SliderSetting("Speed").value(12f).range(1f,50f).step(1f).setVisible(slow::getValue);

    public SwingAnimationModule() {
        addSettings(mode, auraOnly, strength, slow, speed);
    }

    @Override
    public void onEvent() {

    }

    private void handleSwordAnim(MatrixStack matrices, float swingProgress, Arm arm) {
        float g = MathHelper.sin(MathHelper.sqrt(swingProgress) * 3.1415927F);
        float anim = (float) Math.sin(swingProgress * (Math.PI / 2) * 2);
        float isLeft = arm == Arm.LEFT ? -1f : 1f;

        switch (mode.getValue()) {
            case "Phonk" -> {
                applyEquipOffset(matrices, arm, 0);
                matrices.translate(isLeft * -0.14f * g, -0.05f * g, -0.18f * anim);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(isLeft * (48f + 22f * g)));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(isLeft * (-18f - 16f * g)));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-62f - strength.getValue() * 0.9f * anim));
            }
            case "Spin" -> {
                applyEquipOffset(matrices, arm, 0);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(isLeft * 65f));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-55f - swingProgress * 360f));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(isLeft * (-20f * g)));
            }
            case "Mode 1" -> {
                applyEquipOffset(matrices, arm, 0);
                applySwingOffset(matrices, arm, swingProgress);
            }
            case "Mode 2" -> {
                applyEquipOffset(matrices, arm, 0);
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(50f));
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(isLeft * -60f));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(isLeft * (110f + strength.getValue() * g)));
            }
            case "Mode 3" -> {
                applyEquipOffset(matrices, arm, 0);
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(50f));
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(isLeft * (-30f * (1f - g) - 30f + (strength.getValue() - 20f) * g)));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(isLeft * 110f));
            }
            case "Mode 4" -> {
                applyEquipOffset(matrices, arm, 0);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(isLeft * 90f));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(isLeft * -30f));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-90f - strength.getValue() * anim + 10f));
            }
            case "Mode 5" -> {
                float rotation = swingProgress * -360f;
                applyEquipOffset(matrices, arm, 0);
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(rotation));
            }
            case "Swipe" -> {
                applyEquipOffset(matrices, arm, 0);
                matrices.translate(isLeft * (-0.22f * anim), 0.08f * anim, -0.14f * g);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(isLeft * (32f + 42f * g)));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(isLeft * (28f + strength.getValue() * 0.85f * g)));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-48f - 45f * anim));
            }
            case "Smooth" -> {
                applyEquipOffset(matrices, arm, 0);
                matrices.translate(isLeft * (-0.08f * anim), -0.04f * anim, -0.10f * anim);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(isLeft * (42f - 18f * anim)));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(isLeft * (-12f - strength.getValue() * 0.45f * anim)));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-40f - strength.getValue() * 0.75f * anim));
            }
            case "Exhibition" -> {
                applyEquipOffset(matrices, arm, 0);
                matrices.translate(0.0f, -0.06f * g, -0.08f * g);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(isLeft * 45f));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-35f - strength.getValue() * 1.15f * g));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(isLeft * (-14f - 22f * g)));
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(isLeft * (-35f)));
            }
            case "Sigma" -> {
                applyEquipOffset(matrices, arm, 0);
                matrices.translate(isLeft * 0.04f, -0.12f * anim, -0.06f * g);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(isLeft * 52f));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(isLeft * (-24f + 10f * g)));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-58f - strength.getValue() * 0.9f * g));
            }
            case "Astolfo" -> {
                applyEquipOffset(matrices, arm, 0);
                matrices.translate(isLeft * (-0.12f * g), 0.04f * g, -0.12f * anim);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(isLeft * (60f - 28f * g)));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(isLeft * (18f - 36f * g)));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-50f - strength.getValue() * 0.85f * g));
            }
            case "Bonk" -> {
                applyEquipOffset(matrices, arm, 0);
                matrices.translate(0.0f, 0.16f * (1f - swingProgress) * anim, -0.16f * g);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(isLeft * 12f));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-15f - (65f + strength.getValue() * 0.8f) * g));
            }
            case "Punch" -> {
                applyEquipOffset(matrices, arm, 0);
                matrices.translate(isLeft * (-0.10f * anim), -0.04f * g, -0.34f * anim);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(isLeft * (20f * anim)));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-32f - strength.getValue() * 0.55f * anim));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(isLeft * (-15f * anim)));
            }
            case "Twist" -> {
                applyEquipOffset(matrices, arm, 0);
                matrices.translate(isLeft * (-0.06f * anim), 0.02f * anim, -0.12f * anim);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(isLeft * (35f * anim)));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(isLeft * (strength.getValue() * 2.4f * anim)));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-45f - strength.getValue() * 0.8f * g));
            }
            case "Wave" -> {
                float wave = MathHelper.sin(swingProgress * (float) (Math.PI * 2.0));
                applyEquipOffset(matrices, arm, 0);
                matrices.translate(isLeft * (0.14f * wave), 0.10f * anim, -0.12f * g);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(isLeft * (36f + 26f * wave)));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(isLeft * (-22f * wave)));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-46f - strength.getValue() * 0.85f * anim));
            }
            case "Down" -> {
                applyEquipOffset(matrices, arm, 0);
                matrices.translate(isLeft * (-0.05f * g), -0.22f * g, -0.10f * g);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(isLeft * 28f));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-70f - strength.getValue() * 0.7f * g));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(isLeft * (-18f * g)));
            }
            case "Uppercut" -> {
                applyEquipOffset(matrices, arm, 0);
                matrices.translate(isLeft * (-0.10f * g), -0.18f + 0.34f * g, -0.16f * anim);
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(isLeft * (25f + 20f * g)));
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-95f + (55f + strength.getValue() * 0.6f) * g));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(isLeft * (16f * g)));
            }
            case "Helicopter" -> {
                applyEquipOffset(matrices, arm, 0);
                matrices.translate(0.0f, 0.04f * anim, -0.12f * anim);
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-35f - strength.getValue() * 0.4f));
                matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(isLeft * swingProgress * 360f));
            }
            case "Barrel" -> {
                applyEquipOffset(matrices, arm, 0);
                matrices.translate(0.0f, 0.0f, -0.10f * anim);
                matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-30f - strength.getValue() * 0.35f * anim));
                matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(isLeft * swingProgress * -360f));
            }
        }
    }



    public void handleRenderItem(AbstractClientPlayerEntity player, float tickDelta, float pitch, Hand hand, float swingProgress, ItemStack item, float equipProgress, MatrixStack matrices, OrderedRenderCommandQueue queue, int light) {
        if (!player.isUsingSpyglass()) {
            boolean bl = hand == Hand.MAIN_HAND;
            Arm arm = bl ? player.getMainArm() : player.getMainArm().getOpposite();
            matrices.push();
            if (item.isOf(Items.CROSSBOW)) {
                boolean bl2 = CrossbowItem.isCharged(item);
                boolean bl3 = arm == Arm.RIGHT;
                int i = bl3 ? 1 : -1;
                ViewModelModule viewModel = ViewModelModule.getInstance();
                if (viewModel.isEnabled()) {
                    if (bl3) {
                        matrices.translate(viewModel.rightX.getValue().doubleValue(), viewModel.rightY.getValue().doubleValue(), viewModel.rightZ.getValue().doubleValue());
                    } else {
                        matrices.translate(-viewModel.leftX.getValue().doubleValue(), viewModel.leftY.getValue().doubleValue(), viewModel.leftZ.getValue().doubleValue());
                    }
                }
                if (player.isUsingItem() && player.getItemUseTimeLeft() > 0 && player.getActiveHand() == hand) {
                    this.applyEquipOffset(matrices, arm, equipProgress);
                    matrices.translate((float) i * -0.4785682F, -0.094387F, 0.05731531F);
                    matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-11.935F));
                    matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((float) i * 65.3F));
                    matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees((float) i * -9.785F));
                    float f = (float) item.getMaxUseTime(mc.player) - ((float) mc.player.getItemUseTimeLeft() - tickDelta + 1.0F);
                    float g = f / (float) CrossbowItem.getPullTime(item, mc.player);
                    if (g > 1.0F) {
                        g = 1.0F;
                    }

                    if (g > 0.1F) {
                        float h = MathHelper.sin((f - 0.1F) * 1.3F);
                        float j = g - 0.1F;
                        float k = h * j;
                        matrices.translate(k * 0.0F, k * 0.004F, k * 0.0F);
                    }

                    matrices.translate(g * 0.0F, g * 0.0F, g * 0.04F);
                    matrices.scale(1.0F, 1.0F, 1.0F + g * 0.2F);
                    matrices.multiply(RotationAxis.NEGATIVE_Y.rotationDegrees((float) i * 45.0F));
                } else {
                    float fx = -0.4F * MathHelper.sin(MathHelper.sqrt(swingProgress) * (float) Math.PI);
                    float gx = 0.2F * MathHelper.sin(MathHelper.sqrt(swingProgress) * (float) (Math.PI * 2));
                    float h = -0.2F * MathHelper.sin(swingProgress * (float) Math.PI);
                    matrices.translate((float) i * fx, gx, h);
                    this.applyEquipOffset(matrices, arm, equipProgress);
                    this.applySwingOffset(matrices, arm, swingProgress);
                    if (bl2 && swingProgress < 0.001F && bl) {
                        matrices.translate((float) i * -0.641864F, 0.0F, 0.0F);
                        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((float) i * 10.0F));
                    }
                }
                applyViewModelScale(matrices, bl3);
                this.renderItem(player, item, bl3 ? ItemDisplayContext.FIRST_PERSON_RIGHT_HAND : ItemDisplayContext.FIRST_PERSON_LEFT_HAND, matrices, queue, light);
            } else {
                boolean bl2 = arm == Arm.RIGHT;

                ViewModelModule viewModel = ViewModelModule.getInstance();
                if (viewModel.isEnabled()) {
                    if (bl2) {
                        matrices.translate(viewModel.rightX.getValue().doubleValue(), viewModel.rightY.getValue().doubleValue(), viewModel.rightZ.getValue().doubleValue());
                    } else {
                        matrices.translate(-viewModel.leftX.getValue().doubleValue(), viewModel.leftY.getValue().doubleValue(), viewModel.leftZ.getValue().doubleValue());
                    }
                }

                if (player.isUsingItem() && player.getItemUseTimeLeft() > 0 && player.getActiveHand() == hand) {
                    int l = bl2 ? 1 : -1;
                    switch (item.getUseAction()) {
                        case NONE, BLOCK:
                            this.applyEquipOffset(matrices, arm, equipProgress);
                            break;
                        case EAT:
                        case DRINK:
                            this.applyEatOrDrinkTransformation(matrices, tickDelta, arm, item);
                            this.applyEquipOffset(matrices, arm, equipProgress);
                            break;
                        case BOW:
                            this.applyEquipOffset(matrices, arm, equipProgress);
                            matrices.translate((float) l * -0.2785682F, 0.18344387F, 0.15731531F);
                            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-13.935F));
                            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((float) l * 35.3F));
                            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees((float) l * -9.785F));
                            float mx = (float) item.getMaxUseTime(mc.player) - ((float) mc.player.getItemUseTimeLeft() - tickDelta + 1.0F);
                            float fxx = mx / 20.0F;
                            fxx = (fxx * fxx + fxx * 2.0F) / 3.0F;
                            if (fxx > 1.0F) {
                                fxx = 1.0F;
                            }

                            if (fxx > 0.1F) {
                                float gx = MathHelper.sin((mx - 0.1F) * 1.3F);
                                float h = fxx - 0.1F;
                                float j = gx * h;
                                matrices.translate(j * 0.0F, j * 0.004F, j * 0.0F);
                            }

                            matrices.translate(fxx * 0.0F, fxx * 0.0F, fxx * 0.04F);
                            matrices.scale(1.0F, 1.0F, 1.0F + fxx * 0.2F);
                            matrices.multiply(RotationAxis.NEGATIVE_Y.rotationDegrees((float) l * 45.0F));
                            break;
                        case SPEAR:
                            this.applyEquipOffset(matrices, arm, equipProgress);
                            matrices.translate((float) l * -0.5F, 0.7F, 0.1F);
                            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-55.0F));
                            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((float) l * 35.3F));
                            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees((float) l * -9.785F));
                            float m = (float) item.getMaxUseTime(mc.player) - ((float) mc.player.getItemUseTimeLeft() - tickDelta + 1.0F);
                            float fx = m / 10.0F;
                            if (fx > 1.0F) {
                                fx = 1.0F;
                            }

                            if (fx > 0.1F) {
                                float gx = MathHelper.sin((m - 0.1F) * 1.3F);
                                float h = fx - 0.1F;
                                float j = gx * h;
                                matrices.translate(j * 0.0F, j * 0.004F, j * 0.0F);
                            }

                            matrices.translate(0.0F, 0.0F, fx * 0.2F);
                            matrices.scale(1.0F, 1.0F, 1.0F + fx * 0.2F);
                            matrices.multiply(RotationAxis.NEGATIVE_Y.rotationDegrees((float) l * 45.0F));
                            break;
                        case BRUSH:
                            this.applyBrushTransformation(matrices, tickDelta, arm, item, equipProgress);
                    }
                } else if (player.isUsingRiptide()) {
                    this.applyEquipOffset(matrices, arm, equipProgress);
                    int l = bl2 ? 1 : -1;
                    matrices.translate((float) l * -0.4F, 0.8F, 0.3F);
                    matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((float) l * 65.0F));
                    matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees((float) l * -85.0F));
                } else {
                    if (arm == mc.options.getMainArm().getValue() && isEnabled() && auraCheck()) {
                        handleSwordAnim(matrices, swingProgress, arm);
                    } else {
                        float n = -0.4F * MathHelper.sin(MathHelper.sqrt(swingProgress) * (float) Math.PI);
                        float mxx = 0.2F * MathHelper.sin(MathHelper.sqrt(swingProgress) * (float) (Math.PI * 2));
                        float fxxx = -0.2F * MathHelper.sin(swingProgress * (float) Math.PI);
                        int o = bl2 ? 1 : -1;
                        matrices.translate((float) o * n, mxx, fxxx);
                        this.applyEquipOffset(matrices, arm, equipProgress);
                        this.applySwingOffset(matrices, arm, swingProgress);
                    }
                }
                applyViewModelScale(matrices, bl2);
                this.renderItem(player, item, bl2 ? ItemDisplayContext.FIRST_PERSON_RIGHT_HAND : ItemDisplayContext.FIRST_PERSON_LEFT_HAND, matrices, queue, light);
            }

            matrices.pop();
        }
    }

    private void applyBrushTransformation(MatrixStack matrices, float tickDelta, Arm arm, ItemStack stack, float equipProgress) {
        this.applyEquipOffset(matrices, arm, equipProgress);
        float f = (float) (mc.player.getItemUseTimeLeft() % 10);
        float g = f - tickDelta + 1.0F;
        float h = 1.0F - g / 10.0F;
        float n = -15.0F + 75.0F * MathHelper.cos(h * 2.0F * (float) Math.PI);
        if (arm != Arm.RIGHT) {
            matrices.translate(0.1, 0.83, 0.35);
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-80.0F));
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-90.0F));
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(n));
            matrices.translate(-0.3, 0.22, 0.35);
        } else {
            matrices.translate(-0.25, 0.22, 0.35);
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-80.0F));
            matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(90.0F));
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(0.0F));
            matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(n));
        }
    }

    private void applyEatOrDrinkTransformation(MatrixStack matrices, float tickDelta, Arm arm, ItemStack stack) {
        float f = (float) mc.player.getItemUseTimeLeft() - tickDelta + 1.0F;
        float g = f / (float) stack.getMaxUseTime(mc.player);
        if (g < 0.8F) {
            float h = MathHelper.abs(MathHelper.cos(f / 4.0F * (float) Math.PI) * 0.1F);
            matrices.translate(0.0F, h, 0.0F);
        }

        float h = 1.0F - (float) Math.pow(g, 27.0);
        int i = arm == Arm.RIGHT ? 1 : -1;
        matrices.translate(h * 0.6F * (float) i, h * -0.5F, h * 0.0F);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((float) i * h * 90.0F));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(h * 10.0F));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees((float) i * h * 30.0F));
    }

    private void applyEquipOffset(MatrixStack matrices, Arm arm, float equipProgress) {
        int i = arm == Arm.RIGHT ? 1 : -1;
        matrices.translate((float) i * 0.56F, -0.52F + equipProgress * -0.6F, -0.72F);
    }

    private void applySwingOffset(MatrixStack matrices, Arm arm, float swingProgress) {
        int i = arm == Arm.RIGHT ? 1 : -1;
        float f = MathHelper.sin(swingProgress * swingProgress * (float) Math.PI);
        float g = MathHelper.sin(MathHelper.sqrt(swingProgress) * (float) Math.PI);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((float) i * (45.0F + f * -20.0F)));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees((float) i * g * -20.0F));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(g * -80.0F));
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees((float) i * -45.0F));
    }

    private void applyViewModelScale(MatrixStack matrices, boolean rightArm) {
        ViewModelModule viewModel = ViewModelModule.getInstance();
        if (!viewModel.isEnabled()) return;
        float scale = rightArm ? viewModel.rightScale.getValue() : viewModel.leftScale.getValue();
        if (Math.abs(scale - 1.0f) > 1e-4f) {
            matrices.scale(scale, scale, scale);
        }
    }

    public void renderItem(LivingEntity entity, ItemStack stack, ItemDisplayContext renderMode, MatrixStack matrices, OrderedRenderCommandQueue queue, int light) {
        mc.gameRenderer.firstPersonRenderer.renderItem(entity, stack, renderMode, matrices, queue, light);
    }

    public boolean auraCheck() {
        return !auraOnly.getValue() || AuraModule.getInstance().target != null;
    }
}
