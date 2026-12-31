package app.frequencymobile.radio;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Rules of the mini game: steer through the traffic and collect notes. Lengths are in cars, sideways in lanes. */
final class Getaway {
    static final int LANES = 4;
    static final int LIVES = 3;
    /** Rows appear this far ahead of the player. */
    static final float VIEW = 9;
    private static final float START_SPEED = 4.2f, TOP_SPEED = 9.5f;
    private static final float SAFE_SECONDS = 1.6f;

    static final class Thing {
        final boolean note, police;
        final int look;
        float lane, ahead;
        private float target;

        Thing(int lane, float ahead, boolean note, boolean police, int look) {
            this.lane = target = lane;
            this.ahead = ahead;
            this.note = note;
            this.police = police;
            this.look = look;
        }
    }

    final List<Thing> things = new ArrayList<>();
    private final Random random;
    private float lane, target, speed, distance, nextRow, safe;
    private int notes, lives;

    Getaway(Random random) {
        this.random = random;
        start();
    }

    void start() {
        things.clear();
        lane = target = 1.5f;
        speed = START_SPEED;
        distance = safe = 0;
        nextRow = 3;
        notes = 0;
        lives = LIVES;
    }

    float lane() { return lane; }
    float distance() { return distance; }
    int lives() { return lives; }
    int score() { return (int) (distance / 4) + notes * 10; }
    boolean over() { return lives == 0; }
    boolean safe() { return safe > 0; }

    /** @param lane from 0 to the last lane, also in between */
    void steer(float lane) { target = Math.max(0, Math.min(LANES - 1, lane)); }

    void step(float seconds) {
        if (over()) return;
        speed = Math.min(TOP_SPEED, speed + .09f * seconds);
        distance += speed * seconds;
        safe = Math.max(0, safe - seconds);
        lane = approach(lane, target, 9 * seconds);
        for (Thing thing : things) {
            // Cars drive along at almost half the speed, notes stay where they are.
            thing.ahead -= speed * (thing.note ? 1 : .58f) * seconds;
            if (thing.police && thing.ahead < 5 && thing.target == thing.lane) chase(thing);
            thing.lane = approach(thing.lane, thing.target, .9f * seconds);
        }
        if (distance >= nextRow) addRow();
        for (int i = things.size() - 1; i >= 0; i--) {
            Thing thing = things.get(i);
            boolean touches = Math.abs(thing.ahead) < (thing.note ? .75f : .88f) && Math.abs(thing.lane - lane) < .62f;
            if (thing.note && touches) {
                notes++;
                things.remove(i);
            } else if (!thing.note && touches && safe == 0) {
                lives--;
                safe = SAFE_SECONDS;
                speed = Math.max(START_SPEED, speed * .7f);
                things.remove(i);
            } else if (thing.ahead < -3) {
                things.remove(i);
            }
        }
    }

    /** Moves a police car over by one lane, towards the player. */
    private void chase(Thing police) {
        police.target += Math.signum(Math.round(lane) - police.target);
    }

    /** At least two lanes stay free in every row, so there is always a way through. */
    private void addRow() {
        int first = random.nextInt(LANES), second = random.nextInt(LANES);
        boolean police = distance > 60 && random.nextInt(4) == 0;
        things.add(new Thing(first, VIEW, false, police, random.nextInt(4)));
        if (second != first && !police) things.add(new Thing(second, VIEW, false, false, random.nextInt(4)));
        int free = random.nextInt(LANES);
        if (free != first && free != second) things.add(new Thing(free, VIEW + 1, true, false, 0));
        nextRow = distance + 8 + random.nextFloat() * 3;
    }

    private static float approach(float value, float target, float most) {
        return value + Math.max(-most, Math.min(most, target - value));
    }
}
