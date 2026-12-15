package sweetie.evaware.pve;

import com.google.gson.Gson;
import sweetie.evaware.api.utils.pve.FishingCycle;
import sweetie.evaware.api.utils.pve.GridPathfinder;
import sweetie.evaware.api.utils.pve.ImitationModel;
import sweetie.evaware.api.utils.pve.MovementRoute;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** Dependency-free deterministic checks, executed by Gradle check. */
public final class PveBehaviorTest {
    private static int checks;
    private static void check(boolean value, String message) {
        checks++;
        if (!value) throw new AssertionError(message);
    }
    public static void main(String[] args) {
        fishing(); walking(); learning(); routes();
        System.out.println("PvE behaviour checks passed: " + checks);
    }
    private static void fishing() {
        var cycle = new FishingCycle();
        cycle.reset(0, 800);
        check(cycle.tick(799, -1, true, 800, 60000) == FishingCycle.Action.NONE, "Respect initial delay");
        check(cycle.tick(800, -1, true, 800, 60000) == FishingCycle.Action.CAST, "Cast once ready");
        check(cycle.tick(900, -1, true, 800, 60000) == FishingCycle.Action.NONE, "Wait for server acknowledgement");
        cycle.tick(1000, 14, true, 800, 60000);
        cycle.splash(1100, 99, 150);
        check(cycle.tick(1300, 14, true, 800, 60000) == FishingCycle.Action.NONE, "Ignore other bobbers");
        cycle.splash(1400, 14, 150);
        cycle.splash(1450, 14, 150);
        check(cycle.tick(1549, 14, true, 800, 60000) == FishingCycle.Action.NONE, "Reaction delay");
        check(cycle.tick(1550, 14, true, 800, 60000) == FishingCycle.Action.REEL, "Duplicate splash does not postpone bite");
        check(cycle.tick(1600, 14, true, 800, 60000) == FishingCycle.Action.NONE, "Do not repeatedly reel every tick");
        check(cycle.tick(1700, -1, true, 800, 60000) == FishingCycle.Action.NONE, "Removal starts recast delay");
        check(cycle.tick(2500, -1, true, 800, 60000) == FishingCycle.Action.CAST, "Recast after removal");
        cycle.tick(2600, 15, true, 800, 60000);
        cycle.splash(2700, 14, 0);
        check(cycle.tick(2800, 15, true, 800, 60000) == FishingCycle.Action.NONE, "Stale splash cannot reel replacement bobber");
        cycle.splash(2900, 15, 150);
        cycle.reset(3000, 800);
        check(cycle.tick(3100, 15, true, 800, 60000) == FishingCycle.Action.NONE, "Pause discards queued bite");
        check(cycle.tick(999999, 15, true, 800, 0) == FishingCycle.Action.NONE, "Zero disables timeout");
        check(cycle.tick(1000000, -1, false, 800, 0) == FishingCycle.Action.NONE, "Manual casting mode never casts automatically");
        cycle.reset(0, 800); cycle.tick(100, 4, true, 800, 500);
        check(cycle.tick(599, 4, true, 800, 500) == FishingCycle.Action.NONE, "Timeout is measured from hook appearance");
        check(cycle.tick(600, 4, true, 800, 500) == FishingCycle.Action.REEL, "Recover timed-out hook");
    }
    private static void walking() {
        var start = new GridPathfinder.Cell(0, 0, 0);
        var goal = new GridPathfinder.Cell(4, 0, 0);
        var wall = new GridPathfinder.Cell(2, 0, 0);
        GridPathfinder.Space flat = new GridPathfinder.Space() {
            public boolean stand(GridPathfinder.Cell cell) { return cell.y() == 0 && !cell.equals(wall); }
            public boolean clear(GridPathfinder.Cell cell) { return cell.y() >= 0 && !cell.equals(wall); }
        };
        var path = GridPathfinder.find(flat, start, goal, 1000);
        check(!path.isEmpty() && path.getLast().equals(goal), "Find walking detour");
        check(!path.contains(wall), "Never walk through blocked cell");
        GridPathfinder.Cell last = start;
        for (var cell : path) {
            check(Math.abs(cell.x() - last.x()) + Math.abs(cell.z() - last.z()) == 1, "No diagonal corner cutting");
            check(Math.abs(cell.y() - last.y()) <= 1, "No long falls"); last = cell;
        }
        Set<GridPathfinder.Cell> island = Set.of(start, goal);
        GridPathfinder.Space gap = new GridPathfinder.Space() {
            public boolean stand(GridPathfinder.Cell cell) { return island.contains(cell); }
            public boolean clear(GridPathfinder.Cell cell) { return true; }
        };
        check(GridPathfinder.find(gap, start, goal, 100).isEmpty(), "No route across unsupported gap");
        check(GridPathfinder.find(flat, start, goal, 1).isEmpty(), "Search budget is enforced");
    }
    private static void learning() {
        var examples = new ArrayList<ImitationModel.Example>();
        for (int i = 0; i < 80; i++) {
            double x = i / 39.5 - 1;
            examples.add(new ImitationModel.Example(new double[]{x, .3, -.1, 0, 1, -1, 0, 0},
                    new double[]{x, -x, -1, 1, .2, -.2}));
        }
        var model = new ImitationModel();
        double before = model.loss(examples);
        model.train(examples, 120);
        check(model.loss(examples) < before * .12, "Training must reduce demonstrated-action error");
        check(model.valid(), "Trained weights remain finite");
        double[] input = {.73, .3, -.1, 0, 1, -1, 0, 0};
        double[] prediction = model.predict(input);
        check(prediction[0] > .4 && prediction[1] < -.4, "Learn the demonstrated direction");
        Gson gson = new Gson();
        var restored = gson.fromJson(gson.toJson(model), ImitationModel.class);
        check(restored.valid() && Math.abs(restored.predict(input)[0] - prediction[0]) < 1e-10, "Persist learned behaviour");
    }
    private static MovementRoute.Sample sample(double x) {
        return new MovementRoute.Sample(x, 64, 0, 0, 0, true, false, false, false, false, false, false, true, false);
    }
    private static void routes() {
        var samples = new ArrayList<MovementRoute.Sample>();
        for (int i = 0; i < 60; i++) samples.add(sample(i * .1));
        var route = new MovementRoute(1, 1, "world", "minecraft:overworld", samples, null);
        check(route.valid(), "Accept continuous demonstration");
        check(route.examples().size() == 58, "Use only samples with known neighbours");
        samples.set(30, sample(100));
        check(!route.valid(), "Reject teleporting demonstration");
        samples.set(30, sample(Double.NaN));
        check(!route.valid(), "Reject non-finite route coordinates");
        check(Math.abs(MovementRoute.wrap(-359) - 1) < .001, "Yaw wrap crosses north smoothly");
        check(!new MovementRoute(1, 1, "world", "dimension", List.of(sample(0)), null).valid(), "Reject too-short demonstration");
    }
}
