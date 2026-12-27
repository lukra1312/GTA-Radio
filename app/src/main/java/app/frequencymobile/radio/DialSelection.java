package app.frequencymobile.radio;

import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Dial and station on show, shared by the phone and the car display. Favourites form a dial next to the games. */
final class DialSelection {
    static final String FAVOURITES = "favourites";

    final CarDialMotion motion = new CarDialMotion();
    private final Catalog catalog;
    private final SharedPreferences preferences;
    /** Kept while the app runs, so that a game opens where it was left. */
    private static final Map<String, String> lastStations = new HashMap<>();
    /** Null while the favourites are shown. */
    private Catalog.Game game;
    private Catalog.Game lastGame;
    private List<Catalog.Station> stations = Collections.emptyList();
    private Catalog.Station followed;
    private boolean followedFavourites;
    private float shift;

    DialSelection(Catalog catalog, SharedPreferences preferences, Catalog.Station start) {
        this.catalog = catalog;
        this.preferences = preferences;
        Catalog.Station station = start != null ? start : catalog.station(Catalog.DEFAULT_STATION);
        lastGame = station.game;
        show(home(station), station.id);
        followed = station;
        followedFavourites = playingFavourites();
    }

    Catalog.Game game() { return game; }
    boolean favourites() { return game == null; }
    String id() { return game == null ? FAVOURITES : game.id; }
    List<Catalog.Station> stations() { return stations; }

    /** Vertical entrance offset while the dial changes. */
    float shift() { return shift; }

    Catalog.Station centred() {
        int index = motion.index();
        return index < 0 || index >= stations.size() ? null : stations.get(index);
    }

    /** @return whether Next and Previous would currently move through another dial than the one shown */
    boolean differsFromPlayback() { return playingFavourites() != favourites(); }

    /** @return whether this dial was drawn for the stations on show */
    boolean matches(CarDialRenderer renderer) {
        return renderer != null && renderer.items.size() == stations.size() && renderer.theme.gameId.equals(id());
    }

    // The methods below return whether the dial has to be prepared again.

    /** Steps through the favourites, if there are any, and all games with stations. */
    boolean changeGame(int direction, Catalog.Station playing) {
        List<Catalog.Game> dials = games();
        if (!stationsOf(null).isEmpty()) dials.add(0, null);
        if (dials.isEmpty()) return false;
        int current = dials.indexOf(game);
        Catalog.Game next = dials.get(current < 0 ? 0 : Math.floorMod(current + direction, dials.size()));
        if (next == game) return false;
        open(next, playing);
        shift = direction;
        return true;
    }

    /**
     * Opens a game or, with null, the favourites. Hidden games can be opened too.
     * @return false if it is open already or has no stations
     */
    boolean openDial(Catalog.Game next, Catalog.Station playing) {
        if (next == game || stationsOf(next).isEmpty()) return false;
        open(next, playing);
        return true;
    }

    /** Switches between the favourites and the last game. Does nothing while no favourite can be played. */
    boolean toggleFavourites(Catalog.Station playing) {
        Catalog.Game next = favourites() ? lastGame : null;
        if (stationsOf(next).isEmpty()) return false;
        open(next, playing);
        shift = next == null ? -1 : 1;
        return true;
    }

    boolean refresh(Catalog.Station playing) {
        List<Catalog.Station> updated = stationsOf(game);
        if (updated.isEmpty()) {
            Catalog.Game next = playing != null && !stationsOf(playing.game).isEmpty() ? playing.game : null;
            if (next == null) {
                List<Catalog.Game> games = games();
                if (!games.isEmpty()) next = games.get(0);
            }
            if (next != null && next != game) {
                open(next, playing);
                return true;
            }
        }
        if (updated.equals(stations)) return false;
        Catalog.Station centred = centred();
        if (centred == null) centred = playing;
        int index = updated.indexOf(centred);
        // A removed station makes room for its neighbour.
        if (index < 0) index = Math.max(0, Math.min(motion.index(), updated.size() - 1));
        stations = updated;
        motion.reset(updated.size(), index);
        return true;
    }

    /**
     * Turns the dial to a newly playing station. Other updates leave it where the user put it.
     * @param started playback has just started, so show its station in any case
     */
    boolean follow(Catalog.Station playing, boolean started, boolean userTuning) {
        if (playing == null) return false;
        boolean fromFavourites = playingFavourites();
        boolean changed = playing != followed || fromFavourites != followedFavourites;
        followed = playing;
        followedFavourites = fromFavourites;
        lastStations.put(playing.game.id, playing.id);
        if (fromFavourites) lastStations.put(FAVOURITES, playing.id);
        if (userTuning || (!changed && !started)) return false;
        Catalog.Game home = home(playing);
        if (home != game) {
            show(home, playing.id);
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

    private boolean playingFavourites() {
        return preferences.getBoolean(RadioService.FAVOURITES_PLAYBACK, false);
    }

    /** The dial a playing station belongs to: null stands for the favourites. */
    private Catalog.Game home(Catalog.Station playing) {
        return playingFavourites() && stationsOf(null).contains(playing) ? null : playing.game;
    }

    private void open(Catalog.Game next, Catalog.Station playing) {
        boolean contains = playing != null && stationsOf(next).contains(playing);
        show(next, contains ? playing.id : lastStations.get(next == null ? FAVOURITES : next.id));
    }

    private void show(Catalog.Game next, String stationId) {
        game = next;
        if (next != null) lastGame = next;
        stations = stationsOf(next);
        Catalog.Station station = stationId == null ? null : catalog.station(stationId);
        motion.reset(stations.size(), Math.max(0, stations.indexOf(station)));
    }

    private List<Catalog.Station> stationsOf(Catalog.Game dial) {
        return catalog.availableStations(dial != null ? dial.stations : catalog.favouriteStations(
                preferences.getStringSet(RadioService.FAVOURITES_KEY, Collections.emptySet())));
    }

    private List<Catalog.Game> games() {
        List<Catalog.Game> games = new ArrayList<>();
        for (Catalog.Game candidate : catalog.selectableGames()) {
            if (!catalog.availableStations(candidate.stations).isEmpty()) games.add(candidate);
        }
        return games;
    }
}
