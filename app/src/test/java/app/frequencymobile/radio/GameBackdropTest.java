package app.frequencymobile.radio;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class GameBackdropTest {
    private static final int[] COLOURS = {0xffff4fae, 0xff25cfe0, 0xff4a1378};

    @Test public void paintsOpaqueAndRepeatablePictures() {
        int[] logo = new int[60 * 120];
        for (int i = 60 * 40; i < 60 * 70; i++) logo[i] = 0xffffffff;
        int[] first = GameBackdrop.paint(COLOURS, logo, 60, 120, GameBackdrop.Style.LOGO);
        for (int pixel : first) assertEquals(0xff, pixel >>> 24);
        // The car carousel relies on this: the same game always gives the same backdrop.
        assertArrayEquals(first, GameBackdrop.paint(COLOURS, logo, 60, 120, GameBackdrop.Style.LOGO));
        GameBackdrop.paint(COLOURS, null, 8, 8, GameBackdrop.Style.MIST);
    }

    @Test public void blurKeepsBrightness() {
        float[] plane = new float[900];
        plane[15 * 30 + 15] = 900;
        GameBackdrop.blur(plane, 30, 30, 2);
        float sum = 0;
        for (float value : plane) sum += value;
        assertEquals(900, sum, 1);
        assertTrue(plane[15 * 30 + 15] < 100);
    }
}
