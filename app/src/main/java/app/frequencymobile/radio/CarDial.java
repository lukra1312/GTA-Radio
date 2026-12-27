package app.frequencymobile.radio;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.Typeface;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Builds dials from the bundled artwork. */
final class CarDial {
    /** Dials are prepared here because decoding artwork would stall the display. */
    static final ExecutorService PAINTER = Executors.newSingleThreadExecutor();
    private static Typeface pixelFont;
    private static Bitmap scene;
    private static String sceneGame;

    private CarDial() {}

    /** @param game null for the favourites, which come from several games */
    static CarDialRenderer renderer(Context context, Catalog.Game game, List<Catalog.Station> stations,
                                    int width, int height, Rect stable, boolean square) {
        List<CarDialRenderer.Item> items = new ArrayList<>(stations.size());
        for (Catalog.Station station : stations) {
            items.add(new CarDialRenderer.Item(station.name, game == null ? station.game.name : null,
                    Artwork.logo(context, station.logo()), station.darkLogo));
        }
        return new CarDialRenderer(game == null ? CarDialTheme.FAVOURITES : CarDialTheme.of(game.id), items,
                game == null ? null : scene(context, game),
                game == null ? null : Artwork.logo(context, game.art("badge")), pixelFont(context), width, height, stable, square);
    }

    /** Adds the minutes loaded ahead to a status line. */
    static String withBuffer(Context context, String status, long bufferedMs) {
        long minutes = BufferAhead.minutes(bufferedMs);
        return minutes == 0 ? status : status + " · " + context.getString(R.string.buffer_status, minutes);
    }

    /** @param favourites shows the neighbours among the favourites instead of the station's game */
    static Bitmap artwork(Context context, Catalog.Station station, boolean favourites, int size) {
        Catalog catalog = Catalog.get(context);
        List<Catalog.Station> stations = catalog.availableStations(favourites
                ? catalog.favouriteStations(context.getSharedPreferences(RadioService.PREFS, Context.MODE_PRIVATE)
                        .getStringSet(RadioService.FAVOURITES_KEY, java.util.Collections.emptySet()))
                : station.game.stations);
        if (!stations.contains(station)) stations = List.of(station);
        Bitmap image = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        renderer(context, favourites ? null : station.game, stations, size, size, null, true)
                .draw(new Canvas(image), stations.indexOf(station), 0, null);
        return image;
    }

    /** A single station in its game's style, for grids in media apps. */
    static Bitmap tile(Context context, Catalog.Station station, int size) {
        Bitmap image = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        renderer(context, station.game, List.of(station), size, size, null, true).draw(new Canvas(image), 0, 0, null);
        return image;
    }

    private static synchronized Bitmap scene(Context context, Catalog.Game game) {
        // Grids ask for many tiles of the same game in a row.
        if (scene == null || !game.id.equals(sceneGame)) {
            scene = Artwork.bitmap(context, game.art(Artwork.coverScene(game)));
            sceneGame = game.id;
        }
        return scene;
    }

    private static synchronized Typeface pixelFont(Context context) {
        if (pixelFont == null) {
            pixelFont = Typeface.createFromAsset(context.getAssets(), "font/DotGothic16-Regular.ttf");
        }
        return pixelFont;
    }
}
