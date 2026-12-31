package app.frequencymobile.radio;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import org.junit.Test;

public class SceneOrderTest {
    @Test public void alternatesAndShowsEveryPicture() {
        List<String> screens = List.of("a", "b", "c", "d", "e"), drawings = List.of("1", "2");
        List<String> order = SceneOrder.mix(screens, drawings, new Random(1));
        assertEquals(10, order.size());
        for (int i = 0; i < order.size(); i++) assertEquals(i % 2 == 0, screens.contains(order.get(i)));
        assertTrue(new HashSet<>(order).containsAll(screens) && new HashSet<>(order).containsAll(drawings));
    }

    @Test public void copesWithMissingPictures() {
        assertEquals(List.of("1"), SceneOrder.mix(List.of(), List.of("1"), new Random(1)));
        assertEquals(List.of("a"), SceneOrder.mix(List.of("a"), List.of(), new Random(1)));
    }
}
