package io.github.r3tr0.elipse.download;

/**
 * Immutable progress snapshot for a Minecraft installation. Progress is based on real work:
 * bytes already verified/downloaded out of the total bytes planned from the version metadata.
 */
public record DownloadProgress(
        Phase phase,
        String detail,
        long bytesDone,
        long bytesTotal,
        int filesDone,
        int filesTotal
) {

    public enum Phase {
        METADATA,
        CLIENT,
        LIBRARIES,
        ASSETS,
        PREPARING,
        COMPLETE
    }

    public DownloadProgress {
        phase = phase == null ? Phase.METADATA : phase;
        detail = detail == null ? "" : detail;
        bytesDone = Math.max(0, bytesDone);
        bytesTotal = Math.max(0, bytesTotal);
        filesDone = Math.max(0, filesDone);
        filesTotal = Math.max(0, filesTotal);
    }

    /** Fraction in the 0..1 range, compatible with JavaFX ProgressBar. */
    public double fraction() {
        if (phase == Phase.COMPLETE || phase == Phase.PREPARING) {
            return 1.0;
        }
        double fraction;
        if (bytesTotal > 0) {
            fraction = (double) bytesDone / (double) bytesTotal;
        } else if (filesTotal > 0) {
            fraction = (double) filesDone / (double) filesTotal;
        } else {
            fraction = 0.0;
        }
        if (filesTotal > 0 && filesDone < filesTotal) {
            fraction = Math.min(fraction, 0.999);
        }
        return Math.max(0.0, Math.min(1.0, fraction));
    }

    /** Whole percentage from 0 to 100 based on the real fraction. */
    public int percent() {
        if (phase == Phase.COMPLETE || phase == Phase.PREPARING) {
            return 100;
        }
        return (int) Math.floor(fraction() * 100.0);
    }

    public static DownloadProgress metadata(String detail) {
        return new DownloadProgress(Phase.METADATA, detail, 0, 0, 0, 0);
    }

    public static DownloadProgress preparing(String detail) {
        return new DownloadProgress(Phase.PREPARING, detail, 0, 0, 0, 0);
    }

    public static DownloadProgress complete(String detail) {
        return new DownloadProgress(Phase.COMPLETE, detail, 0, 0, 0, 0);
    }
}
