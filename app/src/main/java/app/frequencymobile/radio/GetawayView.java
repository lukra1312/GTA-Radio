package app.frequencymobile.radio;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import java.util.Random;

/** Draws the mini game in the colours of a GTA title. The radio keeps playing meanwhile. */
final class GetawayView extends View {
    private static final String BEST = "mini_game_best";
    private static final int[] CARS = {0xffe8e4dc, 0xff3f7fc0, 0xffd0503c, 0xff6a9a52};

    private final Getaway game = new Getaway(new Random());
    private final SharedPreferences preferences;
    private final CarDialTheme theme;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF box = new RectF();
    private LinearGradient haze;
    private long frameAt;
    private float downX, downLane;
    private boolean running, dragged;
    private int best, lives, topInset;

    GetawayView(Context context, SharedPreferences preferences, CarDialTheme theme) {
        super(context);
        this.preferences = preferences;
        this.theme = theme;
        best = preferences.getInt(BEST, 0);
        text.setTextAlign(Paint.Align.CENTER);
        text.setTypeface(Typeface.create("sans-serif-condensed", Typeface.BOLD));
        text.setShadowLayer(8, 0, 2, 0xc0000000);
        setContentDescription(context.getString(R.string.mini_game) + ". " + context.getString(R.string.mini_game_help));
    }

    void setTopInset(int pixels) {
        topInset = pixels;
        invalidate();
    }

    private float laneWidth() { return Math.min(getWidth() * .19f, getHeight() * .13f); }
    private float carLength() { return laneWidth() * 1.45f; }
    private float laneX(float lane) { return getWidth() / 2f + (lane - (Getaway.LANES - 1) / 2f) * laneWidth(); }
    private float rowY(float ahead) { return getHeight() * .78f - ahead * carLength(); }

