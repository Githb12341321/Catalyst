package sweetie.evaware.api.utils.pve;

/** Timing and server acknowledgement for one rod; all times are monotonic milliseconds. */
public final class FishingCycle {
    public enum Action { NONE, CAST, REEL }
    private int bobber = -1;
    private long firstSeen, nextCast, reelAt, reelSent;
    private boolean bite, waitingForRemoval;

    public void reset(long now, long castDelay) {
        bobber = -1;
        nextCast = now + castDelay;
        bite = waitingForRemoval = false;
    }

    public void splash(long now, int id, long reactionDelay) {
        if (id == bobber && !bite && !waitingForRemoval) {
            bite = true;
            reelAt = now + reactionDelay;
        }
    }

    public Action tick(long now, int id, boolean autoCast, long castDelay, long timeout) {
        if (id < 0) {
            if (bobber >= 0) reset(now, castDelay);
            if (autoCast && now >= nextCast) {
                nextCast = now + Math.max(2000L, castDelay);
                return Action.CAST;
            }
            return Action.NONE;
        }
        if (bobber != id) {
            bobber = id;
            firstSeen = now;
            bite = waitingForRemoval = false;
        }
        if (waitingForRemoval) {
            if (now - reelSent < 2000L) return Action.NONE;
            // Retry only while the same bobber still exists, never cast a second rod here.
            reelSent = now;
            return Action.REEL;
        }
        if ((bite && now >= reelAt) || (timeout > 0 && now - firstSeen >= timeout)) {
            waitingForRemoval = true;
            reelSent = now;
            return Action.REEL;
        }
        return Action.NONE;
    }
}
