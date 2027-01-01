package io.github.r3tr0.elipse.download;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DownloadProgressTrackerTest {

    @Test
    void accumulatesBytesAndFilesAndFinishesAtHundred() {
        List<DownloadProgress> snapshots = new ArrayList<>();
        DownloadProgressTracker tracker = new DownloadProgressTracker(1000, 2, snapshots::add);

        tracker.phase(DownloadProgress.Phase.CLIENT, "cliente");
        tracker.bytes(400);
        tracker.bytes(600);
        tracker.fileCompleted();
        tracker.fileCompleted();
        tracker.finish();

        assertTrue(snapshots.stream().anyMatch(snapshot -> snapshot.phase() == DownloadProgress.Phase.CLIENT));
        assertTrue(snapshots.stream().anyMatch(snapshot -> snapshot.percent() == 40));
        DownloadProgress last = snapshots.get(snapshots.size() - 1);
        assertEquals(DownloadProgress.Phase.COMPLETE, last.phase());
        assertEquals(100, last.percent());
        assertEquals(1000, last.bytesDone());
        assertEquals(2, last.filesDone());
        assertEquals(1.0, last.fraction(), 0.000001);
    }

    @Test
    void throttlesFrequentSmallChunkUpdates() {
        List<DownloadProgress> snapshots = new ArrayList<>();
        DownloadProgressTracker tracker = new DownloadProgressTracker(1_000_000, 100, snapshots::add);

        tracker.phase(DownloadProgress.Phase.ASSETS, "recursos");
        int before = snapshots.size();
        for (int index = 0; index < 500; index++) {
            tracker.bytes(1);
        }

        assertTrue(snapshots.size() - before < 20,
                "Expected throttled updates, got " + (snapshots.size() - before));
        assertEquals(0, snapshots.get(snapshots.size() - 1).percent());
    }
}
