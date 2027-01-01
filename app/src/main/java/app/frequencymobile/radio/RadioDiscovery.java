package app.frequencymobile.radio;

import com.google.common.util.concurrent.ListenableFuture;
import androidx.media3.exoplayer.source.MediaSource;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

public interface RadioDiscovery {
    default MediaSource.Factory mediaSourceFactory() { return mediaSourceFactory(() -> 50); }
    MediaSource.Factory mediaSourceFactory(java.util.function.IntSupplier bufferSeconds);
    default boolean ipv4RecoveryPossible() { return false; }
    record Source(String videoId, long durationMs) {}
    record Recording(String videoId, long durationMs, String title) {}
    /** @param label artist and song in the order the recording's page lists them */
    record Track(long startMs, String label) {}
    record Progress(int checked, int total, boolean paused) {}
    Source source(String stationId);
    Source checkedSource(String stationId, String videoId);
    ListenableFuture<List<Recording>> recordings(String stationId, Set<String> excluded, boolean includePreferred);
    Set<String> availableStationIds();
    void requestScan();
    void setInUse(Object owner, boolean inUse);
    int recoveredGeneration();
    void resetPlaybackSession(String videoId, String reason);
    void playbackState(String videoId, boolean playing, boolean loading);
    void warmStationUrls(List<String> videoIds);
    void reassessSource(String stationId, String videoId, Function<Source, ListenableFuture<Boolean>> buffer);
    boolean scanRequested();
    boolean catalogueRestoring();
    ListenableFuture<Boolean> localCatalogue();
    boolean initialScanComplete();
    void addDiscoveryListener(Runnable listener);
    void removeDiscoveryListener(Runnable listener);
    void preferRecording(String stationId, String videoId);
    void recordPlayback(String stationId, String videoId);
    /** Songs of a recording in order, or an empty list if its page names none. Fails without a connection. */
    ListenableFuture<List<Track>> trackList(String videoId, long durationMs);
    String playbackFormat(String videoId);
    String discoveryStatus();
    default String discoveryAdvice() { return null; }
    String discoveryProgress();
    Progress scanProgress();
    String discoveryReport(boolean compact);
}
