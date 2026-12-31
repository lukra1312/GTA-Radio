package app.frequencymobile.radio;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Rules of the mini-game Signal Drift: a radio signal drifts upwards and is steered sideways through pairs
 * of transmitter masts, past patches of static. One unit is the width of the field.
 */
final class SignalGame {
    enum Kind { MASTS, STATIC, SPARK }
    enum Event { NONE, PASSED, CLEAR, SPARK, HIT, OVER }

    static final class Item {
        final Kind kind;
        final float x, half;
        float y;
        boolean done;

        /** @param half half the gap between masts, or the radius */
        Item(Kind kind, float x, float y, float half) {
            this.kind = kind;
            this.x = x;
            this.y = y;
            this.half = half;
        }
    }

    static final int FULL_STRENGTH = 3, SPARKS_PER_BAR = 8;
    static final float RADIUS = .03f;
    private static final float SPACING = .78f, EDGE = .08f;

    final List<Item> items = new ArrayList<>();
    private final Random random;
    private final float length, line;
    private float x = .5f, target = .5f, untilNext, lastGate = .5f, safe;
    private int score, combo, strength = FULL_STRENGTH, sparks, passed;

    /** @param length height of the field; the signal stays near its lower end */
    SignalGame(float length, Random random) {
        this.length = length;
        this.random = random;
        line = length * .76f;
    }

    float x() { return x; }
    float line() { return line; }
    int score() { return score; }
    int strength() { return strength; }
    int multiplier() { return Math.min(5, 1 + combo / 3); }
    boolean over() { return strength <= 0; }
    /** Shortly after a hit nothing else can hurt the signal. */
    boolean shielded() { return safe > 0; }
    float speed() { return Math.min(1.25f, .55f + .012f * passed); }

    void steer(float change) { target = Math.max(EDGE, Math.min(1 - EDGE, target + change)); }

    Event advance(float seconds) {
        if (over()) return Event.OVER;
        x += (target - x) * (1 - (float) Math.exp(-16 * seconds));
        safe = Math.max(0, safe - seconds);
        float travel = speed() * seconds;
        untilNext -= travel;
        if (untilNext <= 0) {
            untilNext += SPACING;
            addRow();
        }
        Event event = Event.NONE;
        for (Item item : items) {
            float before = item.y;
            item.y += travel;
            if (item.done) continue;
            if (item.kind == Kind.MASTS) {
                if (before < line && item.y >= line) event = worst(event, pass(item));
            } else if (Math.hypot(item.x - x, item.y - line) < item.half + RADIUS) {
                if (item.kind == Kind.STATIC && shielded()) continue;
                item.done = true;
                event = worst(event, item.kind == Kind.SPARK ? collect() : hit());
            }
        }
        items.removeIf(item -> item.y > length + .3f || item.done && item.kind == Kind.SPARK);
        return over() ? Event.OVER : event;
    }

    private Event pass(Item gate) {
        gate.done = true;
        passed++;
        float off = Math.abs(gate.x - x);
        if (off > gate.half - RADIUS * .5f) return shielded() ? Event.NONE : hit();
        boolean clear = off < gate.half * .4f;
        combo = clear ? combo + 1 : 0;
        score += (clear ? 2 : 1) * multiplier();
        return clear ? Event.CLEAR : Event.PASSED;
    }

    private Event collect() {
        score += multiplier();
        if (++sparks % SPARKS_PER_BAR == 0) strength = Math.min(FULL_STRENGTH, strength + 1);
        return Event.SPARK;
    }

    private Event hit() {
        strength--;
        combo = 0;
        safe = 1.2f;
        return Event.HIT;
    }

    private static Event worst(Event a, Event b) { return a.ordinal() > b.ordinal() ? a : b; }

    /** Adds masts within reach of the last pair, and something in between that leaves the way open. */
    private void addRow() {
        float half = Math.max(.105f, .18f - .0012f * passed), reach = .4f;
        float low = Math.max(half + EDGE, lastGate - reach), high = Math.min(1 - half - EDGE, lastGate + reach);
        float gate = low + random.nextFloat() * (high - low), between = (gate + lastGate) / 2, y = -.2f;
        items.add(new Item(Kind.MASTS, gate, y, half));
        if (!items.isEmpty() && passed + items.size() > 2) {
            float middle = y + SPACING / 2;
            if (random.nextFloat() < .5f) {
                items.add(new Item(Kind.SPARK, between, middle, .035f));
            } else {
                float radius = .06f + .03f * random.nextFloat(), side = between < .5f ? 1 : -1;
                items.add(new Item(Kind.STATIC, between + side * (radius + .13f + .1f * random.nextFloat()), middle, radius));
            }
        }
        lastGate = gate;
    }
}
