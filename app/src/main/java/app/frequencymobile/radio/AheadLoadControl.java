package app.frequencymobile.radio;

import android.os.SystemClock;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.LoadControl;
import java.util.function.BooleanSupplier;

/** Regular buffering for a quick start, then optional loading of several minutes ahead. */
@UnstableApi
final class AheadLoadControl extends AdaptiveLoadControl {
    private static final long NETWORK_CHECK_MS = 2_000;
    private volatile long targetMs;
    private volatile long tunedAt = SystemClock.elapsedRealtime();
    private volatile boolean anyNetwork, forTheRoad;
    private final BooleanSupplier metered;
    private final long maxBytes = BufferAhead.maxBytes(Runtime.getRuntime().maxMemory());
    private boolean loadingAhead, networkMetered = true;
    private long networkCheckedAt = Long.MIN_VALUE / 2;

    AheadLoadControl(BooleanSupplier metered) {
        this.metered = metered;
    }

    void setTarget(long milliseconds, boolean anyNetwork) {
        targetMs = milliseconds;
        this.anyNetwork = anyNetwork;
    }

    void stationChanged() {
        target.tune();
        tunedAt = SystemClock.elapsedRealtime();
        forTheRoad = false;
    }

    /** Loads as much of the current station as allowed, right away and whatever the setting says. */
    void loadForTheRoad() { forTheRoad = true; }

    // Called on the playback thread.
    @Override public boolean shouldContinueLoading(LoadControl.Parameters parameters) {
        boolean regular = super.shouldContinueLoading(parameters);
        long now = SystemClock.elapsedRealtime();
        if (now - networkCheckedAt > NETWORK_CHECK_MS) {
            networkCheckedAt = now;
            networkMetered = metered.getAsBoolean();
        }
        // On mobile data, play what is loaded and then fall back to the short regular buffer.
        boolean road = forTheRoad;
        loadingAhead = (anyNetwork || !networkMetered) && BufferAhead.load(loadingAhead,
                parameters.bufferedDurationUs / 1_000, road ? BufferAhead.SIXTY.targetMs : targetMs,
                road ? BufferAhead.SETTLE_MS : now - tunedAt, getAllocator().getTotalBytesAllocated(), maxBytes);
        return regular || loadingAhead;
    }
}
