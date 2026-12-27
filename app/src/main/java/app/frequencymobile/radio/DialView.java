package app.frequencymobile.radio;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.os.SystemClock;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import java.util.List;

/** Full-screen station dial on the phone, drawn like the one on the car display. */
final class DialView extends View {
    interface Host {
        void tune(Catalog.Station station, boolean fromFavourites);
        void togglePlayback();
        void chooseRecording(Catalog.Station station);
        /** The game logo or heart at the top was tapped. */
        void chooseGame();
        /** Audio that can be played without a connection. */
        long bufferedMs();
        void onCentred(Catalog.Station station);
        /** @param dialId a game or {@link DialSelection#FAVOURITES} */
        void onDialShown(String dialId);
    }

    private static final long TUNE_DELAY_MS = 400;
    private static final long BUFFER_REFRESH_MS = 5_000;

    private final Catalog catalog;
    private final SharedPreferences preferences;
    private final Host host;
    private final GestureDetector gestures;
    private final Rect safeArea = new Rect();
    private final Runnable tuneCentred = () -> tuneCentred(false);
    private final Runnable refreshBuffer = new Runnable() {
        @Override public void run() {
            if (isShown()) invalidate();
            postDelayed(this, BUFFER_REFRESH_MS);
        }
    };
    private final Runnable prepare = this::prepare;
    private final Runnable catalogListener = () -> post(this::refresh);
    private DialSelection selection;
    private CarDialRenderer renderer;
    private Catalog.Station playing, reported;
    private String reportedDial;
    private String status = "";
    private boolean requested, userTuning;
    private int request;
    private long lastFrameAt;

    DialView(Context context, Catalog catalog, SharedPreferences preferences, Host host) {
        super(context);
        this.catalog = catalog;
        this.preferences = preferences;
        this.host = host;
        gestures = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent event) { return true; }

            @Override public boolean onScroll(MotionEvent down, MotionEvent move, float x, float y) {
                if (renderer == null || selection == null) return true;
                beginTuning();
                changeGame(selection.motion.scroll(x, y, renderer.spacing(), renderer.gameThreshold(),
                        SystemClock.uptimeMillis()));
                invalidate();
                return true;
            }

            @Override public boolean onFling(MotionEvent down, MotionEvent up, float x, float y) {
                if (renderer == null || selection == null) return true;
                beginTuning();
                changeGame(selection.motion.fling(x, y, renderer.spacing(), SystemClock.uptimeMillis()));
                invalidate();
                return true;
            }

            @Override public boolean onSingleTapUp(MotionEvent event) {
                if (renderer != null && renderer.onBadge(event.getX(), event.getY())) {
                    host.chooseGame();
                    return true;
                }
                int index = stationAt(event);
                if (index < 0) return true;
                if (index == selection.motion.index()) {
                    playPause();
                } else {
                    selection.motion.moveTo(index);
                    tuneCentred(true);
                    invalidate();
                }
                return true;
            }

