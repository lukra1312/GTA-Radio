package app.frequencymobile.radio;

import android.os.SystemClock;
import androidx.media3.common.C;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.exoplayer.LoadControl;
import androidx.media3.exoplayer.upstream.DefaultAllocator;

/** Regular buffering for a quick start, then optional loading of several minutes ahead. */
@UnstableApi
final class AheadLoadControl extends DefaultLoadControl {
    private volatile long targetMs;
    private volatile long tunedAt = SystemClock.elapsedRealtime();
    private boolean loadingAhead;

    AheadLoadControl() {
        super(new DefaultAllocator(true, C.DEFAULT_BUFFER_SEGMENT_SIZE), 20_000, 50_000, 350, 4_000,
                C.LENGTH_UNSET, false, 0, false);
    }

    void setTarget(long milliseconds) { targetMs = milliseconds; }

    void stationChanged() { tunedAt = SystemClock.elapsedRealtime(); }

    // Called on the playback thread.
    @Override public boolean shouldContinueLoading(LoadControl.Parameters parameters) {
        boolean regular = super.shouldContinueLoading(parameters);
        loadingAhead = BufferAhead.load(loadingAhead, parameters.bufferedDurationUs / 1_000, targetMs,
                SystemClock.elapsedRealtime() - tunedAt, getAllocator().getTotalBytesAllocated());
        return regular || loadingAhead;
    }
}
