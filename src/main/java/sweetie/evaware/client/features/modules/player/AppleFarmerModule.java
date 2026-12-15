package sweetie.evaware.client.features.modules.player;

import lombok.Getter;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.LeavesBlock;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.screen.slot.SlotActionType;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import sweetie.evaware.api.event.Listener;
import sweetie.evaware.api.event.events.player.move.SprintEvent;
import sweetie.evaware.api.event.events.player.other.MovementInputEvent;
import sweetie.evaware.api.event.events.player.other.UpdateEvent;
import sweetie.evaware.api.module.Category;
import sweetie.evaware.api.module.Module;
import sweetie.evaware.api.module.ModuleRegister;
import sweetie.evaware.api.module.setting.BooleanSetting;
import sweetie.evaware.api.module.setting.ModeSetting;
import sweetie.evaware.api.module.setting.SliderSetting;
import sweetie.evaware.api.utils.pve.*;

import java.util.*;

@ModuleRegister(name = "AppleFarmer", category = Category.PLAYER)
public class AppleFarmerModule extends Module {
    @Getter private static final AppleFarmerModule instance = new AppleFarmerModule();
    private final ModeSetting mode = new ModeSetting("Mode").value("Trees").values("Leaves", "Trees");
    private final SliderSetting radius = new SliderSetting("Farm radius").value(8f).range(3f, 16f).step(1f);
    private final BooleanSetting replant = new BooleanSetting("Replant saplings").value(true);
    private final BooleanSetting collect = new BooleanSetting("Collect drops").value(true);
    private final BooleanSetting natural = new BooleanSetting("Natural leaves only").value(true);
    private final BooleanSetting protectTools = new BooleanSetting("Protect tools").value(true);
    private final BooleanSetting stopFull = new BooleanSetting("Stop when full").value(true);
    private final PveMovement movement = new PveMovement(this);
    private final WalkingNavigator navigator = new WalkingNavigator(movement);
    private final Map<BlockPos, Boolean> roots = new LinkedHashMap<>();
    private final Map<BlockPos, Integer> skipped = new HashMap<>();
    private final Set<BlockPos> planted = new HashSet<>();
    private BlockPos center, target;
    private ItemEntity dropTarget;
    private String world, dimension;
    private int ticks, targetTicks, originalSlot = -1;

