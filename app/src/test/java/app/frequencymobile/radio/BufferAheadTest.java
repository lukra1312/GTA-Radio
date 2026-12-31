package app.frequencymobile.radio;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class BufferAheadTest {
    private static final long TARGET = BufferAhead.FIFTEEN.targetMs;
    private static final long MEGABYTE = 1024 * 1024;
    private static final long MAX_BYTES = 72 * MEGABYTE;

    @Test public void waitsUntilTheListenerStays() {
        assertFalse(BufferAhead.load(false, 50_000, TARGET, BufferAhead.SETTLE_MS - 1, 0, MAX_BYTES));
        assertTrue(BufferAhead.load(false, 50_000, TARGET, BufferAhead.SETTLE_MS, 0, MAX_BYTES));
    }

    @Test public void fillsToTheTargetThenRefillsInBlocks() {
        assertTrue(BufferAhead.load(true, TARGET - 1, TARGET, 60_000, 0, MAX_BYTES));
        assertFalse(BufferAhead.load(true, TARGET, TARGET, 60_000, 0, MAX_BYTES));
        assertFalse(BufferAhead.load(false, TARGET - BufferAhead.REFILL_MS, TARGET, 60_000, 0, MAX_BYTES));
        assertTrue(BufferAhead.load(false, TARGET - BufferAhead.REFILL_MS - 1, TARGET, 60_000, 0, MAX_BYTES));
    }

    @Test public void staysWithinItsLimits() {
        assertFalse(BufferAhead.load(true, 0, BufferAhead.SHORT.targetMs, 60_000, 0, MAX_BYTES));
        assertFalse(BufferAhead.load(true, 60_000, TARGET, 60_000, MAX_BYTES, MAX_BYTES));
        assertEquals(0, BufferAhead.minutes(-1));
        assertEquals(14, BufferAhead.minutes(899_999));
    }

    @Test public void loadsLessOnDevicesWithLittleMemory() {
        assertEquals(MAX_BYTES, BufferAhead.maxBytes(512 * MEGABYTE));
        assertEquals(MAX_BYTES, BufferAhead.maxBytes(256 * MEGABYTE));
        assertEquals(32 * MEGABYTE, BufferAhead.maxBytes(96 * MEGABYTE));
    }
}
