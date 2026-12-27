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

    /** Where a tile sits in the grid. {@code distance} counts the steps from the playing station. */
    record Place(int slot, int columns, int rows, int distance, boolean favourites) {
        String path() {
            return "carousel-" + slot + "-" + columns + "-" + rows + "-" + distance + (favourites ? "-f" : "");
        }

        /** @return null if this is not the path of a carousel tile */
        static Place parse(String path) {
            String[] parts = path.split("-");
            if (parts.length < 5 || !"carousel".equals(parts[0])) return null;
            try {
                Place place = new Place(Integer.parseInt(parts[1]), Integer.parseInt(parts[2]),
                        Integer.parseInt(parts[3]), Integer.parseInt(parts[4]), parts.length > 5);
                boolean valid = place.columns > 0 && place.columns <= 12 && place.rows > 0 && place.rows <= 60
                        && place.slot >= 0 && place.slot < place.columns * place.rows && place.distance >= 0;
                return valid ? place : null;
            } catch (NumberFormatException error) {
                return null;
            }
        }
    }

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
