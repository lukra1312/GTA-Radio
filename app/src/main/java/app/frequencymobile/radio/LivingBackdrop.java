package app.frequencymobile.radio;

import android.animation.ValueAnimator;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import java.util.Collections;
import java.util.List;

/**
 * Shows the two scenes of a game in turns and fades over to the next game. It knows nothing about the
 * stations, so turning the dial never moves it. It stops while it is hidden. Pictures the listener chose
 * take the place of the scenes and can differ between stations.
 */
final class LivingBackdrop extends Drawable {
    /** The motion is slow enough for half the usual frame rate, which spares the battery. */
    private static final long FRAME_MS = 33;
    private static final float FADE_MS = 700;

    /** Time for one picture, including the change to the next. */
    private static final float PICTURE_SECONDS = 14, PICTURE_FADE = 1.6f;

    private final int shade;
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final RectF place = new RectF();
    private final SceneArt[] scenes = new SceneArt[2];
    private final Runnable tick = () -> {
        scheduled = false;
        invalidateSelf();
    };
    private CarDialTheme theme;
    /** Last scene of the game before, while it fades out. */
    private SceneArt previous;
    private float previousSeconds;
    /** Empty while the scenes are on show. */
    private List<Bitmap> pictures = Collections.emptyList(), previousPictures;
    private long changedAt, picturesAt, drawnAt, clock, pictureClock, previousPictureClock;
    private boolean moving, scheduled;

    /** @param shade colour laid over the scene, or 0 */
    LivingBackdrop(int shade) { this.shade = shade; }

    void setMoving(boolean value) {
        if (moving == value) return;
        moving = value;
        invalidateSelf();
    }

    void show(CarDialTheme next) {
        if (next == theme) return;
        float seconds = clock / 1000f;
        previous = theme == null ? null : scenes[(int) SceneBook.turn(seconds)];
        previousSeconds = seconds;
        theme = next;
        scenes[0] = scenes[1] = null;
        clock = 0;
        changedAt = SystemClock.uptimeMillis();
        invalidateSelf();
    }

    /** @param next pictures to show instead of the scenes, or an empty list */
    void setPictures(List<Bitmap> next) {
        if (next == pictures || next.isEmpty() && pictures.isEmpty()) return;
        // Nothing has been on show yet that could fade out.
        previousPictures = drawnAt == 0 ? null : pictures;
        previousPictureClock = pictureClock;
        pictures = next;
        pictureClock = 0;
        picturesAt = SystemClock.uptimeMillis();
        invalidateSelf();
    }

    @Override public void draw(Canvas canvas) {
        Rect bounds = getBounds();
        if (theme == null || bounds.isEmpty()) {
            canvas.drawColor(0xff161313);
            return;
        }
        long now = SystemClock.uptimeMillis();
        boolean animated = ValueAnimator.areAnimatorsEnabled();
        boolean running = moving && animated;
        // Continue where the motion stopped instead of jumping ahead.
        long passed = running ? Math.min(100, Math.max(0, now - drawnAt)) : 0;
        clock += passed;
        drawnAt = now;
        if (!pictures.isEmpty()) pictureClock += passed;
        float change = !animated || previousPictures == null ? 1 : Math.min(1, (now - picturesAt) / FADE_MS);
        if (change >= 1) {
            previousPictures = null;
            drawContent(canvas, bounds, pictures, pictureClock, now, animated);
        } else {
            drawContent(canvas, bounds, previousPictures, previousPictureClock, now, animated);
            int layer = canvas.saveLayerAlpha(bounds.left, bounds.top, bounds.right, bounds.bottom, Math.round(255 * change));
            drawContent(canvas, bounds, pictures, pictureClock, now, animated);
            canvas.restoreToCount(layer);
        }
        boolean fading = previous != null || previousPictures != null;
        if (running || fading) proceed(now + (fading ? 16 : FRAME_MS));
    }

