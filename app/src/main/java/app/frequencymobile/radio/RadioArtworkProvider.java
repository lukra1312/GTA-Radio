package app.frequencymobile.radio;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.util.Log;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.List;
import java.util.Set;

/** Serves bundled radio artwork to media hosts. */
public final class RadioArtworkProvider extends ContentProvider {
    private static final int TILE_SIZE = 384;
    private static final int DIAL_SIZE = 640;
    /** Raise when the drawing changes, so that cars fetch the new artwork. */
    private static final String STYLE = "2";
    private record Tile(String asset, int background, Catalog.Station dial, String kind) {}

    static Uri gameUri(Context context, Catalog.Game game) {
        return uri(context).appendPath("games").appendPath(game.id).build();
    }

    static Uri stationUri(Context context, Catalog.Station station) {
        return uri(context).appendPath("stations").appendPath(station.id).build();
    }

    /** The station's logo in the style of its game. */
    static Uri tileUri(Context context, Catalog.Station station) {
        return uri(context).appendPath("tiles").appendPath(station.id)
                .appendQueryParameter("v", STYLE).build();
    }

    /** @param distance steps from the playing station in the car carousel */
    static Uri carouselUri(Context context, Catalog.Station station, int distance) {
        return uri(context).appendPath("carousel" + Math.min(2, distance)).appendPath(station.id)
                .appendQueryParameter("v", STYLE).build();
    }

    /** The station in the middle of its game's dial, with its neighbours beside it. */
    static Uri dialUri(Context context, Catalog.Station station) {
        return uri(context).appendPath("dial").appendPath(station.id)
                .appendQueryParameter("v", STYLE).build();
    }

    /** The same among the favourites. The address changes with them, because hosts keep artwork by address. */
    static Uri favouritesDialUri(Context context, Catalog.Station station, Set<String> favourites) {
        return uri(context).appendPath("favourites").appendPath(station.id)
                .appendQueryParameter("v", STYLE + "-" + favourites.hashCode()).build();
    }

    private static Uri.Builder uri(Context context) {
        return new Uri.Builder().scheme("content").authority(context.getPackageName() + ".artwork");
    }

    @Override public boolean onCreate() { return true; }

    @Override public AssetFileDescriptor openAssetFile(Uri uri, String mode) throws FileNotFoundException {
        Tile tile = tile(uri);
        if (!"r".equals(mode) || tile == null) throw new FileNotFoundException(uri.toString());
        ParcelFileDescriptor pipe = openPipeHelper(uri, "image/jpeg", Bundle.EMPTY, tile,
                (descriptor, imageUri, type, options, art) -> writeTile(descriptor, art));
        return new AssetFileDescriptor(pipe, 0, AssetFileDescriptor.UNKNOWN_LENGTH);
    }

    @Override public String getType(Uri uri) {
        return tile(uri) == null ? null : "image/jpeg";
    }

    private Tile tile(Uri uri) {
        List<String> parts = uri.getPathSegments();
        if (parts.size() != 2) return null;
        Catalog catalog = Catalog.get(getContext());
        if ("stations".equals(parts.get(0))) {
            Catalog.Station station = catalog.station(parts.get(1));
            return station == null ? null : new Tile(station.logo(), station.darkLogo ? 0xffc5cddb : 0xff1b2434, null, null);
        }
        String kind = parts.get(0);
        if (kind.startsWith("carousel") || "tiles".equals(kind) || "dial".equals(kind) || "favourites".equals(kind)) {
            Catalog.Station station = catalog.station(parts.get(1));
            return station == null ? null : new Tile(station.logo(), 0, station, kind);
        }
        if ("games".equals(parts.get(0))) {
            for (Catalog.Game game : catalog.games) {
                if (game.id.equals(parts.get(1))) return new Tile(game.art("badge"), 0xff1b2434, null, null);
            }
        }
        return null;
    }

    private void writeTile(ParcelFileDescriptor descriptor, Tile tile) {
        // Media hosts can stretch rectangular source images to a square. Letterbox them here.
        try (var output = new ParcelFileDescriptor.AutoCloseOutputStream(descriptor)) {
            if (tile.dial() != null) {
                Bitmap image = tile.kind().startsWith("carousel") ? CarDial.carouselTile(getContext(), tile.dial(),
                        tile.kind().endsWith("0") ? 0 : tile.kind().endsWith("1") ? 1 : 2, TILE_SIZE)
                        : "tiles".equals(tile.kind()) ? CarDial.tile(getContext(), tile.dial(), TILE_SIZE)
                        : CarDial.artwork(getContext(), tile.dial(), "favourites".equals(tile.kind()), DIAL_SIZE);
                image.compress(Bitmap.CompressFormat.JPEG, 92, output);
                image.recycle();
                return;
            }
            Bitmap logo = Artwork.logo(getContext(), tile.asset());
            if (logo == null) return;
            Bitmap image = Bitmap.createBitmap(TILE_SIZE, TILE_SIZE, Bitmap.Config.ARGB_8888);
            try {
                Canvas canvas = new Canvas(image);
                canvas.drawColor(tile.background());
                float scale = TILE_SIZE * .82f / Math.max(logo.getWidth(), logo.getHeight());
                float width = logo.getWidth() * scale, height = logo.getHeight() * scale;
                float x = (TILE_SIZE - width) / 2, y = (TILE_SIZE - height) / 2;
                canvas.drawBitmap(logo, null, new RectF(x, y, x + width, y + height),
                        new Paint(Paint.FILTER_BITMAP_FLAG));
                image.compress(Bitmap.CompressFormat.JPEG, 94, output);
            } finally {
                image.recycle();
            }
        } catch (IOException error) {
            Log.d("RadioArtwork", "Artwork stream ended", error);
        }
    }

    @Override public Cursor query(Uri uri, String[] projection, String selection,
            String[] selectionArgs, String sortOrder) { return null; }
    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String selection, String[] selectionArgs) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String selection,
            String[] selectionArgs) { throw new UnsupportedOperationException(); }
}
