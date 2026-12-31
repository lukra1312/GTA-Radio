package app.frequencymobile.radio;

import static org.junit.Assert.*;

import java.util.Random;
import org.junit.Test;

public class SignalGameTest {
    /** Steers in a straight line from masts to masts, the way that is always left open. */
    private static SignalGame play(int seed, float seconds, boolean steer) {
        SignalGame game = new SignalGame(2.1f, new Random(seed));
        for (float t = 0; t < seconds && !game.over(); t += 1 / 60f) {
            SignalGame.Item next = null, last = null;
            for (SignalGame.Item item : game.items) {
                if (item.kind != SignalGame.Kind.MASTS) continue;
                if (item.y >= game.line()) { if (last == null || item.y < last.y) last = item; }
                else if (next == null || item.y > next.y) next = item;
            }
            if (steer && next != null) {
                float goal = last == null ? next.x : last.x + (next.x - last.x) * (game.line() - last.y) / (next.y - last.y);
                game.steer((goal - game.x()) * .5f);
            }
            game.advance(1 / 60f);
        }
        return game;
    }

    @Test public void everyGapCanBeReached() {
        for (int seed = 0; seed < 50; seed++) {
            SignalGame game = play(seed, 60, true);
            assertFalse("Seed " + seed + " ended with " + game.score(), game.over());
            assertTrue(game.score() > 60);
        }
    }

    @Test public void signalFadesWithoutSteering() {
        int lost = 0;
        for (int seed = 0; seed < 50; seed++) if (play(seed, 60, false).over()) lost++;
        assertTrue("Lost " + lost, lost > 45);
    }

    @Test public void signalStaysOnTheField() {
        SignalGame game = new SignalGame(2, new Random(1));
        game.steer(9);
        for (int i = 0; i < 60; i++) game.advance(1 / 60f);
        assertTrue(game.x() < 1);
    }
}
