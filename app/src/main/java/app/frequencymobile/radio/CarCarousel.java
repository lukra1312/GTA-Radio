package app.frequencymobile.radio;

import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;

/**
 * Arranges the car's station grid like a carousel: the playing station sits in the middle of the first row.
 * Android Auto does not tell apps how many tiles fit in a row, so the listener sets that once.
 */
enum CarCarousel {
    THREE(3, R.string.car_columns_three),
    FOUR(4, R.string.car_columns_four),
    FIVE(5, R.string.car_columns_five),
    SIX(6, R.string.car_columns_six),
    SEVEN(7, R.string.car_columns_seven);

    static final String KEY = "car_carousel_columns";
    final int columns;
    final int label;

    CarCarousel(int columns, int label) {
        this.columns = columns;
        this.label = label;
    }

    static CarCarousel selected(SharedPreferences preferences) {
        String saved = preferences.getString(KEY, "");
        for (CarCarousel option : values()) if (option.name().equals(saved)) return option;
        return FIVE;
    }

    void save(SharedPreferences preferences) { preferences.edit().putString(KEY, name()).apply(); }

    /** Number of stations shown before the playing one. */
    static int lead(int columns, int count) { return Math.max(0, Math.min(columns, count) - 1) / 2; }

    /** Turns the list so that the playing station follows {@link #lead} others. */
    static <T> List<T> turn(List<T> stations, int playing, int columns) {
        int count = stations.size();
        if (playing < 0 || count < 2) return stations;
        List<T> turned = new ArrayList<>(count);
        int first = playing - lead(columns, count);
        for (int i = 0; i < count; i++) turned.add(stations.get(Math.floorMod(first + i, count)));
        return turned;
    }
}
