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
                game == null ? null : Artwork.bitmap(context, game.art(Artwork.coverScene(game))),
                game == null ? null : Artwork.logo(context, game.art("badge")), pixelFont(context), width, height, stable, square);
    }

    /** Adds the minutes loaded ahead to a status line. */
    static String withBuffer(Context context, String status, long bufferedMs) {
        long minutes = BufferAhead.minutes(bufferedMs);
        return minutes == 0 ? status : status + " · " + context.getString(R.string.buffer_status, minutes);
    }

    static Bitmap artwork(Context context, Catalog.Station station, int size) {
        List<Catalog.Station> stations = Catalog.get(context).availableStations(station.game.stations);
        if (!stations.contains(station)) stations = List.of(station);
        Bitmap image = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        renderer(context, station.game, stations, size, size, null, true)
                .draw(new Canvas(image), stations.indexOf(station), 0, null);
        return image;
    }

    private static synchronized Typeface pixelFont(Context context) {
        if (pixelFont == null) {
            pixelFont = Typeface.createFromAsset(context.getAssets(), "font/DotGothic16-Regular.ttf");
        }
        return pixelFont;
    }
}
