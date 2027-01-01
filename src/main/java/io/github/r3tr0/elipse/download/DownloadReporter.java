package io.github.r3tr0.elipse.download;

/** Low-level progress sink used by the individual downloaders. */
public interface DownloadReporter {

    DownloadReporter NOOP = new DownloadReporter() {
    };

    default void phase(DownloadProgress.Phase phase, String detail) {
    }

    default void bytes(long deltaBytes) {
    }

    default void fileCompleted() {
    }
}
