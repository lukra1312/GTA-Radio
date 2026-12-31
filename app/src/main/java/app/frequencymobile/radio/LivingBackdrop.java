package app.frequencymobile.radio;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;

/**
 * Shows the two scenes of a game in turns and fades over to the next game. It knows nothing about the
 * stations, so turning the dial never moves it. It stops while it is hidden.
 */
final class LivingBackdrop extends Drawable {
    /** The motion is slow enough for half the usual frame rate, which spares the battery. */
    private static final long FRAME_MS = 33;
    private static final float FADE_MS = 700;

    private final int shade;
    private final SceneArt[] scenes = new SceneArt[2];
    private final Runnable tick = () -> {
        scheduled = false;
        invalidateSelf();
    };
    private CarDialTheme theme;
    /** Last scene of the game before, while it fades out. */
    private SceneArt previous;
    private float previousSeconds;
    private long changedAt, drawnAt, clock;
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
        if (running) clock += Math.min(100, Math.max(0, now - drawnAt));
        drawnAt = now;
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

        if ((running || previous != null) && isVisible() && !scheduled) {
            scheduled = true;
            scheduleSelf(tick, now + (previous != null ? 16 : FRAME_MS));
        }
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
