package sweetie.evaware.api.utils.pve;

import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import sweetie.evaware.api.system.interfaces.QuickImports;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class WalkingNavigator implements QuickImports {
    private final PveMovement movement;
    private List<GridPathfinder.Cell> path = List.of();
    private BlockPos destination;
    private int index, ticks, stuck;
    private Vec3d previous;

    public WalkingNavigator(PveMovement movement) { this.movement = movement; }
    public void reset() { path = List.of(); destination = null; previous = null; index = ticks = stuck = 0; movement.clear(); }
    public static boolean clear(BlockPos pos) {
        var state = mc.world.getBlockState(pos);
        return !hazard(pos) && state.getFluidState().isEmpty() && state.getCollisionShape(mc.world, pos).isEmpty();
    }
    private static boolean hazard(BlockPos pos) {
        var state = mc.world.getBlockState(pos);
        return state.isOf(Blocks.LAVA) || state.isOf(Blocks.FIRE) || state.isOf(Blocks.SOUL_FIRE)
                || state.isOf(Blocks.MAGMA_BLOCK) || state.isOf(Blocks.CACTUS) || state.isOf(Blocks.CAMPFIRE)
                || state.isOf(Blocks.SOUL_CAMPFIRE) || state.isOf(Blocks.POWDER_SNOW) || state.isOf(Blocks.SCULK_SHRIEKER);
    }
    public static boolean stand(BlockPos pos) {
        return mc.world.isChunkLoaded(pos) && clear(pos) && clear(pos.up()) && !hazard(pos.down())
                && !mc.world.getBlockState(pos.down()).getCollisionShape(mc.world, pos.down()).isEmpty();
    }
    public static boolean safeStep(double dx, double dz, boolean jump) {
        BlockPos feet = BlockPos.ofFloored(mc.player.getX() + dx, mc.player.getY(), mc.player.getZ() + dz);
        return stand(feet) || stand(feet.down()) || (jump && stand(feet.up()) && clear(mc.player.getBlockPos().up(2)));
    }

    public boolean tick(BlockPos goal, boolean sneak) {
        ticks++;
        if (!goal.equals(destination) || path.isEmpty() || (ticks % 30 == 0 && mc.player.horizontalCollision)) {
            destination = goal.toImmutable(); index = 0;
            GridPathfinder.Cell start = cell(mc.player.getBlockPos());
            List<BlockPos> candidates = new ArrayList<>();
            for (int dy = -1; dy <= 1; dy++) for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) {
                BlockPos pos = goal.add(dx, dy, dz);
                if (stand(pos)) candidates.add(pos);
            }
            candidates.sort(Comparator.comparingDouble(pos -> mc.player.squaredDistanceTo(Vec3d.ofBottomCenter(pos))));
            path = List.of();
            for (BlockPos candidate : candidates.stream().limit(8).toList()) {
                if (candidate.equals(mc.player.getBlockPos())) { movement.stop(sneak); return true; }
                path = GridPathfinder.find(new GridPathfinder.Space() {
                    public boolean stand(GridPathfinder.Cell cell) { return WalkingNavigator.stand(pos(cell)); }
                    public boolean clear(GridPathfinder.Cell cell) { return WalkingNavigator.clear(pos(cell)); }
                }, start, cell(candidate), 1800);
                if (!path.isEmpty()) break;
            }
            if (path.isEmpty()) { movement.stop(sneak); return false; }
        }
        Vec3d position = mc.player.getEntityPos();
        if (previous != null && position.squaredDistanceTo(previous) < .0001) stuck++; else stuck = 0;
        previous = position;
        if (stuck > 100) { movement.stop(sneak); return false; }
        while (index < path.size() && position.squaredDistanceTo(Vec3d.ofBottomCenter(pos(path.get(index)))) < .25) index++;
        if (index >= path.size()) { movement.stop(sneak); return true; }
        Vec3d next = Vec3d.ofBottomCenter(pos(path.get(index)));
        double dx = next.x - position.x, dz = next.z - position.z;
        double length = Math.max(.001, Math.hypot(dx, dz));
        boolean jump = next.y > position.y + .35;
        if (!safeStep(dx / length * .5, dz / length * .5, jump)) { movement.stop(sneak); return false; }
        PveMovement.look(next.add(0, mc.player.getStandingEyeHeight(), 0), 20f);
        double yaw = Math.toDegrees(Math.atan2(dz, dx)) - 90;
        boolean aligned = Math.abs(MovementRoute.wrap(yaw - mc.player.getYaw())) < 40;
        movement.command(aligned, false, false, false, jump && aligned, sneak, false);
        return true;
    }
    private static GridPathfinder.Cell cell(BlockPos pos) { return new GridPathfinder.Cell(pos.getX(), pos.getY(), pos.getZ()); }
    private static BlockPos pos(GridPathfinder.Cell cell) { return new BlockPos(cell.x(), cell.y(), cell.z()); }
}
