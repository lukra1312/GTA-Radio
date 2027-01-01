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
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

/** Pictures the listener chose as background. Small, slightly blurred copies stay in the app's own storage. */
final class BackdropPictures {
    static final int LIMIT = 8;
    private static final int LONG_SIDE = 960, BLUR = 3;
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static volatile List<Bitmap> current = Collections.emptyList();
    private static boolean loaded;

    private BackdropPictures() {}

    static List<Bitmap> current() { return current; }

    /** Reads the saved pictures once per process. */
    static void load(Context context, Runnable done) {
        if (loaded) return;
        loaded = true;
        File folder = folder(context);
        WORKER.execute(() -> {
            List<Bitmap> pictures = read(folder);
            if (pictures.isEmpty()) return;
            current = pictures;
            MAIN.post(done);
        });
    }

    /** Replaces the pictures. Reports how many could be read; with none, the previous ones stay. */
    static void replace(Context context, List<Uri> chosen, Consumer<Integer> done) {
        Context app = context.getApplicationContext();
        File folder = folder(app);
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
                current = pictures;
            }
            MAIN.post(() -> done.accept(pictures.size()));
        });
    }

    static void remove(Context context, Runnable done) {
        File folder = folder(context);
        WORKER.execute(() -> {
            clear(folder);
            current = Collections.emptyList();
            MAIN.post(done);
        });
    }

    private static File folder(Context context) { return new File(context.getFilesDir(), "backdrops"); }

    private static List<Bitmap> read(File folder) {
        File[] files = folder.listFiles();
        List<Bitmap> pictures = new ArrayList<>();
        if (files == null) return pictures;
        Arrays.sort(files);
        for (File file : files) {
            Bitmap picture = BitmapFactory.decodeFile(file.getPath());
            if (picture != null) pictures.add(picture);
        }
        return pictures;
    }

    private static void clear(File folder) {
        File[] files = folder.listFiles();
        if (files != null) for (File file : files) file.delete();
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
        blur(pixels, width, height, BLUR);
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888);
    }

    /** Two box blurs in each direction, which come close to a soft lens. The result is opaque. */
    static void blur(int[] pixels, int width, int height, int radius) {
        int[] line = new int[Math.max(width, height)];
        for (int pass = 0; pass < 2; pass++) {
            for (int y = 0; y < height; y++) blurLine(pixels, y * width, 1, width, radius, line);
            for (int x = 0; x < width; x++) blurLine(pixels, x, width, height, radius, line);
        }
    }

    private static void blurLine(int[] pixels, int start, int step, int length, int radius, int[] line) {
        int red = 0, green = 0, blue = 0, count = radius * 2 + 1;
        for (int i = 0; i < length; i++) line[i] = pixels[start + i * step];
        for (int i = -radius; i <= radius; i++) {
            int colour = line[Math.max(0, Math.min(length - 1, i))];
            red += colour >> 16 & 255;
            green += colour >> 8 & 255;
            blue += colour & 255;
        }
        for (int i = 0; i < length; i++) {
            pixels[start + i * step] = 0xff000000 | red / count << 16 | green / count << 8 | blue / count;
            int in = line[Math.min(length - 1, i + radius + 1)], out = line[Math.max(0, i - radius)];
            red += (in >> 16 & 255) - (out >> 16 & 255);
            green += (in >> 8 & 255) - (out >> 8 & 255);
            blue += (in & 255) - (out & 255);
        }
    }
}
