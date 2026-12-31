package app.frequencymobile.radio;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.view.View;
import android.widget.ImageView;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

final class Artwork {
    private static final LruCache<String, Bitmap> LOGOS = new LruCache<>(20 * 1024 * 1024) {
        @Override protected int sizeOf(String key, Bitmap value) { return value.getAllocationByteCount(); }
    };

    private static final ExecutorService LOADER = Executors.newFixedThreadPool(2);
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private Artwork() {}

    static Bitmap bitmap(Context context, String path) {
        try (InputStream input = context.getAssets().open(path)) {
            return BitmapFactory.decodeStream(input);
        } catch (IOException error) {
            return null;
        }
    }

    static Bitmap logo(Context context, String path) {
        Bitmap image = LOGOS.get(path);
        if (image == null) {
            image = bitmap(context, path);
            if (image != null) LOGOS.put(path, image);
        }
        return image;
    }

    /** Hands over a logo on the main thread: at once if it is in memory, otherwise after decoding it elsewhere. */
    static void load(Context context, String path, Consumer<Bitmap> ready) {
        Bitmap image = LOGOS.get(path);
        if (image != null) {
            ready.accept(image);
            return;
        }
        Context app = context.getApplicationContext();
        LOADER.execute(() -> {
            Bitmap decoded = logo(app, path);
            if (decoded != null) MAIN.post(() -> ready.accept(decoded));
        });
    }

    static ImageView image(Context context, String path) {
        ImageView view = new ImageView(context);
        view.setScaleType(ImageView.ScaleType.FIT_CENTER);
        load(context, path, view::setImageBitmap);
        view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return view;
    }
}
