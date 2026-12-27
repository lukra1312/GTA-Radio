package app.frequencymobile.radio;

import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
import android.view.Choreographer;
import android.view.Surface;
import androidx.annotation.NonNull;
import androidx.car.app.AppManager;
import androidx.car.app.CarContext;
import androidx.car.app.Screen;
import androidx.car.app.SurfaceCallback;
import androidx.car.app.SurfaceContainer;
import androidx.car.app.model.Action;
import androidx.car.app.model.ActionStrip;
import androidx.car.app.model.CarIcon;
import androidx.car.app.model.Template;
import androidx.car.app.navigation.model.NavigationTemplate;
import androidx.core.graphics.drawable.IconCompat;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import androidx.media3.session.MediaController;
import androidx.media3.session.SessionCommand;
import androidx.media3.session.SessionToken;
import com.google.common.util.concurrent.ListenableFuture;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Station dial for the car display: swipe sideways for stations, up or down for games. */
final class CarDialScreen extends Screen implements SurfaceCallback, DefaultLifecycleObserver {
    /** Skimming past stations must not start loading each of them. */
    private static final long TUNE_DELAY_MS = 550;

    private final Context app;
    private final Catalog catalog;
    private final SharedPreferences preferences;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService painter = Executors.newSingleThreadExecutor();
    private final CarDialMotion motion = new CarDialMotion();
    private final Map<String, String> lastStations = new HashMap<>();
    private final Runnable tuneCentred = () -> tuneCentred(false);
    private final Runnable catalogListener = () -> handler.post(this::refresh);
    private final Choreographer.FrameCallback frame = this::frame;
    private final Player.Listener playerListener = new Player.Listener() {
        @Override public void onEvents(@NonNull Player player, @NonNull Player.Events events) {
            if (events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION)) followPlayback();
            if (events.contains(Player.EVENT_PLAY_WHEN_READY_CHANGED)) invalidate();
            requestFrame();
        }
    };

    private MediaController controller;
    private ListenableFuture<MediaController> controllerFuture;
    private Catalog.Game game;
    private List<Catalog.Station> stations = Collections.emptyList();
    private Surface surface;
    private int width, height;
    private Rect visibleArea, stableArea;
    private CarDialRenderer renderer;
    private int renderRequest;
    private float shift;
    private long lastFrameAt;
    private boolean framePending, userTuning, softwareCanvas, destroyed;

    CarDialScreen(CarContext context) {
        super(context);
        app = context.getApplicationContext();
        catalog = Catalog.get(app);
        preferences = app.getSharedPreferences(RadioService.PREFS, Context.MODE_PRIVATE);
        Catalog.Station saved = catalog.station(
                preferences.getString(RadioService.STATION_ID, Catalog.DEFAULT_STATION));
        game = saved != null ? saved.game : catalog.station(Catalog.DEFAULT_STATION).game;
        getLifecycle().addObserver(this);
    }

    // ---- Lifecycle ----

    @Override public void onCreate(@NonNull LifecycleOwner owner) {
        getCarContext().getCarService(AppManager.class).setSurfaceCallback(this);
        catalog.discovery.setInUse(this, true);
        catalog.discovery.addDiscoveryListener(catalogListener);
        catalog.discovery.localCatalogue().addListener(this::refresh, handler::post);
        ListenableFuture<MediaController> request = new MediaController.Builder(app,
                new SessionToken(app, new ComponentName(app, RadioService.class)))
                .setListener(new MediaController.Listener() {
                    @Override public void onExtrasChanged(@NonNull MediaController player, @NonNull Bundle extras) {
                        requestFrame();
                    }
                }).buildAsync();
        controllerFuture = request;
        request.addListener(() -> {
            if (destroyed) return;
            try {
                controller = request.get();
            } catch (Exception error) {
                Log.w("CarDial", "Radio service unavailable", error);
                return;
            }
            controller.addListener(playerListener);
            followPlayback();
            invalidate();
        }, handler::post);
        refresh();
    }

    @Override public void onStart(@NonNull LifecycleOwner owner) { refresh(); }

    @Override public void onDestroy(@NonNull LifecycleOwner owner) {
        destroyed = true;
        handler.removeCallbacksAndMessages(null);
        Choreographer.getInstance().removeFrameCallback(frame);
        catalog.discovery.removeDiscoveryListener(catalogListener);
        catalog.discovery.setInUse(this, false);
        if (controller != null) controller.removeListener(playerListener);
        if (controllerFuture != null) MediaController.releaseFuture(controllerFuture);
        controller = null;
        painter.shutdownNow();
    }

    // ---- Buttons supplied by the car, also reachable with a rotary controller ----

    @Override public @NonNull Template onGetTemplate() {
        boolean playing = controller != null && controller.getPlayWhenReady();
        ActionStrip buttons = new ActionStrip.Builder()
                .addAction(button(R.drawable.ic_dial_game, () -> changeGame(1)))
                .addAction(button(R.drawable.ic_dial_previous, () -> step(-1)))
                .addAction(button(playing ? R.drawable.ic_dial_pause : R.drawable.ic_dial_play, this::playPause))
                .addAction(button(R.drawable.ic_dial_next, () -> step(1)))
                .build();
        // Without the pan action the host delivers no swipes.
        return new NavigationTemplate.Builder().setActionStrip(buttons)
                .setMapActionStrip(new ActionStrip.Builder().addAction(Action.PAN).build()).build();
    }

    private Action button(int icon, Runnable action) {
        return new Action.Builder()
                .setIcon(new CarIcon.Builder(IconCompat.createWithResource(getCarContext(), icon)).build())
                .setOnClickListener(action::run).build();
    }

    // ---- Surface and touch. The host may call these from a binder thread. ----

    @Override public void onSurfaceAvailable(@NonNull SurfaceContainer container) {
        handler.post(() -> {
            surface = container.getSurface();
            softwareCanvas = false;
            width = container.getWidth();
            height = container.getHeight();
            followPlayback();
            paint();
        });
    }

    @Override public void onSurfaceDestroyed(@NonNull SurfaceContainer container) {
        handler.post(() -> {
            surface = null;
            renderer = null;
            // Never tune to a half-finished choice when the dial comes back later.
            handler.removeCallbacks(tuneCentred);
            userTuning = false;
            renderRequest++;
        });
    }

    @Override public void onVisibleAreaChanged(@NonNull Rect area) {
        Rect copy = new Rect(area);
        handler.post(() -> {
            if (copy.equals(visibleArea)) return;
            visibleArea = copy;
            paint();
        });
    }

    @Override public void onStableAreaChanged(@NonNull Rect area) {
        Rect copy = new Rect(area);
        handler.post(() -> {
            if (copy.equals(stableArea)) return;
            stableArea = copy;
            paint();
        });
    }

    @Override public void onScroll(float distanceX, float distanceY) {
        handler.post(() -> {
            if (renderer == null) return;
            handler.removeCallbacks(tuneCentred);
            userTuning = true;
            int direction = motion.scroll(distanceX, distanceY, renderer.spacing(), renderer.gameThreshold(),
                    SystemClock.uptimeMillis());
            if (direction != 0) changeGame(direction);
            requestFrame();
        });
    }

    @Override public void onFling(float velocityX, float velocityY) {
        handler.post(() -> {
            if (renderer == null) return;
            userTuning = true;
            int direction = motion.fling(velocityX, velocityY, renderer.spacing(), SystemClock.uptimeMillis());
            if (direction != 0) changeGame(direction);
            requestFrame();
        });
    }

    @Override public void onClick(float x, float y) {
        handler.post(() -> {
            if (renderer == null || stations.isEmpty()) return;
            int index = renderer.stationAt(x, y);
            if (index < 0) return;
            if (index == motion.index() && !motion.moving()) {
                playPause();
                return;
            }
            motion.moveTo(index);
            tuneCentred(true);
            requestFrame();
        });
    }

    // ---- Stations and games ----

    private void step(int direction) {
        if (stations.isEmpty()) return;
        userTuning = true;
        handler.removeCallbacks(tuneCentred);
        motion.step(direction);
        requestFrame();
    }

    private void changeGame(int direction) {
        List<Catalog.Game> games = games();
        if (games.isEmpty()) return;
        int current = games.indexOf(game);
        Catalog.Game next = current < 0 ? games.get(0)
                : games.get(Math.floorMod(current + direction, games.size()));
        if (next == game) return;
        handler.removeCallbacks(tuneCentred);
        Catalog.Station playing = playingStation();
        show(next, playing != null && playing.game == next ? playing.id : lastStations.get(next.id));
        shift = direction;
        userTuning = true;
        requestFrame();
    }

    private List<Catalog.Game> games() {
        List<Catalog.Game> games = new ArrayList<>();
        for (Catalog.Game candidate : catalog.availableGames()) {
            if (!catalog.availableStations(candidate.stations).isEmpty()) games.add(candidate);
        }
        return games;
    }

    private void show(Catalog.Game next, String stationId) {
        game = next;
        stations = catalog.availableStations(next.stations);
        Catalog.Station station = stationId == null ? null : catalog.station(stationId);
        motion.reset(stations.size(), Math.max(0, stations.indexOf(station)));
        paint();
    }

    /** Picks up stations found, excluded or restored on the phone. */
    private void refresh() {
        if (destroyed) return;
        List<Catalog.Station> updated = catalog.availableStations(game.stations);
        if (updated.isEmpty()) {
            List<Catalog.Game> games = games();
            if (!games.isEmpty()) {
                show(games.get(0), null);
                return;
            }
        }
        if (updated.equals(stations)) return;
        Catalog.Station centred = centredStation();
        Catalog.Station playing = playingStation();
        show(game, centred != null ? centred.id : playing != null ? playing.id : null);
    }

    private Catalog.Station centredStation() {
        int index = motion.index();
        return index < 0 || index >= stations.size() ? null : stations.get(index);
    }

    private Catalog.Station playingStation() {
        MediaItem item = controller == null ? null : controller.getCurrentMediaItem();
        return item == null ? null : catalog.station(RadioLibrary.stationId(item.mediaId));
    }

    /** Follows changes made with the steering wheel, by voice or on the phone. */
    private void followPlayback() {
        Catalog.Station playing = playingStation();
        if (playing == null) return;
        lastStations.put(playing.game.id, playing.id);
        if (userTuning) return;
        if (playing.game != game) {
            show(playing.game, playing.id);
        } else {
            int index = stations.indexOf(playing);
            if (index >= 0) motion.moveTo(index);
        }
        requestFrame();
    }

    private void tuneCentred(boolean play) {
        handler.removeCallbacks(tuneCentred);
        userTuning = false;
        Catalog.Station station = centredStation();
        // Browsing while paused stays silent until the driver taps the station or presses play.
        if (station == null || controller == null || (!play && !controller.getPlayWhenReady())) return;
        if (station == playingStation() && controller.getPlayWhenReady()) return;
        Bundle arguments = new Bundle();
        arguments.putString(RadioService.STATION_ID, station.id);
        controller.sendCustomCommand(new SessionCommand(RadioService.TUNE, Bundle.EMPTY), arguments);
    }

    private void playPause() {
        if (controller == null) return;
        if (controller.getPlayWhenReady() && centredStation() == playingStation()) controller.pause();
        else tuneCentred(true);
    }

    // ---- Drawing ----

    /** Prepares the artwork off the main thread; the previous dial stays visible meanwhile. */
    private void paint() {
        if (surface == null || width <= 0 || height <= 0 || destroyed) return;
        int request = ++renderRequest, w = width, h = height;
        Rect safe = usable(stableArea) ? stableArea : usable(visibleArea) ? visibleArea : null;
        Catalog.Game shown = game;
        List<Catalog.Station> dial = stations;
        painter.execute(() -> {
            CarDialRenderer next = CarDial.renderer(app, shown, dial, w, h, safe, false);
            handler.post(() -> {
                if (request != renderRequest || destroyed) return;
                renderer = next;
                requestFrame();
            });
        });
    }

    private boolean usable(Rect area) {
        return area != null && area.width() > width / 3 && area.height() > height / 3;
    }

    private void requestFrame() {
        if (framePending || destroyed || surface == null || renderer == null) return;
        framePending = true;
        Choreographer.getInstance().postFrameCallback(frame);
    }

    private void frame(long frameTimeNanos) {
        framePending = false;
        // A new game's artwork may still be loading: the old dial has other stations.
        if (surface == null || !surface.isValid() || renderer == null
                || renderer.items.size() != stations.size() || !renderer.theme.gameId.equals(game.id)) return;
        long now = SystemClock.uptimeMillis();
        float seconds = Math.min(.05f, (now - lastFrameAt) / 1000f);
        lastFrameAt = now;
        boolean moving = motion.advance(seconds, now);
        shift *= (float) Math.exp(-12 * seconds);
        if (Math.abs(shift) < .004f) shift = 0;
        draw();
        if (moving || shift != 0) {
            requestFrame();
        } else if (userTuning) {
            handler.removeCallbacks(tuneCentred);
            handler.postDelayed(tuneCentred, TUNE_DELAY_MS);
        }
    }

    private void draw() {
        Canvas canvas = null;
        try {
            canvas = softwareCanvas ? surface.lockCanvas(null) : surface.lockHardwareCanvas();
            renderer.draw(canvas, motion.position(), shift, status());
        } catch (RuntimeException error) {
            Log.w("CarDial", "Cannot draw on the car display", error);
            softwareCanvas = true;
        } finally {
            if (canvas != null) {
                try {
                    surface.unlockCanvasAndPost(canvas);
                } catch (RuntimeException error) {
                    Log.w("CarDial", "Car display went away", error);
                }
            }
        }
    }

    private String status() {
        if (stations.isEmpty()) return getCarContext().getString(R.string.car_dial_empty);
        if (controller == null) return "";
        int tuning = controller.getSessionExtras().getInt(RadioService.TUNE_STATUS);
        boolean centred = centredStation() == playingStation();
        int text;
        if (centred && tuning == RadioService.TUNE_EXHAUSTED) text = R.string.car_dial_failed;
        else if (!controller.getPlayWhenReady()) text = R.string.car_dial_paused;
        else if (centred && controller.isPlaying()) text = R.string.car_dial_on_air;
        else text = R.string.car_dial_tuning;
        return getCarContext().getString(text);
    }
}
