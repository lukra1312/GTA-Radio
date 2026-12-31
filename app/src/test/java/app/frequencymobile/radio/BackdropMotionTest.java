package app.frequencymobile.radio;

import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class BackdropMotionTest {
    private static final int STRIDE = (BackdropMotion.COLUMNS + 1) * 2;

    @Test public void coversTheScreenWithoutFoldsAtAnyTime() {
        float[] grid = BackdropMotion.grid();
        for (float seconds = 0; seconds < 600; seconds += .7f) {
            BackdropMotion.bend(grid, seconds, 1080, 2400);
            for (int i = 0; i < grid.length; i += 2) {
                int column = i % STRIDE / 2, row = i / STRIDE;
                if (column == 0) assertTrue(grid[i] <= 0);
                else assertTrue(grid[i] > grid[i - 2]);
                if (column == BackdropMotion.COLUMNS) assertTrue(grid[i] >= 1080);
                if (row == 0) assertTrue(grid[i + 1] <= 0);
                else assertTrue(grid[i + 1] > grid[i + 1 - STRIDE]);
                if (row == BackdropMotion.ROWS) assertTrue(grid[i + 1] >= 2400);
            }
        }
    }

    @Test public void movesSmoothly() {
        float[] before = BackdropMotion.grid(), after = BackdropMotion.grid();
        BackdropMotion.bend(before, 10, 1080, 2400);
        BackdropMotion.bend(after, 10.033f, 1080, 2400);
        int middle = before.length / 2 / 2 * 2;
        assertNotEquals(before[middle], after[middle], .01f);
        for (int i = 0; i < before.length; i++) assertTrue(Math.abs(before[i] - after[i]) < 5);
    }
}