    @SuppressLint("ClickableViewAccessibility") // Steering needs the position of the finger.
    @Override public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN -> {
                if (!running) {
                    if (game.over()) game.start();
                    running = true;
                    lives = game.lives();
                    frameAt = 0;
                    invalidate();
                }
                downX = event.getX();
                downLane = game.lane();
                dragged = false;
            }
            case MotionEvent.ACTION_MOVE -> {
                float travel = event.getX() - downX;
                if (Math.abs(travel) > laneWidth() * .15f) dragged = true;
                if (dragged) game.steer(downLane + travel / laneWidth() * 1.25f);
            }
            case MotionEvent.ACTION_UP -> {
                // A tap beside the car moves it over by one lane.
                if (!dragged) game.steer(Math.round(game.lane()) + (event.getX() < laneX(game.lane()) ? -1 : 1));
            }
            default -> {}
        }
        return true;
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (!focused) running = false;
        invalidate();
    }

    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        haze = new LinearGradient(0, 0, 0, height * .3f, theme.base, theme.base & 0xffffff, Shader.TileMode.CLAMP);
    }

    @Override protected void onDraw(Canvas canvas) {
        long now = SystemClock.uptimeMillis();
        if (running) {
            float seconds = frameAt == 0 ? 0 : Math.min(.05f, (now - frameAt) / 1000f);
            game.step(seconds);
            if (game.lives() < lives) performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            lives = game.lives();
            if (game.over()) finish();
        }
        frameAt = now;
        drawRoad(canvas);
        for (Getaway.Thing thing : game.things) {
            float x = laneX(thing.lane), y = rowY(thing.ahead);
            if (thing.note) drawNote(canvas, x, y);
            else drawCar(canvas, x, y, thing.police ? 0xfff4f4f8 : CARS[thing.look], thing.police, now);
        }
        // The car blinks while it cannot be hit again.
        if (!game.safe() || now / 110 % 2 == 0) drawCar(canvas, laneX(game.lane()), rowY(0), theme.accent, false, now);
        paint.setColor(0xff000000);
        paint.setShader(haze);
        canvas.drawRect(0, 0, getWidth(), getHeight() * .3f, paint);
        paint.setShader(null);
        drawTexts(canvas);
        if (running) postInvalidateOnAnimation();
    }

    private void finish() {
        running = false;
        if (game.score() <= best) return;
        best = game.score();
        preferences.edit().putInt(BEST, best).apply();
    }

    private void drawRoad(Canvas canvas) {
        float lane = laneWidth(), length = carLength(), half = lane * Getaway.LANES / 2, middle = getWidth() / 2f;
        canvas.drawColor(mix(theme.base, 0xff000000, .15f));
        // The blocks beside the road repeat after four.
        float period = length * 2.6f, offset = game.distance() * length % (period * 4);
        for (int i = -1; i <= getHeight() / period + 4; i++) {
            float top = i * period + offset - period * 4;
            for (int side = -1; side <= 1; side += 2) {
                int kind = Math.floorMod(i + side, 4);
                float inner = middle + side * (half + lane * .55f), outer = side < 0 ? -10 : getWidth() + 10;
                float left = Math.min(inner, outer), right = Math.max(inner, outer);
                rect(canvas, left, top, right, top + period * .84f, lane * .1f,
                        mix(kind % 2 == 0 ? theme.second : theme.accent, theme.base, .55f + .1f * kind));
                rect(canvas, left + lane * .12f, top + lane * .12f, right - lane * .12f,
                        top + period * .84f - lane * .12f, lane * .06f, 0x22000000);
                paint.setColor(mix(theme.second, 0xff20402a, .6f));
                canvas.drawCircle(middle + side * (half + lane * .3f), top + period * .92f, lane * .17f, paint);
            }
        }
        rect(canvas, middle - half - lane * .1f, 0, middle + half + lane * .1f, getHeight(), 0, 0xffd8d2c4);
        rect(canvas, middle - half, 0, middle + half, getHeight(), 0, 0xff34323a);
        float dash = length * 1.1f, dashOffset = game.distance() * length % dash;
        for (int line = 1; line < Getaway.LANES; line++) {
            float x = middle - half + line * lane;
            for (float y = dashOffset - dash; y < getHeight(); y += dash) {
                rect(canvas, x - lane * .025f, y, x + lane * .025f, y + dash * .5f, 0, line == 2 ? 0xfff0c848 : 0xb8ffffff);
            }
        }
    }

    private void drawCar(Canvas canvas, float x, float y, int colour, boolean police, long now) {
        float w = laneWidth() * .3f, h = carLength() * .44f;
        rect(canvas, x - w + 5, y - h + 8, x + w + 8, y + h + 10, w * .4f, 0x55000000);
        for (int side = -1; side <= 1; side += 2) {
            rect(canvas, x + side * w - w * .14f, y - h * .72f, x + side * w + w * .14f, y - h * .3f, w * .1f, 0xff0d0c10);
            rect(canvas, x + side * w - w * .14f, y + h * .36f, x + side * w + w * .14f, y + h * .78f, w * .1f, 0xff0d0c10);
        }
        rect(canvas, x - w, y - h, x + w, y + h, w * .42f, 0xff0d0c10);
        float edge = w * .07f;
        rect(canvas, x - w + edge, y - h + edge, x + w - edge, y + h - edge, w * .38f, colour);
        if (police) rect(canvas, x - w + edge, y - h * .3f, x + w - edge, y + h * .42f, 0, 0xff20222c);
        rect(canvas, x - w * .72f, y - h * .38f, x + w * .72f, y - h * .1f, w * .16f, 0xff1d2a3a);
        rect(canvas, x - w * .66f, y + h * .4f, x + w * .66f, y + h * .58f, w * .14f, 0xff1d2a3a);
        rect(canvas, x - w * .66f, y - h * .06f, x + w * .66f, y + h * .36f, w * .1f, mix(colour, 0xff000000, .16f));
        for (int side = -1; side <= 1; side += 2) {
            float lamp = x + side * w * .62f;
            rect(canvas, lamp - w * .2f, y - h + edge, lamp + w * .2f, y - h * .88f, edge, 0xfffff2b8);
            rect(canvas, lamp - w * .2f, y + h * .89f, lamp + w * .2f, y + h - edge, edge, 0xffff3a30);
        }
        if (!police) return;
        boolean left = now / 160 % 2 == 0;
        rect(canvas, x - w * .5f, y + h * .06f, x - w * .04f, y + h * .2f, edge, left ? 0xffff3040 : 0xff701820);
        rect(canvas, x + w * .04f, y + h * .06f, x + w * .5f, y + h * .2f, edge, left ? 0xff18306a : 0xff3f7fff);
    }

    private void drawNote(Canvas canvas, float x, float y) {
        float size = laneWidth() * .2f;
        paint.setColor(0x66000000 | theme.accent & 0xffffff);
        canvas.drawCircle(x, y, size * 1.75f, paint);
        paint.setColor(0xffffffff);
        canvas.drawOval(x - size * 1.05f, y + size * .35f, x - size * .15f, y + size * 1.05f, paint);
        canvas.drawOval(x + size * .15f, y + size * .15f, x + size * 1.05f, y + size * .85f, paint);
        canvas.drawRect(x - size * .33f, y - size * .85f, x - size * .15f, y + size * .7f, paint);
        canvas.drawRect(x + size * .87f, y - size * 1.05f, x + size * 1.05f, y + size * .5f, paint);
        canvas.drawRect(x - size * .33f, y - size * 1.05f, x + size * 1.05f, y - size * .65f, paint);
    }

    private void drawTexts(Canvas canvas) {
        float unit = Math.min(getWidth(), getHeight()) / 100f, middle = getWidth() / 2f;
        write(canvas, Integer.toString(game.score()), middle, topInset + unit * 14, unit * 12, 0xffffffff);
        write(canvas, getContext().getString(R.string.mini_game_best, best), middle, topInset + unit * 20, unit * 4.6f, 0xe0ffffff);
        for (int i = 0; i < Getaway.LIVES; i++) {
            float x = middle + (i - 1) * unit * 7;
            rect(canvas, x - unit * 1.6f, topInset + unit * 23, x + unit * 1.6f, topInset + unit * 28, unit,
                    i < game.lives() ? theme.accent : 0x50ffffff);
        }
        if (running) return;
        float y = getHeight() * .45f;
        rect(canvas, 0, y - unit * 14, getWidth(), y + unit * 24, 0, 0x99000000);
        write(canvas, getContext().getString(game.over() ? R.string.mini_game_over : R.string.mini_game), middle, y, unit * 11, 0xffffffff);
        write(canvas, getContext().getString(R.string.mini_game_help), middle, y + unit * 9, unit * 4.6f, 0xe0ffffff);
        write(canvas, getContext().getString(R.string.mini_game_start), middle, y + unit * 18, unit * 6, theme.accent);
    }

    private void write(Canvas canvas, String value, float x, float y, float size, int colour) {
        text.setTextSize(size);
        float width = text.measureText(value), limit = getWidth() * .92f;
        if (width > limit) text.setTextSize(size * limit / width);
        text.setColor(colour);
        canvas.drawText(value, x, y, text);
    }

    private void rect(Canvas canvas, float left, float top, float right, float bottom, float radius, int colour) {
        paint.setColor(colour);
        box.set(left, top, right, bottom);
        if (radius > 0) canvas.drawRoundRect(box, radius, radius, paint);
        else canvas.drawRect(box, paint);
    }

    private static int mix(int colour, int other, float amount) {
        int result = 0xff;
        for (int shift = 16; shift >= 0; shift -= 8) {
            result = result << 8 | Math.round((colour >> shift & 255) * (1 - amount) + (other >> shift & 255) * amount);
        }
        return result;
    }
}
