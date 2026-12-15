package sweetie.evaware.client.features.modules.combat;

import lombok.Getter;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.RespawnAnchorBlock;
import net.minecraft.entity.decoration.EndCrystalEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.collection.DefaultedList;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.EntityHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import sweetie.evaware.api.event.EventListener;
import sweetie.evaware.api.event.Listener;
import sweetie.evaware.api.event.events.player.other.UpdateEvent;
import sweetie.evaware.api.module.Category;
import sweetie.evaware.api.module.Module;
import sweetie.evaware.api.module.ModuleRegister;
import sweetie.evaware.api.module.setting.BooleanSetting;
import sweetie.evaware.api.module.setting.ModeSetting;
import sweetie.evaware.api.module.setting.MultiBooleanSetting;
import sweetie.evaware.api.module.setting.SliderSetting;
import sweetie.evaware.api.system.configs.FriendManager;
import sweetie.evaware.api.utils.math.TimerUtil;
import sweetie.evaware.api.utils.player.InventoryUtil;
import sweetie.evaware.api.utils.rotation.RaytracingUtil;
import sweetie.evaware.api.utils.rotation.RotationUtil;
import sweetie.evaware.api.utils.rotation.manager.Rotation;
import sweetie.evaware.api.utils.rotation.manager.RotationManager;
import sweetie.evaware.api.utils.rotation.manager.RotationMode;
import sweetie.evaware.api.utils.rotation.manager.RotationStrategy;
import sweetie.evaware.api.utils.rotation.rotations.InstantRotation;
import sweetie.evaware.api.utils.rotation.rotations.SmoothRotation;
import sweetie.evaware.api.utils.task.TaskPriority;

/**
 * Crystal Aura: finds a nearby enemy, places obsidian as a crystal base when needed,
 * places end crystals on valid bases, detonates them, and runs a respawn-anchor
 * place/charge/detonate sequence as a fallback burst.
 */
@ModuleRegister(name = "Crystal Aura", category = Category.COMBAT)
public class CrystalAuraModule extends Module {
    @Getter private static final CrystalAuraModule instance = new CrystalAuraModule();

    private static final long CHARGE_DELAY_MS = 120L;
    private static final long ANCHOR_PLACE_TIMEOUT_MS = 1500L;

    private final SliderSetting targetRange = new SliderSetting("Target range").value(5f).range(1f, 8f).step(0.1f);
    private final SliderSetting placeRange = new SliderSetting("Place range").value(4.5f).range(2f, 6f).step(0.1f);
    private final SliderSetting breakRange = new SliderSetting("Break range").value(4.5f).range(2f, 6f).step(0.1f);
    private final SliderSetting placeDelay = new SliderSetting("Place delay").value(2f).range(0f, 10f).step(1f);
    private final SliderSetting breakDelay = new SliderSetting("Break delay").value(1f).range(0f, 10f).step(1f);
    private final SliderSetting anchorCharges = new SliderSetting("Anchor charges").value(4f).range(1f, 4f).step(1f);
    private final ModeSetting aimMode = new ModeSetting("Aim mode").value("Instant").values("Instant", "Smooth");
    private final MultiBooleanSetting options = new MultiBooleanSetting("Options").value(
            new BooleanSetting("Crystal").value(true),
            new BooleanSetting("Anchor").value(true),
            new BooleanSetting("Auto Obsidian").value(true),
            new BooleanSetting("No suicide").value(false),
            new BooleanSetting("Raytrace").value(false)
    );

    private final TimerUtil placeTimer = new TimerUtil();
    private final TimerUtil breakTimer = new TimerUtil();
    private final TimerUtil anchorTimer = new TimerUtil();
    private final TimerUtil chargeTimer = new TimerUtil();

    private BlockPos anchorPos;
    private int anchorStage;

    public CrystalAuraModule() {
        addSettings(targetRange, placeRange, breakRange, placeDelay, breakDelay, anchorCharges, aimMode, options);
    }

    @Override
    public void onEnable() {
        reset();
    }

    @Override
    public void onDisable() {
        reset();
    }

    @Override
    public void onEvent() {
        EventListener updateEvent = UpdateEvent.getInstance().subscribe(new Listener<>(event -> handleUpdate()));
        addEvents(updateEvent);
    }

