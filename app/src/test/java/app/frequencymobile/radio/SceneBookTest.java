package app.frequencymobile.radio;

import static org.junit.Assert.*;

import org.junit.Test;

public class SceneBookTest {
    @Test public void everyGameHasTwoDifferentScenes() {
        for (CarDialTheme theme : CarDialTheme.values()) {
            SceneArt.Look[] looks = SceneBook.of(theme);
            assertEquals(2, looks.length);
            assertNotEquals(looks[0].place(), looks[1].place());
        }
    }

    @Test public void scenesTakeTurnsWithoutAJump() {
        float turn = SceneBook.TURN_SECONDS;
        assertEquals(0, SceneBook.turn(0), 0);
        assertEquals(0, SceneBook.turn(turn / 2), 0);
        assertEquals(.5f, SceneBook.turn(turn - SceneBook.FADE_SECONDS / 2), .01f);
        assertEquals(1, SceneBook.turn(turn), 0);
        assertEquals(0, SceneBook.turn(2 * turn), 0);
    }
}