    private void drawContent(Canvas canvas, Rect bounds, List<Bitmap> shown, long time, long now, boolean animated) {
        if (shown.isEmpty()) {
            drawScenes(canvas, bounds, now, animated);
        } else {
            previous = null;
            drawPictures(canvas, bounds, shown, time);
        }
    }

    private void drawScenes(Canvas canvas, Rect bounds, long now, boolean animated) {
        float fade = !animated || previous == null ? 1 : Math.min(1, (now - changedAt) / FADE_MS);
        if (fade >= 1) previous = null;
        float seconds = clock / 1000f, turn = SceneBook.turn(seconds);
        int shown = (int) turn;
        int save = canvas.save();
        canvas.clipRect(bounds);
        canvas.translate(bounds.left, bounds.top);
        if (previous != null) previous.draw(canvas, previousSeconds);
        paint(canvas, shown, seconds, fade);
        if (turn > shown) paint(canvas, 1 - shown, seconds, (turn - shown) * fade);
        if (shade != 0) canvas.drawColor(shade);
        canvas.restoreToCount(save);
    }

    private void proceed(long at) {
        if (!isVisible() || scheduled) return;
        scheduled = true;
        scheduleSelf(tick, at);
    }

    private void drawPictures(Canvas canvas, Rect bounds, List<Bitmap> pictures, long time) {
        float turns = time / 1000f / PICTURE_SECONDS;
        int turn = (int) turns;
        float seconds = (turns - turn) * PICTURE_SECONDS, fade = (seconds - PICTURE_SECONDS + PICTURE_FADE) / PICTURE_FADE;
        int save = canvas.save();
        canvas.clipRect(bounds);
        drawPicture(canvas, bounds, pictures, time, turn, seconds, 1);
        if (fade > 0 && pictures.size() > 1) drawPicture(canvas, bounds, pictures, time, turn + 1, seconds - PICTURE_SECONDS, fade);
        // Keeps the white text readable on bright pictures.
        canvas.drawColor(shade != 0 ? shade : 0x4d100a14);
        canvas.restoreToCount(save);
    }

    /** Fills the area and drifts slowly across the part that does not fit. Seconds below 0 belong to the fade before its turn. */
    private void drawPicture(Canvas canvas, Rect bounds, List<Bitmap> pictures, long time, int turn, float seconds, float opacity) {
        Bitmap picture = pictures.get(turn % pictures.size());
        // A single picture drifts back and forth, so that it never jumps.
        double phase = pictures.size() == 1 ? .5 - .5 * Math.cos(time / 1000d * Math.PI / PICTURE_SECONDS)
                : (seconds + PICTURE_FADE) / (PICTURE_SECONDS + PICTURE_FADE);
        float along = (float) (pictures.size() > 1 && turn % 2 == 1 ? 1 - phase : phase);
        float scale = Math.max(bounds.width() / (float) picture.getWidth(), bounds.height() / (float) picture.getHeight())
                * (1.06f + .06f * along);
        float width = picture.getWidth() * scale, height = picture.getHeight() * scale;
        float left = bounds.left - (width - bounds.width()) * (.3f + .4f * along);
        float top = bounds.top - (height - bounds.height()) * .5f;
        place.set(left, top, left + width, top + height);
        paint.setAlpha(Math.round(255 * opacity));
        canvas.drawBitmap(picture, null, place, paint);
    }

    private void paint(Canvas canvas, int index, float seconds, float opacity) {
        int width = getBounds().width(), height = getBounds().height();
        SceneArt scene = scenes[index];
        if (scene == null || scene.width != width || scene.height != height) {
            scene = scenes[index] = new SceneArt(SceneBook.of(theme)[index], theme.ordinal() * 97 + index * 31 + 7, width, height);
        }
        if (opacity >= 1) {
            scene.draw(canvas, seconds);
            return;
        }
        int layer = canvas.saveLayerAlpha(0, 0, width, height, Math.round(255 * opacity));
        scene.draw(canvas, seconds);
        canvas.restoreToCount(layer);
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
