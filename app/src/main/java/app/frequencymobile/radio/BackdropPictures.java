package app.frequencymobile.radio;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/**
 * Pictures the listener chose as background, for single stations or for all of them. Small, slightly blurred
 * copies stay in the app's own storage, outside the backup so that they never crowd out the settings.
 * Everything except reading and writing happens on the main thread.
 */
final class BackdropPictures {
    static final int LIMIT = 8;
    /** Stands for every station without pictures of its own. */
    static final String ALL = "_all";
    private static final int LONG_SIDE = 960, BLUR = 3, KEPT_SETS = 3;
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    /** Names of the saved sets. */
    private static final Set<String> saved = new HashSet<>();
    /** Sets in memory, the one used last at the end. */
    private static final LinkedHashMap<String, List<Bitmap>> sets = new LinkedHashMap<>(8, .75f, true);
    private static final Set<String> loading = new HashSet<>();
    private static boolean started;
    private static Runnable changed;

    private BackdropPictures() {}

    /** @param listener told when other pictures are ready, or null */
    static void onChange(Runnable listener) { changed = listener; }

    static String key(Catalog.Station station) { return station == null ? ALL : station.id.replace('/', '_'); }

    static boolean has(String key) { return saved.contains(key); }

    /** Finds the saved sets once per process. */
    static void start(Context context) {
        if (started) return;
        started = true;
        File folder = folder(context), before = new File(context.getFilesDir(), "backdrops");
        WORKER.execute(() -> {
            if (before.isDirectory()) {
                folder.mkdirs();
                if (!before.renameTo(new File(folder, ALL))) clear(before);
            }
            String[] names = folder.list();
            MAIN.post(() -> {
                if (names != null) saved.addAll(Arrays.asList(names));
                notifyChange();
            });
        });
    }

    /**
     * @return the pictures for a station, an empty list if the drawn scenes belong there, or null while
     *     they are being read
     */
    static List<Bitmap> of(Context context, Catalog.Station station) {
        String key = key(station);
        if (!saved.contains(key)) key = ALL;
        if (!saved.contains(key)) return Collections.emptyList();
        List<Bitmap> pictures = sets.get(key);
        if (pictures == null) read(context, key);
        return pictures;
    }

    private static void read(Context context, String key) {
        if (!loading.add(key)) return;
        File folder = new File(folder(context), key);
        WORKER.execute(() -> {
            List<Bitmap> pictures = new ArrayList<>();
            File[] files = folder.listFiles();
            if (files != null) {
                Arrays.sort(files);
                for (File file : files) {
                    Bitmap picture = BitmapFactory.decodeFile(file.getPath());
                    if (picture != null) pictures.add(picture);
                }
            }
            MAIN.post(() -> {
                // Chosen anew or removed in the meantime.
                if (!loading.remove(key)) return;
                if (pictures.isEmpty()) saved.remove(key);
                else keep(key, pictures);
                notifyChange();
            });
        });
    }

    private static void keep(String key, List<Bitmap> pictures) {
        sets.put(key, pictures);
        Iterator<String> oldest = sets.keySet().iterator();
        while (sets.size() > KEPT_SETS && oldest.hasNext()) {
            oldest.next();
            oldest.remove();
        }
    }

    private static void notifyChange() { if (changed != null) changed.run(); }

    /** Replaces a set. Reports how many pictures could be read; with none, the previous ones stay. */
    static void replace(Context context, String key, List<Uri> chosen, Consumer<Integer> done) {
        Context app = context.getApplicationContext();
        File folder = new File(folder(app), key);
        WORKER.execute(() -> {
            List<Bitmap> pictures = new ArrayList<>();
            for (Uri uri : chosen.subList(0, Math.min(LIMIT, chosen.size()))) {
                try {
                    pictures.add(blurred(decode(app, uri)));
                } catch (IOException | RuntimeException | OutOfMemoryError unreadable) {
                    // The others are still worth showing.
                }
            }
            if (!pictures.isEmpty()) {
                clear(folder);
                folder.mkdirs();
                for (int i = 0; i < pictures.size(); i++) {
                    try (FileOutputStream out = new FileOutputStream(new File(folder, i + ".jpg"))) {
                        pictures.get(i).compress(Bitmap.CompressFormat.JPEG, 88, out);
                    } catch (IOException full) {
                        // Shown until the app closes, but not kept.
                    }
                }
            }
            MAIN.post(() -> {
                if (!pictures.isEmpty()) {
                    loading.remove(key);
                    saved.add(key);
                    keep(key, pictures);
                    notifyChange();
                }
                done.accept(pictures.size());
            });
        });
    }

    static void remove(Context context, String key) {
        File folder = new File(folder(context), key);
        loading.remove(key);
        saved.remove(key);
        sets.remove(key);
        WORKER.execute(() -> clear(folder));
        notifyChange();
    }

    private static File folder(Context context) { return new File(context.getNoBackupFilesDir(), "backdrops"); }

    private static void clear(File folder) {
        File[] files = folder.listFiles();
        if (files != null) for (File file : files) file.delete();
        folder.delete();
    }

    private static Bitmap decode(Context context, Uri uri) throws IOException {
        if (Build.VERSION.SDK_INT >= 28) {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.getContentResolver(), uri), (decoder, info, source) -> {
                decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                int longSide = Math.max(info.getSize().getWidth(), info.getSize().getHeight());
                if (longSide > LONG_SIDE) {
                    decoder.setTargetSize(Math.max(1, info.getSize().getWidth() * LONG_SIDE / longSide),
                            Math.max(1, info.getSize().getHeight() * LONG_SIDE / longSide));
                }
            });
        }
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            BitmapFactory.decodeStream(in, null, options);
        }
        options.inSampleSize = Math.max(1, Integer.highestOneBit(Math.max(1, Math.max(options.outWidth, options.outHeight) / LONG_SIDE)));
        options.inJustDecodeBounds = false;
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            Bitmap picture = BitmapFactory.decodeStream(in, null, options);
            if (picture == null) throw new IOException("Not a picture");
            return picture;
        }
    }

    private static Bitmap blurred(Bitmap picture) {
        int width = picture.getWidth(), height = picture.getHeight();
        int[] pixels = new int[width * height];
        picture.getPixels(pixels, 0, width, 0, 0, width, height);
        SoftBlur.blur(pixels, width, height, BLUR);
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888);
    }
}
