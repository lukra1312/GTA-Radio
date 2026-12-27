package app.frequencymobile.radio;

import android.content.SharedPreferences;

/** Where a station resumes after a pause. */
enum AfterPause {
    CONTINUE(R.string.after_pause_continue),
    LIVE(R.string.after_pause_live);

    private static final String KEY = "after_pause";
    final int label;

    AfterPause(int label) { this.label = label; }

    static AfterPause selected(SharedPreferences preferences) {
        return LIVE.name().equals(preferences.getString(KEY, "")) ? LIVE : CONTINUE;
    }

    void save(SharedPreferences preferences) { preferences.edit().putString(KEY, name()).apply(); }
}
