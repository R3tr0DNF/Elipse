package io.github.r3tr0.elipse.download;

/** Receives real-time Minecraft installation progress snapshots. */
@FunctionalInterface
public interface DownloadProgressListener {

    DownloadProgressListener NOOP = progress -> {
    };

    void onProgress(DownloadProgress progress);
}
