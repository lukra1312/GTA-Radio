package app.frequencymobile.radio;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.database.Cursor;
import android.graphics.Bitmap;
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
    private static final String STYLE = "3";
    private record Tile(Catalog.Station station, Catalog.Game game, String kind) {}

    static Uri gameUri(Context context, Catalog.Game game) {
        return uri(context).appendPath("games").appendPath(game.id)
                .appendQueryParameter("v", STYLE).build();
    }

    static Uri stationUri(Context context, Catalog.Station station) {
        return uri(context).appendPath("stations").appendPath(station.id).build();
    }

    /** The station's logo in the style of its game. */
    static Uri tileUri(Context context, Catalog.Station station) {
        return uri(context).appendPath("tiles").appendPath(station.id)
                .appendQueryParameter("v", STYLE).build();
    }

    static Uri carouselUri(Context context, Catalog.Station station, CarCarousel.Place place) {
        return uri(context).appendPath(place.path()).appendPath(station.id)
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
        String kind = parts.get(0);
        if ("games".equals(kind)) {
            for (Catalog.Game game : catalog.games) {
                if (game.id.equals(parts.get(1))) return new Tile(null, game, kind);
            }
            return null;
        }
        boolean known = "stations".equals(kind) || "tiles".equals(kind) || "dial".equals(kind)
                || "favourites".equals(kind) || CarCarousel.Place.parse(kind) != null;
        Catalog.Station station = known ? catalog.station(parts.get(1)) : null;
        return station == null ? null : new Tile(station, station.game, kind);
    }

    private Bitmap paint(Tile tile) {
        Context context = getContext();
        CarCarousel.Place place = CarCarousel.Place.parse(tile.kind());
        if (place != null) return CarDial.carouselTile(context, tile.station(), place, TILE_SIZE);
        return switch (tile.kind()) {
            case "games" -> CarDial.gameTile(context, tile.game(), TILE_SIZE);
            case "dial" -> CarDial.artwork(context, tile.station(), false, DIAL_SIZE);
            case "favourites" -> CarDial.artwork(context, tile.station(), true, DIAL_SIZE);
            default -> CarDial.tile(context, tile.station(), TILE_SIZE);
        };
    }

    private void writeTile(ParcelFileDescriptor descriptor, Tile tile) {
        // Media hosts can stretch rectangular source images to a square, so all of these are square.
        try (var output = new ParcelFileDescriptor.AutoCloseOutputStream(descriptor)) {
            Bitmap image = paint(tile);
            image.compress(Bitmap.CompressFormat.JPEG, 92, output);
            image.recycle();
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
