package app.frequencymobile.radio;

import android.content.SharedPreferences;

/** How much of the current station is loaded in advance. Held in memory only, and dropped when the station changes. */
enum BufferAhead {
    SHORT(0, R.string.buffer_short),
    FIVE(5, R.string.buffer_five),
    FIFTEEN(15, R.string.buffer_fifteen),
    THIRTY(30, R.string.buffer_thirty),
    SIXTY(60, R.string.buffer_sixty);

    static final String KEY = "buffer_ahead";
    /** Skimming through stations must not load minutes of each. */
    static final long SETTLE_MS = 20_000;
    /** Refill in larger blocks, so the mobile radio can rest in between. */
    static final long REFILL_MS = 60_000;
    /** A little over an hour at typical bitrates. */
    private static final long MAX_BYTES = 72L * 1024 * 1024;

    final long targetMs;
    final int label;

    BufferAhead(int minutes, int label) {
        targetMs = minutes * 60_000L;
        this.label = label;
    }

    static BufferAhead selected(SharedPreferences preferences) {
        String saved = preferences.getString(KEY, "");
        for (BufferAhead option : values()) if (option.name().equals(saved)) return option;
        return THIRTY;
    }

    void save(SharedPreferences preferences) { preferences.edit().putString(KEY, name()).apply(); }

    /** The audio stays in the app's heap, so devices that allow less memory load less. */
    static long maxBytes(long heapBytes) { return Math.min(MAX_BYTES, heapBytes / 3); }

    /** Decides whether to load past the regular buffer. */
    static boolean load(boolean loading, long bufferedMs, long targetMs, long sinceTuneMs, long bytes, long maxBytes) {
        if (targetMs == 0 || sinceTuneMs < SETTLE_MS || bytes >= maxBytes) return false;
        return bufferedMs < (loading ? targetMs : targetMs - REFILL_MS);
    }

    /** Whole minutes ready to play without a connection. */
    static long minutes(long bufferedMs) { return Math.max(0, bufferedMs) / 60_000; }
}
