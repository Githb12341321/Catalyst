package sweetie.evaware.api.utils.animation;

/** Time-based fade with zero speed at both ends; all durations use the same time unit. */
public final class FadeTimeline {
    private FadeTimeline() {}

    public static float smooth(double progress) {
        double t = Math.max(0d, Math.min(1d, progress));
        return (float) (t * t * (3d - 2d * t));
    }

    public static float opacity(long age, long lifetime, long fadeIn, long fadeOut) {
        if (age < 0 || lifetime <= 0 || age >= lifetime) return 0f;
        float enter = fadeIn > 0 ? smooth(age / (double) fadeIn) : 1f;
        float leave = fadeOut > 0 ? smooth((lifetime - age) / (double) fadeOut) : 1f;
        return Math.min(enter, leave);
    }
}
