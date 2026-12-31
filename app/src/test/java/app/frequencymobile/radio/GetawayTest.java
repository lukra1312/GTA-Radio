package app.frequencymobile.radio;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Random;
import org.junit.Test;

public class GetawayTest {
    private static final float FRAME = 1 / 60f;

    @Test public void idlingEndsTheGameAndItCanStartAgain() {
        Getaway game = new Getaway(new Random(3));
        game.steer(1);
        for (int i = 0; i < 60 * 300 && !game.over(); i++) game.step(FRAME);
        assertTrue(game.over());
        int score = game.score();
        game.step(1);
        assertEquals(score, game.score());
        game.start();
        assertFalse(game.over());
        assertEquals(0, game.score());
    }

    @Test public void aCarefulDriverGetsFar() {
        int far = 0;
        for (int seed = 0; seed < 20; seed++) {
            Getaway game = new Getaway(new Random(seed));
            for (int i = 0; i < 60 * 60 && !game.over(); i++) {
                game.steer(freest(game));
                game.step(FRAME);
            }
            if (!game.over()) far++;
        }
        assertTrue("Only " + far + " of 20 drives lasted a minute", far >= 15);
    }

    /** The lane with the most room ahead that can be reached past the cars beside. */
    private static int freest(Getaway game) {
        int best = 0;
        float most = -100;
        for (int lane = 0; lane < Getaway.LANES; lane++) {
            if (!reachable(game, lane)) continue;
            float room = Getaway.VIEW;
            for (Getaway.Thing thing : game.things) {
                if (!thing.note && thing.ahead > -1 && Math.abs(thing.lane - lane) < .9f) room = Math.min(room, thing.ahead);
            }
            room -= Math.abs(lane - game.lane()) * .6f;
            if (room > most) {
                most = room;
                best = lane;
            }
        }
        return best;
    }

    private static boolean reachable(Getaway game, int lane) {
        float from = Math.min(lane, game.lane()) - .7f, to = Math.max(lane, game.lane()) + .7f;
        if (Math.abs(lane - game.lane()) < .1f) return true;
        for (Getaway.Thing thing : game.things) {
            if (!thing.note && Math.abs(thing.ahead) < 1.7f && thing.lane > from && thing.lane < to
                    && Math.abs(thing.lane - game.lane()) > .62f) return false;
        }
        return true;
    }
}
