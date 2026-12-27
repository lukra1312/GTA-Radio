package app.frequencymobile.radio;

import static org.junit.Assert.assertEquals;

import java.util.List;
import java.util.Set;
import org.junit.Test;

public class GameVisibilityTest {
    private static final List<String> GAMES = List.of("vc", "sa", "v");

    @Test public void hidesAndShowsGames() {
        Set<String> hidden = GameVisibility.toggle(Set.of(), "sa", GAMES);
        assertEquals(Set.of("sa"), hidden);
        assertEquals(Set.of(), GameVisibility.toggle(hidden, "sa", GAMES));
    }

    @Test public void keepsTheLastGame() {
        assertEquals(Set.of("vc", "sa"), GameVisibility.toggle(Set.of("vc", "sa"), "v", GAMES));
    }
}
