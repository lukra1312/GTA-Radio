package app.frequencymobile.radio;

import android.content.SharedPreferences;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Games left out of the game selection. Unlike excluded games they keep their favourites. */
final class GameVisibility {
    static final String KEY = "hidden_games";
    private static final String CHOSEN = "games_chosen";

    private GameVisibility() {}

    static Set<String> hidden(SharedPreferences preferences) {
        return preferences.getStringSet(KEY, Collections.emptySet());
    }

    /** @return whether the listener has been asked once which games to show */
    static boolean chosen(SharedPreferences preferences) { return preferences.getBoolean(CHOSEN, false); }

    static void setChosen(SharedPreferences preferences) { preferences.edit().putBoolean(CHOSEN, true).apply(); }

    static void save(SharedPreferences preferences, Set<String> hidden) {
        preferences.edit().putStringSet(KEY, new HashSet<>(hidden)).apply();
    }

    /** Shows or hides a game. The last visible game cannot be hidden. */
    static Set<String> toggle(Set<String> hidden, String gameId, List<String> games) {
        Set<String> result = new HashSet<>(hidden);
        if (result.remove(gameId)) return result;
        result.add(gameId);
        return result.containsAll(games) ? new HashSet<>(hidden) : result;
    }
}
