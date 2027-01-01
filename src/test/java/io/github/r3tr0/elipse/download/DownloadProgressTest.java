package io.github.r3tr0.elipse.download;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DownloadProgressTest {

    @Test
    void computesPercentageFromRealBytes() {
        DownloadProgress progress = new DownloadProgress(
                DownloadProgress.Phase.CLIENT, "cliente", 250, 1000, 1, 4);

        assertEquals(0.25, progress.fraction(), 0.000001);
        assertEquals(25, progress.percent());
    }

    @Test
    void capsAtNinetyNineUntilEveryFileIsChecked() {
        DownloadProgress progress = new DownloadProgress(
                DownloadProgress.Phase.LIBRARIES, "librerías", 1000, 1000, 1, 2);

        assertEquals(0.999, progress.fraction(), 0.000001);
        assertEquals(99, progress.percent());
    }

    @Test
    void fallsBackToFileCountWhenSizesAreUnknown() {
        DownloadProgress progress = new DownloadProgress(
                DownloadProgress.Phase.LIBRARIES, "legacy", 0, 0, 3, 4);

        assertEquals(0.75, progress.fraction(), 0.000001);
        assertEquals(75, progress.percent());
    }

    @Test
    void metadataStartsAtZeroAndCompletionIsHundred() {
        assertEquals(0, DownloadProgress.metadata("metadatos").percent());
        assertEquals(0.0, DownloadProgress.metadata("metadatos").fraction(), 0.000001);
        assertEquals(100, DownloadProgress.complete("listo").percent());
        assertEquals(1.0, DownloadProgress.complete("listo").fraction(), 0.000001);
        assertEquals(100, DownloadProgress.preparing("iniciando").percent());
        assertEquals(1.0, DownloadProgress.preparing("iniciando").fraction(), 0.000001);
    }
}
