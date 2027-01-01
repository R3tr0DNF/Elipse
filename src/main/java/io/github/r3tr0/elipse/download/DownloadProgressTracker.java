package io.github.r3tr0.elipse.download;

/**
 * Accumulates bytes/files completed during an installation and emits throttled progress
 * snapshots to a {@link DownloadProgressListener}. Every reported number is real work done:
 * downloaded bytes plus bytes of files that already existed and passed verification.
 */
public final class DownloadProgressTracker implements DownloadReporter {

    private static final long MIN_EMIT_INTERVAL_NANOS = 80_000_000L;

    private final long totalBytes;
    private final int totalFiles;
    private final DownloadProgressListener listener;

    private DownloadProgress.Phase phase = DownloadProgress.Phase.METADATA;
    private String detail = "";
    private long doneBytes;
    private int doneFiles;
    private int lastEmittedPercent = -1;
    private long lastEmitNanos;

    public DownloadProgressTracker(long totalBytes, int totalFiles, DownloadProgressListener listener) {
        this.totalBytes = Math.max(0, totalBytes);
        this.totalFiles = Math.max(0, totalFiles);
        this.listener = listener == null ? DownloadProgressListener.NOOP : listener;
    }

    @Override
    public synchronized void phase(DownloadProgress.Phase phase, String detail) {
        this.phase = phase == null ? DownloadProgress.Phase.METADATA : phase;
        this.detail = detail == null ? "" : detail;
        emit(true);
    }

    @Override
    public synchronized void bytes(long deltaBytes) {
        if (deltaBytes <= 0) {
            return;
        }
        doneBytes += deltaBytes;
        emit(false);
    }

    @Override
    public synchronized void fileCompleted() {
        doneFiles++;
        emit(false);
    }

    public synchronized void finish() {
        phase = DownloadProgress.Phase.COMPLETE;
        detail = "Minecraft listo";
        emit(true);
    }

    private void emit(boolean force) {
        DownloadProgress snapshot = snapshot();
        int percent = snapshot.percent();
        long now = System.nanoTime();
        boolean percentChanged = percent != lastEmittedPercent;
        boolean intervalElapsed = now - lastEmitNanos >= MIN_EMIT_INTERVAL_NANOS;
        if (!force && !percentChanged && !intervalElapsed) {
            return;
        }
        lastEmitNanos = now;
        lastEmittedPercent = percent;
        listener.onProgress(snapshot);
    }

    private DownloadProgress snapshot() {
        return new DownloadProgress(phase, detail, doneBytes, totalBytes, doneFiles, totalFiles);
    }
}
