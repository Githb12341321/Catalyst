package sweetie.evaware.api.utils.pve;

import net.minecraft.block.entity.BarrelBlockEntity;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.GenericContainerScreenHandler;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.ShulkerBoxScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.text.TranslatableTextContent;
import net.minecraft.util.hit.BlockHitResult;
import sweetie.evaware.api.system.interfaces.QuickImports;

public final class ChestLooting implements QuickImports {
    public enum Result { WAIT, MOVED, EMPTY, FULL }
    private ScreenHandler active;
    private long nextClick;

    public void reset() { active = null; nextClick = 0; }
    public static long now() { return System.nanoTime() / 1_000_000L; }

    public static int containerSlots(ScreenHandler handler) {
        if (handler instanceof GenericContainerScreenHandler chest) return chest.getRows() * 9;
        return handler instanceof ShulkerBoxScreenHandler ? 27 : 0;
    }

    public static boolean storageScreen() {
        if (mc.player == null || mc.world == null || !(mc.currentScreen instanceof HandledScreen<?> screen)
                || containerSlots(screen.getScreenHandler()) == 0) return false;
        if (screen.getTitle().getContent() instanceof TranslatableTextContent title) {
            String key = title.getKey();
            if (key.equals("container.chest") || key.equals("container.chestDouble")
                    || key.equals("container.barrel") || key.equals("container.shulkerBox")) return true;
        }
        if (mc.crosshairTarget instanceof BlockHitResult hit) {
            var block = mc.world.getBlockEntity(hit.getBlockPos());
            return block instanceof ChestBlockEntity || block instanceof BarrelBlockEntity || block instanceof ShulkerBoxBlockEntity;
        }
        return false;
    }

    public Result tick(ScreenHandler handler, long delay, long openDelay) {
        if (mc.player == null || mc.interactionManager == null) { reset(); return Result.WAIT; }
        int count = containerSlots(handler);
        if (count == 0 || !handler.getCursorStack().isEmpty()) return Result.WAIT;
        long now = now();
        if (active != handler) { active = handler; nextClick = now + openDelay; }
        if (now < nextClick) return Result.WAIT;
        boolean hasItems = false;
        for (int i = 0; i < count; i++) {
            Slot slot = handler.getSlot(i);
            ItemStack stack = slot.getStack();
            if (stack.isEmpty() || !slot.canTakeItems(mc.player)) continue;
            hasItems = true;
            if (!fits(handler, count, stack)) continue;
            mc.interactionManager.clickSlot(handler.syncId, i, 0, SlotActionType.QUICK_MOVE, mc.player);
            nextClick = now + Math.max(50, delay);
            return Result.MOVED;
        }
        return hasItems ? Result.FULL : Result.EMPTY;
    }

    private boolean fits(ScreenHandler handler, int firstPlayerSlot, ItemStack stack) {
        for (int i = firstPlayerSlot; i < handler.slots.size(); i++) {
            Slot slot = handler.getSlot(i);
            if (!slot.canInsert(stack)) continue;
            ItemStack other = slot.getStack();
            if (other.isEmpty() || (ItemStack.areItemsAndComponentsEqual(stack, other)
                    && other.getCount() < slot.getMaxItemCount(stack))) return true;
        }
        return false;
    }
}
