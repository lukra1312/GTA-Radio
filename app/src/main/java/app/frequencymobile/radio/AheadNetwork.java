package app.frequencymobile.radio;

import android.content.SharedPreferences;

/** Networks that may be used to load a station minutes ahead. */
enum AheadNetwork {
    WIFI(R.string.ahead_wifi),
    ANY(R.string.ahead_any);

    static final String KEY = "buffer_ahead_network";
    final int label;

    AheadNetwork(int label) { this.label = label; }

    static AheadNetwork selected(SharedPreferences preferences) {
        return ANY.name().equals(preferences.getString(KEY, "")) ? ANY : WIFI;
    }

    void save(SharedPreferences preferences) { preferences.edit().putString(KEY, name()).apply(); }
}