            @Override public void onLongPress(MotionEvent event) {
                if (stationAt(event) >= 0 && stationAt(event) == selection.motion.index()) {
                    host.chooseRecording(selection.centred());
                }
            }
        });
    }

    Catalog.Station centred() { return selection == null ? null : selection.centred(); }

    /** Limits the dial to the part of the screen not covered by system bars and buttons. */
    void setSafeArea(int left, int top, int right, int bottom) {
        if (safeArea.left == left && safeArea.top == top && safeArea.right == right && safeArea.bottom == bottom) return;
        safeArea.set(left, top, right, bottom);
        schedulePrepare();
    }

    void update(Catalog.Station station, boolean requested, String status) {
        boolean started = requested && !this.requested;
        playing = station;
        this.requested = requested;
        this.status = !status.equals(station.game.name) ? status
                : getContext().getString(requested ? R.string.car_dial_on_air : R.string.car_dial_paused);
        if (selection == null) {
            selection = new DialSelection(catalog, preferences, station);
            schedulePrepare();
        } else {
            // Favourites may have been added or removed since.
            boolean refreshed = selection.refresh(station);
            if (selection.follow(station, started, userTuning) || refreshed) schedulePrepare();
        }
        report();
        invalidate();
    }

    void step(int direction) {
        if (selection == null) return;
        beginTuning();
        selection.motion.step(direction);
        invalidate();
    }

    void playPause() {
        Catalog.Station centred = centred();
        if (centred == null || (centred == playing && (requested || !selection.differsFromPlayback()))) {
            removeCallbacks(tuneCentred);
            userTuning = false;
            host.togglePlayback();
        } else {
            tuneCentred(true);
        }
    }

    /** @return false when there are no favourites to show */
    boolean toggleFavourites() {
        if (selection == null || !selection.toggleFavourites(playing)) return false;
        beginTuning();
        schedulePrepare();
        report();
        return true;
    }

    /** Opens a game or, with null, the favourites. Keeps playing until the dial has settled. */
    void openDial(Catalog.Game game) {
        if (selection == null || !selection.openDial(game, playing)) return;
        beginTuning();
        schedulePrepare();
        report();
        invalidate();
    }

    boolean favourites() { return selection != null && selection.favourites(); }

    private void beginTuning() {
        userTuning = true;
        removeCallbacks(tuneCentred);
    }

    private void changeGame(int direction) {
        if (direction != 0 && selection.changeGame(direction, playing)) schedulePrepare();
    }

    private void refresh() {
        if (selection != null && selection.refresh(playing)) {
            schedulePrepare();
            report();
        }
    }

    private void tuneCentred(boolean play) {
        removeCallbacks(tuneCentred);
        userTuning = false;
        Catalog.Station centred = centred();
        // Browsing while paused stays silent until the station is tapped.
        if (centred == null || (!play && !requested) || (centred == playing && requested && !selection.differsFromPlayback())) return;
        host.tune(centred, selection.favourites());
    }

    private int stationAt(MotionEvent event) {
        return selection == null || !selection.matches(renderer) ? -1 : renderer.stationAt(event.getX(), event.getY());
    }

    /** Keeps the buttons and screen readers in step with the station in the middle. */
    private void report() {
        if (selection == null) return;
        Catalog.Station centred = centred();
        if (!selection.id().equals(reportedDial)) {
            reportedDial = selection.id();
            host.onDialShown(reportedDial);
        }
        if (centred == null) return;
        String shown = centred == playing ? status : "";
        setContentDescription(centred.name + ", " + centred.game.name + (shown.isEmpty() ? "" : ", " + shown));
        if (centred == reported) return;
        reported = centred;
        host.onCentred(centred);
    }

    @SuppressLint("ClickableViewAccessibility") // The buttons below offer every action to screen readers.
    @Override public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (selection != null && action == MotionEvent.ACTION_DOWN) selection.motion.hold();
        gestures.onTouchEvent(event);
        if (selection != null && (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL)) {
            selection.motion.release();
            invalidate();
        }
        return true;
    }

    // ---- Drawing ----

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        catalog.discovery.addDiscoveryListener(catalogListener);
        postDelayed(refreshBuffer, BUFFER_REFRESH_MS);
        refresh();
        schedulePrepare();
    }

    @Override protected void onDetachedFromWindow() {
        catalog.discovery.removeDiscoveryListener(catalogListener);
        removeCallbacks(tuneCentred);
        removeCallbacks(prepare);
        removeCallbacks(refreshBuffer);
        request++;
        super.onDetachedFromWindow();
    }

    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        schedulePrepare();
    }

    private void schedulePrepare() {
        removeCallbacks(prepare);
        post(prepare);
    }

    private void prepare() {
        int width = getWidth(), height = getHeight(), serial = ++request;
        if (selection == null || width <= 0 || height <= 0 || safeArea.isEmpty()) return;
        Context app = getContext().getApplicationContext();
        Catalog.Game game = selection.game();
        List<Catalog.Station> stations = selection.stations();
        Rect area = new Rect(safeArea);
        CarDial.PAINTER.execute(() -> {
            CarDialRenderer next = CarDial.renderer(app, game, stations, width, height, area, false);
            post(() -> {
                if (serial != request) return;
                renderer = next;
                invalidate();
            });
        });
    }

    @Override protected void onDraw(Canvas canvas) {
        if (renderer == null || selection == null) return;
        if (!selection.matches(renderer)) {
            // Hold the previous game's scene until the new one is ready.
            renderer.drawBackground(canvas);
            return;
        }
        long now = SystemClock.uptimeMillis();
        float seconds = Math.min(.05f, (now - lastFrameAt) / 1000f);
        lastFrameAt = now;
        boolean moving = selection.advance(seconds, now);
        // Without animations the dial jumps straight to the chosen station.
        for (int i = 0; moving && i < 60 && !ValueAnimator.areAnimatorsEnabled(); i++) {
            moving = selection.advance(.1f, now);
        }
        Catalog.Station centred = selection.centred();
        renderer.draw(canvas, selection.motion.position(), selection.shift(),
                centred == playing ? CarDial.withBuffer(getContext(), status, host.bufferedMs()) : "");
        // The buttons change with the station, which must not happen in the middle of a draw pass.
        if (centred != reported || !selection.id().equals(reportedDial)) post(this::report);
        if (moving) {
            postInvalidateOnAnimation();
        } else if (userTuning) {
            removeCallbacks(tuneCentred);
            postDelayed(tuneCentred, TUNE_DELAY_MS);
        }
    }
}
