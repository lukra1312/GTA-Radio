package app.frequencymobile.radio;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import java.util.Random;

/** Plays {@link SignalGame} in the colours of a game. The scene is behind it, in a view of its own. */
final class SignalGameView extends View {
    static final String BEST_KEY = "signal_drift_best";

    private enum State { READY, RUNNING, PAUSED, OVER }

    private final SharedPreferences preferences;
    private final int accent, light;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final float[] trail = new float[40];
    private SignalGame game;
    private State state = State.READY;
    private SignalGame.Event shown = SignalGame.Event.NONE;
    private float seconds, shownFor, trailDue, fingerX;
    private int best, insetTop;
    private boolean record;
    private long lastFrameAt;

    SignalGameView(Context context, SharedPreferences preferences, CarDialTheme theme) {
        super(context);
        this.preferences = preferences;
        accent = SceneArt.mix(theme.accent, 0xffffffff, .15f);
        light = SceneArt.mix(theme.second, 0xffffffff, .45f);
        best = preferences.getInt(BEST_KEY, 0);
        setFocusable(true);
        describe();
    }

    void setInsetTop(int inset) {
        insetTop = inset;
        invalidate();
    }

    void pause() {
        if (state != State.RUNNING) return;
        state = State.PAUSED;
        describe();
        invalidate();
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        if (!focused) pause();
    }

    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        restart();
        state = State.READY;
    }

    /** Wide screens keep a narrow field in the middle, so that the game stays the same. */
    private float field() { return Math.min(getWidth(), getHeight() * .72f); }

    private void restart() {
        if (getWidth() == 0 || getHeight() == 0) return;
        game = new SignalGame(getHeight() / field(), new Random());
        java.util.Arrays.fill(trail, .5f);
        shown = SignalGame.Event.NONE;
        record = false;
    }

    @SuppressLint("ClickableViewAccessibility") // Steering needs a finger; performClick starts the round.
    @Override public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN -> {
                fingerX = event.getX();
                if (state != State.RUNNING) performClick();
            }
            case MotionEvent.ACTION_MOVE -> {
                // The signal follows the movement, so the finger may rest anywhere without covering it.
                if (state == State.RUNNING) game.steer((event.getX() - fingerX) / field() * 1.25f);
                fingerX = event.getX();
            }
            default -> { }
        }
        return true;
    }

    @Override public boolean performClick() {
        super.performClick();
        // A finger still steering when the round ended should not start the next one.
        if (game == null || state == State.RUNNING || state == State.OVER && shownFor < .7f) return true;
        if (state == State.OVER) restart();
        state = State.RUNNING;
        lastFrameAt = SystemClock.uptimeMillis();
        describe();
        invalidate();
        return true;
    }

    private void describe() {
        Context context = getContext();
        setContentDescription(context.getString(R.string.game_title) + ". " + switch (state) {
            case READY -> context.getString(R.string.game_how) + " " + context.getString(R.string.game_start);
            case RUNNING -> "";
            case PAUSED -> context.getString(R.string.game_paused);
            case OVER -> context.getString(R.string.game_over) + ". " + context.getString(R.string.game_score, game.score());
        });
    }

    private void advance(float step) {
        SignalGame.Event event = game.advance(step);
        trailDue += step;
        if (trailDue > .022f) {
            trailDue = 0;
            System.arraycopy(trail, 0, trail, 1, trail.length - 1);
            trail[0] = game.x();
        }
        if (event == SignalGame.Event.NONE) return;
        shown = event;
        shownFor = 0;
        if (event == SignalGame.Event.HIT || event == SignalGame.Event.OVER) {
            performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        }
        if (event != SignalGame.Event.OVER) return;
        state = State.OVER;
        record = game.score() > best;
        if (record) {
            best = game.score();
            preferences.edit().putInt(BEST_KEY, best).apply();
        }
        describe();
    }

    @Override protected void onDraw(Canvas canvas) {
        if (game == null) return;
        long now = SystemClock.uptimeMillis();
        float step = Math.min(.05f, (now - lastFrameAt) / 1000f);
        lastFrameAt = now;
        seconds += step;
        shownFor += step;
        if (state == State.RUNNING) advance(step);

        float unit = field(), left = (getWidth() - unit) / 2;
        canvas.save();
        canvas.translate(left, 0);
        for (SignalGame.Item item : game.items) {
            switch (item.kind) {
                case MASTS -> masts(canvas, item, unit);
                case STATIC -> noise(canvas, item, unit);
                case SPARK -> spark(canvas, item, unit);
            }
        }
        signal(canvas, unit);
        canvas.restore();
        display(canvas, unit, left);
        if (state != State.RUNNING) message(canvas, unit);
        if (isShown() && (state == State.RUNNING || shownFor < 1)) postInvalidateOnAnimation();
    }

    // ---- Drawing ----

    private void masts(Canvas canvas, SignalGame.Item gate, float unit) {
        float y = gate.y * unit, size = .1f * unit;
        int colour = gate.done ? SceneArt.fade(0xffffffff, .4f) : 0xffffffff;
        for (int side = -1; side <= 1; side += 2) {
            float x = (gate.x + side * gate.half) * unit;
            path.reset();
            path.moveTo(x - size * .32f, y + size * .7f);
            path.lineTo(x, y - size * .45f);
            path.lineTo(x + size * .32f, y + size * .7f);
            for (int i = 0; i < 2; i++) {
                float at = .1f + .35f * i;
                path.moveTo(x - size * (.13f + .1f * i), y + size * at);
                path.lineTo(x + size * (.2f + .08f * i), y + size * (at + .28f));
            }
            line(canvas, unit * .008f, colour);
            fill(canvas, x, y - size * .5f, unit * .014f, gate.done ? colour : accent);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(unit * .006f);
            for (int i = 0; i < 2 && !gate.done; i++) {
                float age = (seconds * .8f + i * .5f) % 1, r = size * (.2f + .6f * age);
                paint.setColor(SceneArt.fade(accent, 1 - age));
                canvas.drawArc(x - r, y - size * .5f - r, x + r, y - size * .5f + r, side < 0 ? -45 : 135, 90, false, paint);
            }
            paint.setStyle(Paint.Style.FILL);
        }
        // Aim for the short bar in the middle.
        paint.setColor(SceneArt.fade(gate.done ? 0xffffffff : accent, gate.done ? .15f : .55f));
        float half = gate.half * .4f * unit;
        canvas.drawRoundRect(gate.x * unit - half, y - unit * .004f, gate.x * unit + half, y + unit * .004f, unit * .004f, unit * .004f, paint);
    }

    private void noise(Canvas canvas, SignalGame.Item item, float unit) {
        float x = item.x * unit, y = item.y * unit, r = item.half * unit;
        fill(canvas, x, y, r, 0xd0101014);
        int frame = (int) (seconds * 14);
        for (int i = 0; i < 26; i++) {
            float dx = 2 * SceneArt.hash(frame * 53 + i) - 1, dy = 2 * SceneArt.hash(frame * 91 + i + 500) - 1;
            if (dx * dx + dy * dy > .85f) continue;
            paint.setColor(SceneArt.fade(0xffffffff, .25f + .7f * SceneArt.hash(i + frame)));
            canvas.drawRect(x + dx * r, y + dy * r, x + dx * r + r * .2f, y + dy * r + r * .09f, paint);
        }
    }

    private void spark(Canvas canvas, SignalGame.Item item, float unit) {
        float x = item.x * unit, y = item.y * unit, r = item.half * unit * (1 + .12f * (float) Math.sin(seconds * 6));
        fill(canvas, x, y, r * 1.5f, SceneArt.fade(light, .25f));
        path.reset();
        for (int i = 0; i < 8; i++) {
            double angle = Math.PI * i / 4;
            float reach = i % 2 == 0 ? r : r * .42f;
            float px = x + reach * (float) Math.sin(angle), py = y - reach * (float) Math.cos(angle);
            if (i == 0) path.moveTo(px, py);
            else path.lineTo(px, py);
        }
        path.close();
        paint.setColor(light);
        canvas.drawPath(path, paint);
    }

    private void signal(Canvas canvas, float unit) {
        float y = game.line() * unit;
        boolean faint = game.shielded() && (int) (seconds * 12) % 2 == 0;
        path.reset();
        path.moveTo(game.x() * unit, y);
        for (int i = 0; i < trail.length; i++) {
            float swing = unit * .022f * Math.min(1, i / 6f) * (float) Math.sin(i * .9f - seconds * 14);
            path.lineTo(trail[i] * unit + swing, y + (i + 1) * unit * .013f);
        }
        line(canvas, unit * .026f, SceneArt.fade(accent, faint ? .15f : .35f));
        line(canvas, unit * .009f, faint ? SceneArt.fade(0xffffffff, .4f) : 0xffffffff);
        float r = SignalGame.RADIUS * unit;
        fill(canvas, game.x() * unit, y, r * 1.7f, SceneArt.fade(accent, .35f));
        fill(canvas, game.x() * unit, y, r, faint ? SceneArt.fade(0xffffffff, .4f) : 0xffffffff);
        fill(canvas, game.x() * unit, y, r * .5f, accent);
    }

    private void display(Canvas canvas, float unit, float left) {
        float top = insetTop + unit * .13f;
        write(canvas, String.valueOf(game.score()), getWidth() / 2f, top, unit * .12f, Paint.Align.CENTER, 0xffffffff);
        for (int i = 0; i < SignalGame.FULL_STRENGTH; i++) {
            float x = left + unit * (.06f + .035f * i), tall = unit * (.03f + .02f * i);
            paint.setColor(i < game.strength() ? accent : 0x55ffffff);
            canvas.drawRoundRect(x, top - tall, x + unit * .024f, top, unit * .006f, unit * .006f, paint);
        }
        if (game.multiplier() > 1) {
            write(canvas, "×" + game.multiplier(), getWidth() / 2f, top + unit * .075f, unit * .055f, Paint.Align.CENTER, accent);
        }
        if (state == State.RUNNING && shown == SignalGame.Event.CLEAR && shownFor < .6f) {
            write(canvas, getContext().getString(R.string.game_clear), left + game.x() * unit,
                    (game.line() - .08f - .1f * shownFor) * unit, unit * .045f, Paint.Align.CENTER, SceneArt.fade(0xffffffff, 1.4f - shownFor * 2));
        }
    }

    private void message(Canvas canvas, float unit) {
        Context context = getContext();
        canvas.drawColor(0x8c0c0810);
        float y = getHeight() * .34f, middle = getWidth() / 2f;
        String title = context.getString(state == State.PAUSED ? R.string.game_paused : state == State.OVER ? R.string.game_over : R.string.game_title);
        write(canvas, title, middle, y, unit * .1f, Paint.Align.CENTER, 0xffffffff);
        if (state == State.OVER) {
            write(canvas, context.getString(record ? R.string.game_record : R.string.game_score, game.score()), middle, y + unit * .13f, unit * .06f, Paint.Align.CENTER, accent);
        } else if (state == State.READY) {
            y = paragraph(canvas, context.getString(R.string.game_how), middle, y + unit * .11f, unit) - unit * .06f;
        }
        if (best > 0) write(canvas, context.getString(R.string.game_best, best), middle, y + unit * .22f, unit * .048f, Paint.Align.CENTER, 0xffffffff);
        write(canvas, context.getString(R.string.game_start), middle, y + unit * .36f, unit * .058f, Paint.Align.CENTER, accent);
        paragraph(canvas, context.getString(R.string.game_safety), middle, getHeight() * .9f, unit);
    }

    /** @return the baseline after the last line */
    private float paragraph(Canvas canvas, String value, float x, float y, float unit) {
        StringBuilder row = new StringBuilder();
        float size = unit * .042f;
        paint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        for (String word : value.split(" ")) {
            paint.setTextSize(size);
            if (row.length() > 0 && paint.measureText(row + " " + word) > unit * .84f) {
                write(canvas, row.toString(), x, y, size, Paint.Align.CENTER, 0xe6ffffff);
                row.setLength(0);
                y += size * 1.35f;
            }
            if (row.length() > 0) row.append(' ');
            row.append(word);
        }
        write(canvas, row.toString(), x, y, size, Paint.Align.CENTER, 0xe6ffffff);
        return y + size * 1.35f;
    }

    private void write(Canvas canvas, String value, float x, float y, float size, Paint.Align align, int colour) {
        paint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        paint.setTextAlign(align);
        paint.setTextSize(size);
        float width = paint.measureText(value), limit = field() * .92f;
        if (width > limit) paint.setTextSize(size * limit / width);
        paint.setColor(colour);
        paint.setShadowLayer(size * .25f, 0, size * .05f, 0xa0000000);
        canvas.drawText(value, x, y, paint);
        paint.clearShadowLayer();
    }

    private void line(Canvas canvas, float thick, int colour) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeWidth(thick);
        paint.setColor(colour);
        canvas.drawPath(path, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private void fill(Canvas canvas, float x, float y, float r, int colour) {
        paint.setColor(colour);
        canvas.drawCircle(x, y, r, paint);
    }
}