    private void handleUpdate() {
        if (mc.player == null || mc.world == null || mc.interactionManager == null) return;
        if (mc.currentScreen != null || mc.player.isDead()) return;

        PlayerEntity target = findTarget();
        if (target == null) {
            reset();
            return;
        }

        // Finish an in-progress anchor sequence before anything else.
        if (anchorPos != null) {
            tickAnchor();
            return;
        }

        if (options.isEnabled("Crystal")) {
            if (breakTimer.finished(breakDelay.getValue() * 50L) && tryBreakCrystal(target)) return;

            if (placeTimer.finished(placeDelay.getValue() * 50L)) {
                placeTimer.reset();
                if (tryPlaceCrystal(target)) return;
                if (options.isEnabled("Auto Obsidian") && tryPlaceObsidian(target)) return;
            }
        }

        if (options.isEnabled("Anchor") && anchorTimer.finished(placeDelay.getValue() * 50L)) {
            anchorTimer.reset();
            tryStartAnchor(target);
        }
    }

    // ------------------------------------------------------------------ target

    private PlayerEntity findTarget() {
        PlayerEntity best = null;
        double bestDist = Double.MAX_VALUE;
        double maxSq = targetRange.getValue() * targetRange.getValue();

        for (PlayerEntity player : mc.world.getPlayers()) {
            if (player == mc.player || player.isDead() || !player.isAlive()) continue;
            if (FriendManager.getInstance().contains(player.getName().getString())) continue;
            if (AntiBotModule.getInstance().isBot(player)) continue;

            double distSq = mc.player.squaredDistanceTo(player);
            if (distSq > maxSq) continue;

            if (distSq < bestDist) {
                bestDist = distSq;
                best = player;
            }
        }
        return best;
    }

    // ------------------------------------------------------------------ crystal

    private boolean tryBreakCrystal(PlayerEntity target) {
        EndCrystalEntity crystal = findCrystal(target);
        if (crystal == null) return false;

        if (options.isEnabled("No suicide")) {
            double myDist = mc.player.getEyePos().distanceTo(crystal.getEntityPos());
            double targetDist = target.getEyePos().distanceTo(crystal.getEntityPos());
            if (myDist < targetDist && myDist < 3.0) return false;
        }

        Rotation rotation = RotationUtil.rotationAt(crystal.getBoundingBox().getCenter());
        RotationManager.getInstance().addRotation(rotation, rotationStrategy(), TaskPriority.HIGH, this);

        if (options.isEnabled("Raytrace")) {
            EntityHitResult trace = RaytracingUtil.raytraceEntity(breakRange.getValue(), rotation, false);
            if (trace == null || trace.getEntity() != crystal) return false;
        }

        mc.interactionManager.attackEntity(mc.player, crystal);
        mc.player.swingHand(Hand.MAIN_HAND);
        breakTimer.reset();
        return true;
    }

    private EndCrystalEntity findCrystal(PlayerEntity target) {
        Box area = new Box(target.getBlockPos()).expand(5.0, 4.0, 5.0);
        EndCrystalEntity best = null;
        double bestScore = Double.MAX_VALUE;

        for (EndCrystalEntity crystal : mc.world.getEntitiesByClass(EndCrystalEntity.class, area, EndCrystalEntity::isAlive)) {
            double playerDist = mc.player.getEyePos().distanceTo(crystal.getEntityPos());
            if (playerDist > breakRange.getValue()) continue;

            double score = target.getEntityPos().distanceTo(crystal.getEntityPos()) + playerDist * 0.35;
            if (score < bestScore) {
                bestScore = score;
                best = crystal;
            }
        }
        return best;
    }

    private boolean tryPlaceCrystal(PlayerEntity target) {
        if (!hasItem(Items.END_CRYSTAL)) return false;

        BlockPos base = findCrystalBase(target);
        if (base == null) return false;
        if (!mc.world.getBlockState(base.up()).isAir()) return false;

        rotateTo(Vec3d.ofCenter(base.up()));
        BlockHitResult hit = topFace(base);
        if (!useBlock(Items.END_CRYSTAL, hit)) return false;

        breakTimer.reset();
        return true;
    }