    public AppleFarmerModule() { addSettings(mode, radius, replant, collect, natural, protectTools, stopFull); }
    @Override public void onEnable() {
        if (mc.player == null || mc.world == null) { print("Enter a world first"); setEnabled(false); return; }
        if (NeuroBaritoneModule.getInstance().isEnabled() || !movement.claim()) {
            print("Stop the other movement module first"); setEnabled(false); return;
        }
        center = mc.player.getBlockPos(); world = RouteStore.worldId(); dimension = RouteStore.dimension();
        roots.clear(); skipped.clear(); planted.clear(); navigator.reset(); target = null; dropTarget = null; ticks = targetTicks = 0;
        originalSlot = mc.player.getInventory().getSelectedSlot();
    }
    @Override public void onDisable() {
        movement.release(); navigator.reset();
        if (mc.interactionManager != null && target != null) mc.interactionManager.cancelBlockBreaking();
        if (mc.player != null && originalSlot >= 0) mc.player.getInventory().setSelectedSlot(originalSlot);
        originalSlot = -1; target = center = null; dropTarget = null;
    }
    private boolean leaves(BlockState state) {
        return (state.isOf(Blocks.OAK_LEAVES) || state.isOf(Blocks.DARK_OAK_LEAVES))
                && (!natural.getValue() || !state.get(LeavesBlock.PERSISTENT));
    }
    private boolean log(BlockState state) { return state.isOf(Blocks.OAK_LOG) || state.isOf(Blocks.DARK_OAK_LOG); }
    private boolean inFarm(BlockPos pos) {
        double dx = pos.getX() - center.getX(), dz = pos.getZ() - center.getZ();
        return dx * dx + dz * dz <= radius.getValue() * radius.getValue();
    }
    private boolean treeLog(BlockPos pos) {
        for (BlockPos root : roots.keySet()) {
            if (Math.abs(pos.getX() - root.getX()) <= 2 && Math.abs(pos.getZ() - root.getZ()) <= 2
                    && pos.getY() >= root.getY() && pos.getY() <= root.getY() + 16) {
                if (log(mc.world.getBlockState(root))) planted.remove(root);
                return true;
            }
        }
        BlockPos base = pos;
        for (int i = 0; i < 16 && log(mc.world.getBlockState(base.down())); i++) base = base.down();
        if (!mc.world.getBlockState(base.down()).isIn(BlockTags.DIRT)) return false;
        boolean canopy = false;
        for (BlockPos check : BlockPos.iterate(base.add(-2, 1, -2), base.add(2, 12, 2))) {
            if (leaves(mc.world.getBlockState(check))) { canopy = true; break; }
        }
        if (!canopy) return false;
        boolean dark = mc.world.getBlockState(pos).isOf(Blocks.DARK_OAK_LOG);
        roots.put(base.toImmutable(), dark);
        if (dark) {
            for (BlockPos root : BlockPos.iterate(base.add(-1, 0, -1), base.add(1, 0, 1))) {
                if (mc.world.getBlockState(root).isOf(Blocks.DARK_OAK_LOG)
                        && mc.world.getBlockState(root.down()).isIn(BlockTags.DIRT)) roots.put(root.toImmutable(), true);
            }
        }
        return true;
    }
    private BlockPos findTarget() {
        int r = radius.getValue().intValue();
        List<BlockPos> logs = new ArrayList<>(), foliage = new ArrayList<>();
        for (BlockPos pos : BlockPos.iterate(center.add(-r, -2, -r), center.add(r, 10, r))) {
            if (!inFarm(pos) || skipped.getOrDefault(pos, 0) > ticks || !mc.world.isChunkLoaded(pos)) continue;
            if (pos.getY() - mc.player.getY() > 5) continue;
            BlockState state = mc.world.getBlockState(pos);
            if (leaves(state)) foliage.add(pos.toImmutable());
            else if (mode.is("Trees") && log(state)) logs.add(pos.toImmutable());
        }
        logs.sort(Comparator.comparingDouble(pos -> mc.player.squaredDistanceTo(Vec3d.ofCenter(pos))));
        for (BlockPos pos : logs) if (treeLog(pos)) return pos;
        return foliage.stream().min(Comparator.comparingDouble(pos -> mc.player.squaredDistanceTo(Vec3d.ofCenter(pos)))).orElse(null);
    }
    private BlockHitResult visible(BlockPos pos) {
        Vec3d eye = mc.player.getEyePos();
        if (eye.squaredDistanceTo(Vec3d.ofCenter(pos)) > mc.player.getBlockInteractionRange() * mc.player.getBlockInteractionRange()) return null;
        BlockHitResult hit = mc.world.raycast(new RaycastContext(eye, Vec3d.ofCenter(pos), RaycastContext.ShapeType.OUTLINE,
                RaycastContext.FluidHandling.NONE, mc.player));
        return hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(pos) ? hit : null;
    }
    private boolean suitable(ItemStack stack) {
        if (stack.isOf(Items.SHEARS)) return false;
        if (protectTools.getValue() && stack.isDamageable() && stack.getMaxDamage() - stack.getDamage() <= 2) return false;
        var silk = mc.world.getRegistryManager().getOrThrow(RegistryKeys.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH);
        return EnchantmentHelper.getLevel(silk, stack) == 0;
    }
    private boolean selectTool(BlockState state) {
        float speed = -1; int best = -1;
        for (int i = 0; i < 9; i++) {
            ItemStack stack = mc.player.getInventory().getStack(i);
            if (!suitable(stack)) continue;
            float candidate = stack.getMiningSpeedMultiplier(state);
            if (candidate > speed) { speed = candidate; best = i; }
        }
        if (best < 0) return false;
        mc.player.getInventory().setSelectedSlot(best);
        return true;
    }
    private void skipTarget() {
        if (target != null) skipped.put(target, ticks + 600);
        if (mc.interactionManager != null) mc.interactionManager.cancelBlockBreaking();
        target = null; targetTicks = 0; navigator.reset();
    }
    private boolean plant() {
        if (!mode.is("Trees") || !replant.getValue()) return false;
        for (var entry : roots.entrySet()) {
            BlockPos root = entry.getKey();
            if (planted.contains(root) || !mc.world.getBlockState(root).isAir() || visible(root.down()) == null) continue;
            boolean logsRemain = false;
            for (int y = 1; y <= 16; y++) if (log(mc.world.getBlockState(root.up(y)))) { logsRemain = true; break; }
            if (logsRemain) continue;
            var sapling = entry.getValue() ? Items.DARK_OAK_SAPLING : Items.OAK_SAPLING;
            int inventorySlot = -1;
            for (int i = 0; i < 36; i++) if (mc.player.getInventory().getStack(i).isOf(sapling)) { inventorySlot = i; break; }
            if (inventorySlot < 0) continue;
            int hotbar = inventorySlot < 9 ? inventorySlot : 8;
            boolean swapped = inventorySlot >= 9;
            int selected = mc.player.getInventory().getSelectedSlot();
            if (swapped) mc.interactionManager.clickSlot(mc.player.playerScreenHandler.syncId, inventorySlot, hotbar, SlotActionType.SWAP, mc.player);
            mc.player.getInventory().setSelectedSlot(hotbar);
            Vec3d point = Vec3d.ofCenter(root.down()).add(0, .5, 0);
            PveMovement.look(point, 180f);
            var result = mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, new BlockHitResult(point, Direction.UP, root.down(), false));
            if (swapped) mc.interactionManager.clickSlot(mc.player.playerScreenHandler.syncId, inventorySlot, hotbar, SlotActionType.SWAP, mc.player);
            mc.player.getInventory().setSelectedSlot(selected);
            if (result.isAccepted()) planted.add(root);
            movement.stop(false);
            return true;
        }
        return false;
    }
    private boolean collectDrops() {
        if (!collect.getValue()) return false;
        if (dropTarget != null) {
            if (!dropTarget.isAlive() || !inFarm(dropTarget.getBlockPos()) || mc.player.squaredDistanceTo(dropTarget) <= 1) {
                dropTarget = null; navigator.reset();
            } else if (navigator.tick(dropTarget.getBlockPos(), false)) return true;
            else { dropTarget = null; navigator.reset(); }
        }
        if (ticks % 5 != 0) return false;
        var drops = mc.world.getEntitiesByClass(ItemEntity.class, mc.player.getBoundingBox().expand(radius.getValue()),
                entity -> entity.isAlive() && inFarm(entity.getBlockPos()) && (entity.getStack().isOf(Items.APPLE)
                        || entity.getStack().isOf(Items.OAK_SAPLING) || entity.getStack().isOf(Items.DARK_OAK_SAPLING)));
        var nearest = drops.stream().filter(entity -> mc.player.squaredDistanceTo(entity) > 1)
                .min(Comparator.comparingDouble(entity -> mc.player.squaredDistanceTo(entity))).orElse(null);
        dropTarget = nearest;
        return nearest != null && navigator.tick(nearest.getBlockPos(), false);
    }
    private void update() {
        if (mc.player == null || mc.world == null || center == null || !mc.player.isAlive()
                || !world.equals(RouteStore.worldId()) || !dimension.equals(RouteStore.dimension())) { setEnabled(false); return; }
        ticks++;
        if (mc.currentScreen != null || mc.player.isUsingItem()) {
            movement.clear(); mc.interactionManager.cancelBlockBreaking(); return;
        }
        if (stopFull.getValue() && mc.player.getInventory().getEmptySlot() < 0) {
            boolean room = false;
            for (int i = 0; i < 36; i++) {
                ItemStack stack = mc.player.getInventory().getStack(i);
                if (stack.getCount() < stack.getMaxCount() && (stack.isOf(Items.APPLE) || stack.isOf(Items.OAK_SAPLING)
                        || stack.isOf(Items.DARK_OAK_SAPLING) || stack.isOf(Items.OAK_LOG) || stack.isOf(Items.DARK_OAK_LOG))) room = true;
            }
            if (!room) { print("AppleFarmer: inventory full"); setEnabled(false); return; }
        }
        if (target == null && ticks % 5 == 0 && plant()) return;
        if (target == null && collectDrops()) return;
        if (target == null && ticks % 10 == 0) { target = findTarget(); targetTicks = 0; navigator.reset(); }
        if (target == null) { movement.stop(false); return; }
        BlockState state = mc.world.getBlockState(target);
        if ((!leaves(state) && !log(state)) || !inFarm(target)) { skipTarget(); return; }
        if (++targetTicks > 300) { skipTarget(); return; }
        BlockHitResult hit = visible(target);
        if (hit == null) {
            if (mc.interactionManager.isBreakingBlock()) mc.interactionManager.cancelBlockBreaking();
            if (!navigator.tick(target, false)) skipTarget();
            return;
        }
        movement.stop(false);
        if (!selectTool(state)) { print("AppleFarmer: no tool or empty hand without Silk Touch / shears"); setEnabled(false); return; }
        PveMovement.look(hit.getPos(), 180f);
        if (!mc.interactionManager.isBreakingBlock()) mc.interactionManager.attackBlock(target, hit.getSide());
        else mc.interactionManager.updateBlockBreakingProgress(target, hit.getSide());
        mc.player.swingHand(Hand.MAIN_HAND);
    }
    @Override public void onEvent() {
        addEvents(UpdateEvent.getInstance().subscribe(new Listener<>(event -> update())),
                MovementInputEvent.getInstance().subscribe(new Listener<>(movement::input)),
                SprintEvent.getInstance().subscribe(new Listener<>(movement::sprint)));
    }
}
