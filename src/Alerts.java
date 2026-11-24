package local.track.speed;

/** Each threshold re-arms independently after a five km/h drop. */
final class Alerts {
    static final int[] TARGETS = {50, 100, 200};
    private final boolean[] armed = new boolean[TARGETS.length];
    private boolean hasSample;

    int sample(double speed) {
        int events = 0;
        for (int i = 0; i < TARGETS.length; i++) {
            int target = TARGETS[i];
            if (!hasSample) {
                armed[i] = speed < target;
            } else if (speed <= target - 5) {
                armed[i] = true;
            } else if (armed[i] && speed >= target) {
                events |= 1 << i;
                armed[i] = false;
            }
        }
        hasSample = true;
        return events;
    }
}
