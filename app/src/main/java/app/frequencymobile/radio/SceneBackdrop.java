package app.frequencymobile.radio;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Sharp pictures of a game that pan slowly and fade into each other: its loading screens and, in between,
 * scenes drawn for this app. It knows nothing about the stations, so turning the dial never moves it.
 */
final class SceneBackdrop extends Drawable {
    private static final long SHOW_MS = 14_000, FADE_MS = 1_600, GAME_FADE_MS = 600;
    private static final String DRAWINGS = "art/scenes";
    private static final ExecutorService LOADER = Executors.newSingleThreadExecutor();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    /** @param front transparent layer of a drawn scene that moves faster than the back, or null */
    private record Picture(Bitmap back, Bitmap front, int direction) {}

    private final Context context;
    private final int shade;
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint dimmer = new Paint();
    private final RectF place = new RectF();
    private final Runnable tick = () -> {
        scheduled = false;
        invalidateSelf();
    };
    private List<String> order = Collections.emptyList();
    private Picture current, previous;
    /** Time each picture has been moving. The clock stops while the backdrop is hidden or still. */
    private long clock, drawnAt, currentSince, previousSince, fadeStarted, fadeMs;
    private int index;
    private volatile int request;
    private boolean moving, scheduled, loading;

    /** @param shade colour laid over the pictures, or 0 */
    SceneBackdrop(Context context, int shade) {
        this.context = context.getApplicationContext();
        this.shade = shade;
    }

    void setMoving(boolean value) {
        if (moving == value) return;
        moving = value;
        invalidateSelf();
    }

    /** Keeps the last picture on show until the first one of the new game is ready. */
    void show(List<Catalog.Game> games) {
        int serial = ++request;
        loading = true;
        LOADER.execute(() -> {
            List<String> screens = new ArrayList<>(), drawings = new ArrayList<>();
            for (Catalog.Game game : games) {
                for (String name : names("art/games/" + game.id)) {
                    if (Character.isDigit(name.charAt(0))) screens.add("art/games/" + game.id + "/" + name);
                }
                for (String name : names(DRAWINGS)) {
                    if (name.startsWith(game.id + "-") && name.endsWith("-back.webp")) drawings.add(DRAWINGS + "/" + name);
                }
            }
            List<String> mixed = SceneOrder.mix(screens, drawings, new Random());
            MAIN.post(() -> {
                if (serial != request) return;
                order = mixed;
                index = 0;
                load(GAME_FADE_MS);
            });
        });
    }

    private String[] names(String folder) {
        try {
            String[] names = context.getAssets().list(folder);
            return names == null ? new String[0] : names;
        } catch (IOException error) {
            return new String[0];
        }
    }

    private void load(long fade) {
        if (order.isEmpty()) return;
        int serial = ++request;
        loading = true;
        String path = order.get(index % order.size());
        int direction = index++ % 4 < 2 ? 1 : -1;
        LOADER.execute(() -> {
            if (serial != request) return;
            Bitmap back = decode(path);
            Bitmap front = path.startsWith(DRAWINGS) ? decode(path.replace("-back.", "-front.")) : null;
            MAIN.post(() -> {
                if (serial != request) return;
                loading = false;
                if (back == null) return;
                previous = current;
                previousSince = currentSince;
                current = new Picture(back, front, direction);
                currentSince = clock;
                fadeStarted = SystemClock.uptimeMillis();
                fadeMs = previous == null ? 0 : fade;
                invalidateSelf();
            });
        });
    }

    private Bitmap decode(String path) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        // Small screens do not need the full size, and usually have little memory as well.
        if (path.startsWith(DRAWINGS) && context.getResources().getDisplayMetrics().widthPixels <= 720) options.inSampleSize = 2;
        try (InputStream input = context.getAssets().open(path)) {
            Bitmap image = BitmapFactory.decodeStream(input, null, options);
            if (image != null) image.prepareToDraw();
            return image;
        } catch (IOException error) {
            return null;
        }
    }

    @Override protected void onBoundsChange(Rect bounds) {
        // Keeps logos and white text readable on bright pictures.
        dimmer.setShader(new LinearGradient(0, bounds.top, 0, bounds.bottom,
                new int[]{0x8c08060c, 0x4008060c, 0x5908060c, 0xb808060c}, new float[]{0, .3f, .55f, 1}, Shader.TileMode.CLAMP));
    }

    @Override public void draw(Canvas canvas) {
        Rect bounds = getBounds();
        if (current == null || bounds.isEmpty()) {
            canvas.drawColor(0xff161313);
            return;
        }
        long now = SystemClock.uptimeMillis();
        boolean animated = ValueAnimator.areAnimatorsEnabled(), flowing = moving && animated;
        if (flowing) clock += Math.min(100, Math.max(0, now - drawnAt));
        drawnAt = now;
        float fade = !animated || fadeMs == 0 ? 1 : Math.min(1, (float) (now - fadeStarted) / fadeMs);
        if (fade >= 1) previous = null;
        if (flowing && !loading && order.size() > 1 && clock - currentSince >= SHOW_MS) load(FADE_MS);

        int save = canvas.save();
        canvas.clipRect(bounds);
        canvas.translate(bounds.left, bounds.top);
        if (previous != null) paint(canvas, previous, clock - previousSince, 255);
        paint(canvas, current, clock - currentSince, Math.round(255 * fade * fade * (3 - 2 * fade)));
        canvas.restoreToCount(save);
        canvas.drawRect(bounds, dimmer);
        if (shade != 0) canvas.drawColor(shade);

        if ((flowing || previous != null) && isVisible() && !scheduled) {
            scheduled = true;
            scheduleSelf(tick, now + 16);
        }
    }

    private void paint(Canvas canvas, Picture picture, long age, int alpha) {
        paint.setAlpha(alpha);
        float time = Math.min(1.2f, (float) age / (SHOW_MS + FADE_MS));
        float pan = picture.direction * (2 * time - 1);
        if (picture.front == null) {
            layer(canvas, picture.back, 1.02f + .05f * time, pan, .28f, 0);
        } else {
            layer(canvas, picture.back, 1.09f + .02f * time, pan, .28f, .02f);
            layer(canvas, picture.front, 1.16f + .05f * time, pan, .28f, .045f);
        }
    }

    /**
     * @param crop share of the hidden part of the picture that comes into view on each side
     * @param drift further travel as a share of the width, covered by the zoom
     */
    private void layer(Canvas canvas, Bitmap image, float zoom, float pan, float crop, float drift) {
        float width = getBounds().width(), height = getBounds().height();
        float cover = Math.max(width / image.getWidth(), height / image.getHeight());
        float across = image.getWidth() * cover, down = image.getHeight() * cover;
        float x = width / 2 + pan * ((across - width) * crop + width * drift);
        float y = height / 2 + pan * (down - height) * crop;
        place.set(x - across * zoom / 2, y - down * zoom / 2, x + across * zoom / 2, y + down * zoom / 2);
        canvas.drawBitmap(image, null, place, paint);
    }

    @Override public boolean setVisible(boolean visible, boolean restart) {
        boolean changed = super.setVisible(visible, restart);
        if (changed) {
            unscheduleSelf(tick);
            scheduled = false;
            if (visible) invalidateSelf();
        }
        return changed;
    }

    @Override public void setAlpha(int alpha) {}
    @Override public void setColorFilter(ColorFilter filter) {}
    @Override public int getOpacity() { return PixelFormat.OPAQUE; }
}