    private BlockPos findCrystalBase(PlayerEntity target) {
        BlockPos center = target.getBlockPos();
        int radius = Math.max(2, (int) Math.ceil(placeRange.getValue()));
        BlockPos best = null;
        double bestScore = Double.MAX_VALUE;

        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                for (int dy = -2; dy <= 2; dy++) {
                    BlockPos pos = center.add(dx, dy, dz);
                    if (!isCrystalBase(pos)) continue;
                    if (!mc.world.getBlockState(pos.up()).isAir()) continue;

                    Vec3d crystalPos = Vec3d.ofCenter(pos.up());
                    double playerDist = mc.player.getEyePos().distanceTo(crystalPos);
                    if (playerDist > placeRange.getValue()) continue;

                    double score = target.getEntityPos().distanceTo(crystalPos) + playerDist * 0.35;
                    if (score < bestScore) {
                        bestScore = score;
                        best = pos;
                    }
                }
            }
        }
        return best;
    }

    private boolean tryPlaceObsidian(PlayerEntity target) {
        if (!hasItem(Items.OBSIDIAN)) return false;

        BlockPos spot = findPlacementSpot(target, true);
        if (spot == null) return false;

        BlockHitResult hit = faceAgainst(spot);
        if (hit == null) return false;

        rotateTo(Vec3d.ofCenter(spot));
        return useBlock(Items.OBSIDIAN, hit);
    }

    private boolean isCrystalBase(BlockPos pos) {
        BlockState state = mc.world.getBlockState(pos);
        return state.isOf(Blocks.OBSIDIAN) || state.isOf(Blocks.BEDROCK);
    }

    // ------------------------------------------------------------------ anchor

    private void tryStartAnchor(PlayerEntity target) {
        if (!hasItem(Items.RESPAWN_ANCHOR) || !hasItem(Items.GLOWSTONE)) return;

        BlockPos spot = findPlacementSpot(target, false);
        if (spot == null) return;

        BlockHitResult hit = faceAgainst(spot);
        if (hit == null) return;

        rotateTo(Vec3d.ofCenter(spot));
        if (!useBlock(Items.RESPAWN_ANCHOR, hit)) return;

        anchorPos = spot;
        anchorStage = 1;
        anchorTimer.reset();
    }

    private void tickAnchor() {
        BlockState state = mc.world.getBlockState(anchorPos);

        if (anchorStage == 1) {
            if (state.isOf(Blocks.RESPAWN_ANCHOR)) {
                anchorStage = 2;
                chargeTimer.reset();
            } else if (anchorTimer.finished(ANCHOR_PLACE_TIMEOUT_MS)) {
                resetAnchor();
            }
            return;
        }

        if (!state.isOf(Blocks.RESPAWN_ANCHOR)) {
            resetAnchor();
            return;
        }

        if (anchorStage == 2) {
            int charges = state.get(RespawnAnchorBlock.CHARGES);
            if (charges >= anchorCharges.getValue().intValue()) {
                anchorStage = 3;
                anchorTimer.reset();
                return;
            }
            if (!chargeTimer.finished(CHARGE_DELAY_MS)) return;

            BlockHitResult hit = exposedFace(anchorPos);
            if (useBlock(Items.GLOWSTONE, hit)) {
                chargeTimer.reset();
            } else if (charges > 0) {
                anchorStage = 3;
                anchorTimer.reset();
            }
            return;
        }

        if (anchorStage == 3) {
            int charges = state.get(RespawnAnchorBlock.CHARGES);
            if (charges <= 0) {
                resetAnchor();
                return;
            }
            if (options.isEnabled("No suicide")
                    && mc.player.getEyePos().distanceTo(Vec3d.ofCenter(anchorPos)) < 4.5) {
                resetAnchor();
                return;
            }

            detonateAnchor(exposedFace(anchorPos));
            resetAnchor();
        }
    }

    private boolean detonateAnchor(BlockHitResult hit) {
        int slot = findDetonatorSlot();
        if (slot == -1) return false;

        int previous = mc.player.getInventory().getSelectedSlot();
        InventoryUtil.swapToSlot(slot);
        boolean result = interact(hit);
        InventoryUtil.swapToSlot(previous);
        return result;
    }

    private int findDetonatorSlot() {
        DefaultedList<ItemStack> main = mc.player.getInventory().getMainStacks();
        for (int i = 0; i < 9; i++) {
            ItemStack stack = main.get(i);
            if (stack.isEmpty()) continue;

            Item item = stack.getItem();
            if (item == Items.GLOWSTONE || item == Items.RESPAWN_ANCHOR) continue;
            if (item instanceof BlockItem) continue;
            return i;
        }
        return InventoryUtil.findEmptySlot();
    }

    // ------------------------------------------------------------------ placement helpers

    private BlockPos findPlacementSpot(PlayerEntity target, boolean requireAirAbove) {
        BlockPos center = target.getBlockPos();
        int radius = Math.max(2, (int) Math.ceil(placeRange.getValue()));
        BlockPos best = null;
        double bestScore = Double.MAX_VALUE;

        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                for (int dy = -2; dy <= 2; dy++) {
                    BlockPos pos = center.add(dx, dy, dz);
                    if (!mc.world.getBlockState(pos).isAir()) continue;
                    if (requireAirAbove && !mc.world.getBlockState(pos.up()).isAir()) continue;
                    if (faceAgainst(pos) == null) continue;

                    Vec3d point = Vec3d.ofCenter(pos);
                    double playerDist = mc.player.getEyePos().distanceTo(point);
                    if (playerDist > placeRange.getValue()) continue;

                    double score = target.getEntityPos().distanceTo(point) + playerDist * 0.35;
                    if (score < bestScore) {
                        bestScore = score;
                        best = pos;
                    }
                }
            }
        }
        return best;
    }

    private boolean useBlock(Item item, BlockHitResult hit) {
        if (mc.player == null || mc.interactionManager == null) return false;

        int hotbar = InventoryUtil.findItem(item, true);
        if (hotbar != -1) {
            int previous = mc.player.getInventory().getSelectedSlot();
            InventoryUtil.swapToSlot(hotbar);
            boolean result = interact(hit);
            InventoryUtil.swapToSlot(previous);
            return result;
        }

        int inventory = InventoryUtil.findItem(item, false);
        if (inventory == -1) return false;

        int empty = InventoryUtil.findEmptySlot();
        if (empty == -1) return false;

        InventoryUtil.swapSlots(inventory, empty);
        int previous = mc.player.getInventory().getSelectedSlot();
        InventoryUtil.swapToSlot(empty);
        boolean result = interact(hit);
        InventoryUtil.swapToSlot(previous);
        InventoryUtil.swapSlots(inventory, empty);
        return result;
    }

    private boolean interact(BlockHitResult hit) {
        ActionResult result = mc.interactionManager.interactBlock(mc.player, Hand.MAIN_HAND, hit);
        if (result.isAccepted()) {
            mc.player.swingHand(Hand.MAIN_HAND);
            return true;
        }
        return false;
    }

    private BlockHitResult faceAgainst(BlockPos pos) {
        for (Direction side : Direction.values()) {
            BlockPos neighbor = pos.offset(side.getOpposite());
            BlockState state = mc.world.getBlockState(neighbor);
            if (state.isAir() || !state.isSolidBlock(mc.world, neighbor)) continue;

            Vec3d hitVec = Vec3d.ofCenter(neighbor).add(offset(side, 0.5));
            return new BlockHitResult(hitVec, side, neighbor, false);
        }
        return null;
    }

    private BlockHitResult topFace(BlockPos base) {
        Vec3d hitVec = Vec3d.ofCenter(base).add(offset(Direction.UP, 0.5));
        return new BlockHitResult(hitVec, Direction.UP, base, false);
    }

    private BlockHitResult exposedFace(BlockPos pos) {
        for (Direction side : Direction.values()) {
            if (!mc.world.getBlockState(pos.offset(side)).isAir()) continue;
            Vec3d hitVec = Vec3d.ofCenter(pos).add(offset(side, 0.5));
            return new BlockHitResult(hitVec, side, pos, false);
        }
        return new BlockHitResult(Vec3d.ofCenter(pos), Direction.UP, pos, false);
    }

    private Vec3d offset(Direction direction, double scale) {
        return new Vec3d(direction.getOffsetX(), direction.getOffsetY(), direction.getOffsetZ()).multiply(scale);
    }

    private void rotateTo(Vec3d point) {
        Rotation rotation = RotationUtil.rotationAt(point);
        RotationManager.getInstance().addRotation(rotation, rotationStrategy(), TaskPriority.HIGH, this);
    }

    private RotationStrategy rotationStrategy() {
        RotationMode mode = aimMode.is("Smooth") ? new SmoothRotation() : new InstantRotation();
        return new RotationStrategy(mode, true, true).ticksUntilReset(3);
    }

    private boolean hasItem(Item item) {
        return InventoryUtil.findItem(item, true) != -1 || InventoryUtil.findItem(item, false) != -1;
    }

    private void resetAnchor() {
        anchorPos = null;
        anchorStage = 0;
    }

    private void reset() {
        resetAnchor();
        placeTimer.reset();
        breakTimer.reset();
        anchorTimer.reset();
        chargeTimer.reset();
    }
}
