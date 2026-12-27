package app.frequencymobile.radio;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.LruCache;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Builds dials, tiles and backdrops from the bundled artwork. */
final class CarDial {
    /** Dials are prepared here because decoding artwork would stall the display. */
    static final ExecutorService PAINTER = Executors.newSingleThreadExecutor();
    /** Longest side of a backdrop. It is blurred, so more pixels would not show. */
    private static final int BACKDROP_SIZE = 240;
    private static final LruCache<String, Bitmap> BACKDROPS = new LruCache<>(12);
    private static Typeface pixelFont;

    private CarDial() {}

    /** @param game null for the favourites, which come from several games */
    static CarDialRenderer renderer(Context context, Catalog.Game game, List<Catalog.Station> stations,
                                    int width, int height, Rect stable, boolean square) {
        List<CarDialRenderer.Item> items = new ArrayList<>(stations.size());
        for (Catalog.Station station : stations) {
            items.add(new CarDialRenderer.Item(station.name, game == null ? station.game.name : null,
                    Artwork.logo(context, station.dialLogo())));
        }
        return new CarDialRenderer(game == null ? CarDialTheme.FAVOURITES : CarDialTheme.of(game.id), items,
                backdrop(context, game, width, height, square ? GameBackdrop.Style.MIST : GameBackdrop.Style.LOGO),
                game == null || square ? null : Artwork.logo(context, game.art("logo")), pixelFont(context),
                width, height, stable, square);
    }

    /**
     * Small blurred picture in the game's colours, to be stretched over an area of this shape.
     * @param game null for the favourites
     */
    static Bitmap backdrop(Context context, Catalog.Game game, int width, int height, GameBackdrop.Style style) {
        float scale = (float) BACKDROP_SIZE / Math.max(width, height);
        int across = Math.max(8, Math.round(width * scale)), down = Math.max(8, Math.round(height * scale));
        String id = game == null ? DialSelection.FAVOURITES : game.id;
        String key = id + ' ' + across + 'x' + down + ' ' + style;
        synchronized (BACKDROPS) {
            Bitmap saved = BACKDROPS.get(key);
            if (saved == null) {
                Bitmap logo = game == null ? null : Artwork.logo(context, game.art("logo"));
                saved = paintBackdrop(CarDialTheme.of(id), logo, across, down, style);
                BACKDROPS.put(key, saved);
            }
            return saved;
        }
    }

    static Bitmap paintBackdrop(CarDialTheme theme, Bitmap logo, int width, int height, GameBackdrop.Style style) {
        int[] layer = null;
        if (logo != null) {
            float scale = width * style.logoWidth / logo.getWidth();
            if (width > height) scale = Math.max(width * .85f / logo.getWidth(), height * 1.3f / logo.getHeight());
            float halfWidth = logo.getWidth() * scale / 2, halfHeight = logo.getHeight() * scale / 2;
            float y = height * (height > width ? style.centre : .5f);
            Bitmap canvas = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            new Canvas(canvas).drawBitmap(logo, null, new RectF(width / 2f - halfWidth, y - halfHeight,
                    width / 2f + halfWidth, y + halfHeight), new Paint(Paint.FILTER_BITMAP_FLAG));
            layer = new int[width * height];
            canvas.getPixels(layer, 0, width, 0, 0, width, height);
        }
        int[] pixels = GameBackdrop.paint(theme.colours(), layer, width, height, style);
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888);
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
                        .getStringSet(RadioService.FAVOURITES_KEY, Collections.emptySet()))
                : station.game.stations);
        if (!stations.contains(station)) stations = List.of(station);
        Bitmap image = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        renderer(context, favourites ? null : station.game, stations, size, size, null, true)
                .draw(new Canvas(image), stations.indexOf(station), 0, null);
        return image;
    }

    /** A single station on its game's colours, for grids in media apps. */
    static Bitmap tile(Context context, Catalog.Station station, int size) {
        return tile(backdrop(context, station.game, size, size, GameBackdrop.Style.MIST), null,
                Artwork.logo(context, station.dialLogo()), .86f, 1, size);
    }

    static Bitmap gameTile(Context context, Catalog.Game game, int size) {
        Bitmap image = tile(backdrop(context, game, size, size, GameBackdrop.Style.MIST), null, null, 0, 0, size);
        Bitmap logo = Artwork.logo(context, game.art("logo"));
        if (logo != null) {
            float scale = Math.min(size * .8f / logo.getWidth(), size * .66f / logo.getHeight());
            float halfWidth = logo.getWidth() * scale / 2, halfHeight = logo.getHeight() * scale / 2;
            new Canvas(image).drawBitmap(logo, null, new RectF(size / 2f - halfWidth, size / 2f - halfHeight,
                    size / 2f + halfWidth, size / 2f + halfHeight), new Paint(Paint.FILTER_BITMAP_FLAG));
        }
        return image;
    }

    /**
     * A tile of the car carousel. The backdrop runs across all tiles and depends only on the place in the
     * grid, so it stands still while the logos move on. Depth is painted into the tiles, as all have one size.
     */
    static Bitmap carouselTile(Context context, Catalog.Station station, CarCarousel.Place place, int size) {
        Bitmap band = backdrop(context, place.favourites() ? null : station.game, place.columns() * 100,
                place.rows() * 100, GameBackdrop.Style.MIST);
        int column = place.slot() % place.columns(), row = place.slot() / place.columns();
        Rect part = new Rect(band.getWidth() * column / place.columns(), band.getHeight() * row / place.rows(),
                band.getWidth() * (column + 1) / place.columns(), band.getHeight() * (row + 1) / place.rows());
        float share = place.distance() == 0 ? 1 : place.distance() == 1 ? .72f : .55f;
        float opacity = place.distance() == 0 ? 1 : place.distance() == 1 ? .88f : .66f;
        return tile(band, part, Artwork.logo(context, station.dialLogo()), share, opacity, size);
    }

    private static Bitmap tile(Bitmap backdrop, Rect part, Bitmap logo, float share, float opacity, int size) {
        Bitmap image = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(image);
        canvas.drawBitmap(backdrop, part, new RectF(0, 0, size, size), new Paint(Paint.FILTER_BITMAP_FLAG));
        CarDialRenderer.drawTile(canvas, logo, size, share, opacity);
        return image;
    }

    private static synchronized Typeface pixelFont(Context context) {
        if (pixelFont == null) {
            pixelFont = Typeface.createFromAsset(context.getAssets(), "font/DotGothic16-Regular.ttf");
        }
        return pixelFont;
    }
}
