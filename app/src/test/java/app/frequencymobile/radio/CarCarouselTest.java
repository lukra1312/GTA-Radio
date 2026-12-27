package app.frequencymobile.radio;

import static org.junit.Assert.assertEquals;

import java.util.List;
import org.junit.Test;

public class CarCarouselTest {
    private static final List<Integer> STATIONS = List.of(0, 1, 2, 3, 4, 5, 6);

    @Test public void playingStationSitsInTheMiddleOfTheRow() {
        assertEquals(List.of(1, 2, 3, 4, 5, 6, 0), CarCarousel.turn(STATIONS, 3, 5));
        assertEquals(List.of(5, 6, 0, 1, 2, 3, 4), CarCarousel.turn(STATIONS, 0, 5));
        assertEquals(List.of(5, 6, 0, 1, 2, 3, 4), CarCarousel.turn(STATIONS, 6, 3));
    }

    @Test public void copesWithShortAndUnknownLists() {
        assertEquals(List.of(1, 0), CarCarousel.turn(List.of(0, 1), 1, 5));
        assertEquals(List.of(2, 0, 1), CarCarousel.turn(List.of(0, 1, 2), 0, 7));
        assertEquals(STATIONS, CarCarousel.turn(STATIONS, -1, 5));
    }
}
