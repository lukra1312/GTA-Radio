package app.frequencymobile.radio;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Game and station shown on a dial, shared by the phone and the car display. */
final class DialSelection {
    final CarDialMotion motion = new CarDialMotion();
    private final Catalog catalog;
    private final Map<String, String> lastStations = new HashMap<>();
    private Catalog.Game game;
    private List<Catalog.Station> stations = Collections.emptyList();
    private Catalog.Station followed;
    private float shift;

    DialSelection(Catalog catalog, Catalog.Station start) {
        this.catalog = catalog;
        Catalog.Station station = start != null ? start : catalog.station(Catalog.DEFAULT_STATION);
        show(station.game, station.id);
    }

    Catalog.Game game() { return game; }
    List<Catalog.Station> stations() { return stations; }

    /** Vertical entrance offset while the game changes. */
    float shift() { return shift; }

    Catalog.Station centred() {
        int index = motion.index();
        return index < 0 || index >= stations.size() ? null : stations.get(index);
    }

    /** @return whether this dial was drawn for the current game and stations */
    boolean matches(CarDialRenderer renderer) {
        return renderer != null && renderer.items.size() == stations.size() && renderer.theme.gameId.equals(game.id);
    }

    // The methods below return whether the dial has to be prepared again.

    boolean changeGame(int direction, Catalog.Station playing) {
        List<Catalog.Game> games = games();
        if (games.isEmpty()) return false;
        int current = games.indexOf(game);
        Catalog.Game next = current < 0 ? games.get(0)
                : games.get(Math.floorMod(current + direction, games.size()));
        if (next == game) return false;
        show(next, playing != null && playing.game == next ? playing.id : lastStations.get(next.id));
        shift = direction;
        return true;
    }

    boolean refresh(Catalog.Station playing) {
        List<Catalog.Station> updated = catalog.availableStations(game.stations);
        if (updated.isEmpty()) {
            List<Catalog.Game> games = games();
            if (!games.isEmpty()) {
                show(games.get(0), null);
                return true;
            }
        }
        if (updated.equals(stations)) return false;
        Catalog.Station centred = centred();
        show(game, centred != null ? centred.id : playing != null ? playing.id : null);
        return true;
    }

    /**
     * Turns the dial to a newly playing station. Other updates leave it where the user put it.
     * @param started playback has just started, so show its station in any case
     */
    boolean follow(Catalog.Station playing, boolean started, boolean userTuning) {
        if (playing == null) return false;
        boolean changed = playing != followed;
        followed = playing;
        lastStations.put(playing.game.id, playing.id);
        if (userTuning || (!changed && !started)) return false;
        if (playing.game != game) {
            show(playing.game, playing.id);
            return true;
        }
        int index = stations.indexOf(playing);
        if (index >= 0 && index != motion.index()) motion.moveTo(index);
        return false;
    }

    /** @return whether another frame is needed */
    boolean advance(float seconds, long now) {
        shift *= (float) Math.exp(-12 * seconds);
        if (Math.abs(shift) < .004f) shift = 0;
        return motion.advance(seconds, now) || shift != 0;
    }

    private void show(Catalog.Game next, String stationId) {
        game = next;
        stations = catalog.availableStations(next.stations);
        Catalog.Station station = stationId == null ? null : catalog.station(stationId);
        motion.reset(stations.size(), Math.max(0, stations.indexOf(station)));
    }

    private List<Catalog.Game> games() {
        List<Catalog.Game> games = new ArrayList<>();
        for (Catalog.Game candidate : catalog.availableGames()) {
            if (!catalog.availableStations(candidate.stations).isEmpty()) games.add(candidate);
        }
        return games;
    }
}
