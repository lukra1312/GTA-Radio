package app.frequencymobile.radio;

/**
 * Position of the car dial, free of Android classes so it can be unit tested.
 * The position is unwrapped: scrolling past the last station continues at the first one.
 */
final class CarDialMotion {
    enum Axis { UNDECIDED, STATIONS, GAMES }

    /** The car host reports no "finger lifted" event, so a pause in scroll events ends the drag. */
    static final long GESTURE_GAP_MS = 180;
    private static final float AXIS_SLOP = 16;
    private static final float SPRING = 11;
    private static final float REST = .002f;
    private static final int MAX_FLING = 4;

    private int count;
    private float position, target;
    private Axis axis = Axis.UNDECIDED;
    private float dragX, dragY;
    private long lastDragAt = Long.MIN_VALUE / 2;
    private boolean dragging, held, gameChanged;

    void reset(int stations, int index) {
        count = Math.max(0, stations);
        position = target = count == 0 ? 0 : Math.floorMod(index, count);
        dragging = false;
    }

    float position() { return position; }

    int index() { return count == 0 ? -1 : Math.floorMod(Math.round(target), count); }

    boolean moving() { return dragging || Math.abs(target - position) > REST; }

    /** Moves the shorter way round. */
    void moveTo(int index) {
        if (count == 0) return;
        int from = Math.round(target);
        int steps = Math.floorMod(index - from, count);
        if (steps > count / 2) steps -= count;
        target = from + steps;
        dragging = false;
    }

    /** For touch screens that do report the finger: the drag lasts until {@link #release}. */
    void hold() {
        startGesture();
        held = true;
    }

    void release() {
        held = false;
        dragging = false;
    }

    void step(int direction) {
        if (count < 2) return;
        target = Math.round(target) + direction;
        dragging = false;
    }

    /**
     * Applies a drag. Distances are positive when the finger moves left or up.
     * @return 1 or -1 when the drag asks for the next or previous game, otherwise 0
     */
    int scroll(float distanceX, float distanceY, float spacing, float gameThreshold, long now) {
        if (!held && now - lastDragAt > GESTURE_GAP_MS) startGesture();
        lastDragAt = now;
        dragX += distanceX;
        dragY += distanceY;
        if (axis == Axis.UNDECIDED) {
            if (Math.max(Math.abs(dragX), Math.abs(dragY)) < AXIS_SLOP) return 0;
            axis = Math.abs(dragX) >= Math.abs(dragY) ? Axis.STATIONS : Axis.GAMES;
        }
        if (axis == Axis.GAMES) {
            if (gameChanged || Math.abs(dragY) < gameThreshold) return 0;
            gameChanged = true;
            return dragY > 0 ? 1 : -1;
        }
        if (count < 2) return 0;
        dragging = true;
        position += distanceX / spacing;
        target = Math.round(position);
        return 0;
    }

    /** Velocities are positive when the finger moves right or down. */
    int fling(float velocityX, float velocityY, float spacing, long now) {
        if (!held && now - lastDragAt > GESTURE_GAP_MS) startGesture();
        if (axis == Axis.UNDECIDED) {
            axis = Math.abs(velocityX) >= Math.abs(velocityY) ? Axis.STATIONS : Axis.GAMES;
        }
        boolean games = axis == Axis.GAMES, changed = gameChanged;
        lastDragAt = Long.MIN_VALUE / 2;
        dragging = false;
        if (games) {
            gameChanged = true;
            return changed || velocityY == 0 ? 0 : velocityY < 0 ? 1 : -1;
        }
        if (count < 2) return 0;
        int limit = Math.min(MAX_FLING, count - 1);
        int origin = Math.round(position);
        int landing = Math.round(position - velocityX * .22f / spacing);
        if (landing == origin && Math.abs(velocityX) > spacing) landing -= (int) Math.signum(velocityX);
        target = origin + Math.max(-limit, Math.min(limit, landing - origin));
        return 0;
    }

    private void startGesture() {
        axis = Axis.UNDECIDED;
        dragX = dragY = 0;
        gameChanged = false;
    }

    /** Advances the animation. @return whether another frame is needed */
    boolean advance(float seconds, long now) {
        if (dragging) {
            if (held || now - lastDragAt <= GESTURE_GAP_MS) return true;
            dragging = false;
        }
        float remaining = target - position;
        if (Math.abs(remaining) <= REST) {
            if (count > 0) position = target = Math.floorMod(Math.round(target), count);
            return false;
        }
        position += remaining * (1 - (float) Math.exp(-SPRING * Math.min(seconds, .1f)));
        return true;
    }

    /** Signed distance of a station from the centre, taking the shorter way round. */
    static float offset(int index, float position, int count) {
        float offset = (index - position) % count;
        if (offset > count / 2f) offset -= count;
        if (offset < -count / 2f) offset += count;
        return offset;
    }
}
