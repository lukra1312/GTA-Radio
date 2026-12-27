package app.frequencymobile.radio;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class CarDialMotionTest {
    private static CarDialMotion dial(int count, int index) {
        CarDialMotion motion = new CarDialMotion();
        motion.reset(count, index);
        return motion;
    }

    private static void settle(CarDialMotion motion, long now) {
        for (int i = 0; i < 400 && motion.advance(.016f, now + i * 16L); i++) { }
        assertFalse(motion.moving());
    }

    @Test public void wrapsInBothDirections() {
        CarDialMotion motion = dial(9, 0);
        motion.step(-1);
        settle(motion, 0);
        assertEquals(8, motion.index());
        motion.step(1);
        motion.step(1);
        settle(motion, 0);
        assertEquals(1, motion.index());
    }

    @Test public void movesTheShortWayRound() {
        CarDialMotion motion = dial(10, 9);
        motion.moveTo(1);
        motion.advance(.05f, 0);
        assertTrue(motion.position() > 9);
        settle(motion, 0);
        assertEquals(1, motion.index());
        assertEquals(-1f, CarDialMotion.offset(9, 0, 10), 0);
        assertEquals(1f, CarDialMotion.offset(0, 9, 10), 0);
    }

    @Test public void dragSnapsToNearestStationAfterTheFingerLifts() {
        CarDialMotion motion = dial(9, 3);
        long now = 1000;
        for (int i = 0; i < 8; i++) assertEquals(0, motion.scroll(20, 2, 200, 100, now += 16));
        assertTrue(motion.advance(.016f, now));
        settle(motion, now + CarDialMotion.GESTURE_GAP_MS + 1);
        assertEquals(4, motion.index());
        assertEquals(4f, motion.position(), 0);
    }

    @Test public void verticalDragChangesOneGamePerGesture() {
        CarDialMotion motion = dial(9, 3);
        int changes = 0;
        long now = 1000;
        for (int i = 0; i < 20; i++) changes += motion.scroll(1, 30, 200, 100, now += 16);
        changes += motion.fling(0, -2000, 200, now);
        assertEquals(1, changes);
        assertEquals(3, motion.index());
        assertEquals(-1, motion.scroll(0, -120, 200, 100, now + 1000));
    }

    @Test public void flingIsLimitedAndFollowsTheFinger() {
        CarDialMotion motion = dial(25, 10);
        motion.fling(-90000, 0, 200, 0);
        settle(motion, 0);
        assertEquals(14, motion.index());
        motion.fling(300, 0, 200, 5000);
        settle(motion, 5000);
        assertEquals(13, motion.index());
    }

    @Test public void restingFingerKeepsHoldOfTheDial() {
        CarDialMotion motion = dial(9, 3);
        motion.hold();
        motion.scroll(70, 0, 200, 100, 1000);
        assertTrue(motion.advance(.016f, 9000));
        assertEquals(3.35f, motion.position(), .001f);
        motion.scroll(-10, 0, 200, 100, 9100);
        assertEquals(3.3f, motion.position(), .001f);
        motion.release();
        settle(motion, 9200);
        assertEquals(3, motion.index());
    }

    @Test public void copesWithFewStations() {
        CarDialMotion none = dial(0, 0);
        none.step(1);
        none.moveTo(2);
        assertEquals(-1, none.index());
        assertFalse(none.advance(.016f, 0));
        CarDialMotion one = dial(1, 0);
        one.step(1);
        one.fling(-5000, 0, 200, 0);
        one.scroll(400, 0, 200, 100, 0);
        assertEquals(0, one.index());
        assertFalse(one.moving());
    }
}
