package app.frequencymobile.radio;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class BufferAheadTest {
    private static final long TARGET = BufferAhead.FIFTEEN.targetMs;

    @Test public void waitsUntilTheListenerStays() {
        assertFalse(BufferAhead.load(false, 50_000, TARGET, BufferAhead.SETTLE_MS - 1, 0));
        assertTrue(BufferAhead.load(false, 50_000, TARGET, BufferAhead.SETTLE_MS, 0));
    }

    @Test public void fillsToTheTargetThenRefillsInBlocks() {
        assertTrue(BufferAhead.load(true, TARGET - 1, TARGET, 60_000, 0));
        assertFalse(BufferAhead.load(true, TARGET, TARGET, 60_000, 0));
        assertFalse(BufferAhead.load(false, TARGET - BufferAhead.REFILL_MS, TARGET, 60_000, 0));
        assertTrue(BufferAhead.load(false, TARGET - BufferAhead.REFILL_MS - 1, TARGET, 60_000, 0));
    }

    @Test public void staysWithinItsLimits() {
        assertFalse(BufferAhead.load(true, 0, BufferAhead.SHORT.targetMs, 60_000, 0));
        assertFalse(BufferAhead.load(true, 60_000, TARGET, 60_000, BufferAhead.MAX_BYTES));
        assertEquals(0, BufferAhead.minutes(-1));
        assertEquals(14, BufferAhead.minutes(899_999));
    }
}
