package app.frequencymobile.radio;

import android.animation.ValueAnimator;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;

/**
 * Blurred game backdrop that flows slowly and fades over to the next one. It knows nothing about the
 * stations, so turning the dial never moves it. It stops while it is hidden.
 */
final class LivingBackdrop extends Drawable {
    /** The motion is slow enough for half the usual frame rate, which spares the battery. */
    private static final long FRAME_MS = 33;
    private static final float FADE_MS = 700;

    private final int shade;
    private final Paint picture = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint light = new Paint();
    private final Matrix place = new Matrix();
    private final float[] grid = BackdropMotion.grid();
    private final Runnable tick = () -> {
        scheduled = false;
        invalidateSelf();
    };
    private Bitmap current, previous;
    private RadialGradient glow;
    private long changedAt, drawnAt, clock;
    private int ticket;
    private boolean moving, scheduled;

    /** @param shade colour laid over the picture, or 0 */
    LivingBackdrop(int shade) { this.shade = shade; }

    void setMoving(boolean value) {
        if (moving == value) return;
        moving = value;
        invalidateSelf();
    }

    /** @return a number for {@link #show}, which ignores pictures that arrive after a newer request */
    int expect() { return ++ticket; }

    void show(int ticket, Bitmap image, int colour) {
        if (ticket != this.ticket || image == current) return;
        previous = current;
        current = image;
        changedAt = SystemClock.uptimeMillis();
        int soft = colour & 0xffffff;
        glow = new RadialGradient(0, 0, 1, new int[]{0x4a000000 | soft, 0x1c000000 | soft, soft},
                new float[]{0, .5f, 1}, Shader.TileMode.CLAMP);
        light.setShader(glow);
        invalidateSelf();
    }

    @Override public void draw(Canvas canvas) {
        Rect bounds = getBounds();
        if (current == null || bounds.isEmpty()) {
            canvas.drawColor(0xff161313);
            return;
        }
        long now = SystemClock.uptimeMillis();
        boolean animated = ValueAnimator.areAnimatorsEnabled();
        boolean flowing = moving && animated;
        // Continue where the motion stopped instead of jumping ahead.
        if (flowing) clock += Math.min(100, Math.max(0, now - drawnAt));
        drawnAt = now;
        float fade = !animated || previous == null ? 1 : Math.min(1, (now - changedAt) / FADE_MS);
        if (fade >= 1) previous = null;

        float width = bounds.width(), height = bounds.height(), seconds = clock / 1000f;
        BackdropMotion.bend(grid, seconds, width, height);
        int save = canvas.save();
        canvas.clipRect(bounds);
        canvas.translate(bounds.left, bounds.top);
        if (previous != null) paint(canvas, previous, 255);
        paint(canvas, current, Math.round(255 * fade));
        float radius = Math.max(width, height) * .5f;
        place.setScale(radius, radius);
        place.postTranslate(width * (.5f + .4f * (float) Math.sin(seconds * .29f)),
                height * (.42f + .3f * (float) Math.cos(seconds * .23f)));
        glow.setLocalMatrix(place);
        canvas.drawRect(0, 0, width, height, light);
        if (shade != 0) canvas.drawColor(shade);
        canvas.restoreToCount(save);

        if ((flowing || previous != null) && isVisible() && !scheduled) {
            scheduled = true;
            scheduleSelf(tick, now + (previous != null ? 16 : FRAME_MS));
        }
    }

    private void paint(Canvas canvas, Bitmap image, int alpha) {
        picture.setAlpha(alpha);
        canvas.drawBitmapMesh(image, BackdropMotion.COLUMNS, BackdropMotion.ROWS, grid, 0, null, 0, picture);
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
