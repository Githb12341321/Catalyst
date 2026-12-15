package sweetie.evaware.api.utils.pve;

import java.util.ArrayList;
import java.util.List;

public record MovementRoute(int version, long revision, String world, String dimension,
                            List<Sample> samples, ImitationModel model) {
    public static final int MAX_SAMPLES = 36_000;
    public record Sample(double x, double y, double z, float yaw, float pitch,
                         boolean forward, boolean backward, boolean left, boolean right,
                         boolean jump, boolean sneak, boolean sprint, boolean onGround, boolean collision) {
        public double distanceSquared(double px, double py, double pz) {
            return (x - px) * (x - px) + (y - py) * (y - py) + (z - pz) * (z - pz);
        }
    }

    public boolean valid() {
        if (version != 1 || world == null || dimension == null || samples == null
                || samples.size() < 40 || samples.size() > MAX_SAMPLES || (model != null && !model.valid())) return false;
        Sample previous = null;
        for (Sample sample : samples) {
            if (sample == null || !Double.isFinite(sample.x) || !Double.isFinite(sample.y) || !Double.isFinite(sample.z)
                    || !Float.isFinite(sample.yaw) || !Float.isFinite(sample.pitch) || Math.abs(sample.pitch) > 90
                    || Math.abs(sample.x) > 30_000_000 || Math.abs(sample.z) > 30_000_000
                    || (previous != null && sample.distanceSquared(previous.x, previous.y, previous.z) > 64)) return false;
            previous = sample;
        }
        return true;
    }

    public static double wrap(double angle) { return ((angle % 360) + 540) % 360 - 180; }
    public static double clamp(double value) { return Math.max(-1, Math.min(1, value)); }
    public static double[] features(Sample current, Sample target, double vx, double vz) {
        double angle = Math.toRadians(current.yaw);
        double dx = target.x - current.x, dz = target.z - current.z;
        return new double[]{clamp((dx * Math.cos(angle) + dz * Math.sin(angle)) / 3),
                clamp((-dx * Math.sin(angle) + dz * Math.cos(angle)) / 3), clamp((target.y - current.y) / 2),
                clamp(wrap(target.yaw - current.yaw) / 90), current.onGround ? 1 : -1,
                current.collision ? 1 : -1, clamp((-vx * Math.sin(angle) + vz * Math.cos(angle)) * 4),
                clamp((vx * Math.cos(angle) + vz * Math.sin(angle)) * 4)};
    }

    public List<ImitationModel.Example> examples() {
        List<ImitationModel.Example> examples = new ArrayList<>();
        for (int i = 1; i < samples.size() - 1; i++) {
            Sample previous = samples.get(i - 1), sample = samples.get(i), next = samples.get(i + 1);
            Sample target = samples.get(Math.min(samples.size() - 1, i + 8));
            examples.add(new ImitationModel.Example(features(sample, target, sample.x - previous.x, sample.z - previous.z),
                    new double[]{(sample.forward ? 1 : 0) - (sample.backward ? 1 : 0),
                            (sample.left ? 1 : 0) - (sample.right ? 1 : 0), sample.jump ? 1 : -1, sample.sneak ? 1 : -1,
                            clamp(wrap(next.yaw - sample.yaw) / 30), clamp((next.pitch - sample.pitch) / 20)}));
        }
        return examples;
    }
}
