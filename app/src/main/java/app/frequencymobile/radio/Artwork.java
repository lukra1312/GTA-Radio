package app.frequencymobile.radio;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.LruCache;
import android.view.View;
import android.widget.ImageView;
import java.io.IOException;
import java.io.InputStream;
import java.util.Random;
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

    static final class Slideshow extends View {
        private static final long SLIDE_MS = 18000;
        private static final long FADE_MS = 2300;
        private static final long TITLE_MS = 950;
        private static final ExecutorService DECODER = Executors.newSingleThreadExecutor();

        private record Slide(Bitmap image, Bitmap blur, int direction) {}

        private final Catalog.Game game;
        private final Bitmap logo;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final RectF bounds = new RectF();
        private View glass;
        private int index;
        private int request;
        private Slide current;
        private Slide previous;
        private long shownAt;
        private long previousShownAt;
        private long revealAt;
        private boolean loading;

        Slideshow(Context context, Catalog.Game game, boolean showGameTitle) {
            super(context);
            this.game = game;
            this.logo = showGameTitle ? Artwork.logo(context, game.art("logo")) : null;
            index = new Random().nextInt(game.artwork.size());
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (current == null && !loading) requestSlide();
        }

        @Override protected void onDetachedFromWindow() {
            request++;
            loading = false;
            previous = null;
            super.onDetachedFromWindow();
        }

        private void requestSlide() {
            int serial = ++request;
            loading = true;
            String entry = game.artwork.get(index);
            int direction = current == null ? 1 : -current.direction();
            Context context = getContext().getApplicationContext();
            DECODER.execute(() -> {
                Bitmap image = bitmap(context, game.art(entry));
                Bitmap blur = bitmap(context, game.art(entry + "-glow"));
                post(() -> {
                    if (serial != request || !isAttachedToWindow()) return;
                    loading = false;
                    long now = SystemClock.uptimeMillis();
                    if (current == null) revealAt = now + TITLE_MS;
                    previous = current;
                    previousShownAt = shownAt;
                    current = new Slide(image, blur, direction);
                    shownAt = Math.max(now, revealAt);
                    invalidate();
                });
            });
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            long now = SystemClock.uptimeMillis();
            boolean motion = ValueAnimator.areAnimatorsEnabled();
            if (current == null || (motion && now < revealAt)) {
                drawTitle(canvas);
                if (glass != null) glass.invalidate();
                if (current != null) postInvalidateDelayed(revealAt - now);
                return;
            }
            long age = now - shownAt;
            if (motion && age >= SLIDE_MS && !loading && game.artwork.size() > 1) {
                index = (index + 1) % game.artwork.size();
                requestSlide();
            }
            drawScene(canvas, now, motion, false);
            if (age >= FADE_MS) previous = null;
            if (glass != null) glass.invalidate();

            if (motion && isShown() && getWindowVisibility() == VISIBLE) {
                postInvalidateDelayed(33);
            }
        }

        View glassBackdrop() {
            glass = new View(getContext()) {
                private final int[] sceneOrigin = new int[2];
                private final int[] glassOrigin = new int[2];

                @Override protected void onDraw(Canvas canvas) {
                    boolean motion = ValueAnimator.areAnimatorsEnabled();
                    long now = SystemClock.uptimeMillis();
                    if (current == null || (motion && now < revealAt)) return;
                    Slideshow.this.getLocationInWindow(sceneOrigin);
                    getLocationInWindow(glassOrigin);
                    int save = canvas.save();
                    canvas.translate(sceneOrigin[0] - glassOrigin[0], sceneOrigin[1] - glassOrigin[1]);
                    drawScene(canvas, now, motion, true);
                    canvas.restoreToCount(save);
                }
            };
            glass.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            return glass;
        }

        private void drawScene(Canvas canvas, long now, boolean motion, boolean frosted) {
            long age = now - shownAt;
            float fade = motion ? ease(progress(age, previous == null ? 650 : FADE_MS)) : 1;
            if (fade < 1) {
                if (previous != null) drawSlide(canvas, previous, now - previousShownAt, 255, motion, frosted);
                else if (!frosted) drawTitle(canvas);
            }
            drawSlide(canvas, current, age, Math.round(fade * 255), motion, frosted);
        }

        @Override public void onWindowVisibilityChanged(int visibility) {
            super.onWindowVisibilityChanged(visibility);
            if (visibility == VISIBLE) invalidate();
        }

        private void drawTitle(Canvas canvas) {
            if (logo == null) return;
            float w = getWidth(), h = getHeight();
            float scale = Math.min(w * .53f / logo.getWidth(), h * .55f / logo.getHeight());
            drawImage(canvas, logo, logo.getWidth() * scale, logo.getHeight() * scale, w / 2, h / 2, 255);
        }

        private void drawSlide(Canvas canvas, Slide slide, long age, int alpha, boolean motion,
                               boolean frosted) {
            Bitmap image = slide.image();
            if (image == null) {
                if (!frosted && alpha == 255) drawTitle(canvas);
                return;
            }
            float w = getWidth(), h = getHeight();
            float base = Math.max(w / image.getWidth(), h / image.getHeight());
            float time = motion ? progress(age, SLIDE_MS + FADE_MS) : 0;
            float phase = motion ? slide.direction() * (2 * ease(time) - 1) : 0;
            // Pan along the cropped axis while staying within the image at every position.
            float x = w / 2 + phase * Math.min(w * .95f, Math.max(0, image.getWidth() * base - w) * .40f);
            float y = h / 2 + phase * Math.min(h * .95f, Math.max(0, image.getHeight() * base - h) * .40f);
            float scale = base * (1 + .045f * time);
            Bitmap layer = frosted && slide.blur() != null ? slide.blur() : image;
            drawImage(canvas, layer, image.getWidth() * scale, image.getHeight() * scale, x, y, alpha);
        }

        private void drawImage(Canvas canvas, Bitmap image, float width, float height, float x, float y, int alpha) {
            float halfWidth = width / 2, halfHeight = height / 2;
            bounds.set(x - halfWidth, y - halfHeight, x + halfWidth, y + halfHeight);
            paint.setAlpha(alpha);
            canvas.drawBitmap(image, null, bounds, paint);
        }

        private static float progress(long age, long duration) {
            return Math.max(0f, Math.min(1f, (float) age / duration));
        }

        private static float ease(float progress) {
            return progress * progress * (3 - 2 * progress);
        }
    }

    static final class TuningGrain extends View {
        private static final int WIDTH = 96;
        private static final int HEIGHT = 40;
        private final Bitmap grain = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888);
        private final int[] pixels = new int[WIDTH * HEIGHT];
        private final RectF bounds = new RectF();
        private final Paint paint = new Paint();
        private final Random random = new Random();
        private long started;
        private int duration;

        TuningGrain(Context context) {
            super(context);
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        void flash(int durationMillis) {
            if (!ValueAnimator.areAnimatorsEnabled()) return;
            duration = durationMillis;
            started = SystemClock.uptimeMillis();
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            long elapsed = SystemClock.uptimeMillis() - started;
            if (started == 0 || elapsed >= duration) return;
            for (int i = 0; i < pixels.length; i++) {
                int gray = random.nextInt(256);
                pixels[i] = Color.rgb(gray, gray, gray);
            }
            grain.setPixels(pixels, 0, WIDTH, 0, 0, WIDTH, HEIGHT);
            paint.setAlpha(55 - (int) (55 * elapsed / duration));
            bounds.set(0, 0, getWidth(), getHeight());
            canvas.drawBitmap(grain, null, bounds, paint);
            postInvalidateDelayed(46);
        }
    }
}
