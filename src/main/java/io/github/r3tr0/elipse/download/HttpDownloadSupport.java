package io.github.r3tr0.elipse.download;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/** Streams HTTP response bodies to disk while reporting byte progress. */
final class HttpDownloadSupport {

    private static final int BUFFER_SIZE = 16 * 1024;

    private HttpDownloadSupport() {
    }

    static void writeResponseToFile(
            HttpResponse<InputStream> response,
            Path destination,
            String errorMessagePrefix,
            DownloadReporter reporter
    ) throws IOException {
        if (response.statusCode() != 200) {
            try (InputStream ignored = response.body()) {
                // Close the response body before deleting the temporary file.
            } catch (IOException ignored) {
                // Nothing else to release.
            }
            Files.deleteIfExists(destination);
            throw new IOException(errorMessagePrefix + response.statusCode());
        }

        DownloadReporter sink = reporter == null ? DownloadReporter.NOOP : reporter;
        try (InputStream input = response.body();
             OutputStream output = Files.newOutputStream(
                     destination,
                     StandardOpenOption.CREATE,
                     StandardOpenOption.TRUNCATE_EXISTING,
                     StandardOpenOption.WRITE)) {
            byte[] buffer = new byte[BUFFER_SIZE];
            int read;
            while ((read = input.read(buffer)) != -1) {
                if (read == 0) {
                    continue;
                }
                output.write(buffer, 0, read);
                sink.bytes(read);
            }
        } catch (IOException error) {
            try {
                Files.deleteIfExists(destination);
            } catch (IOException ignored) {
                // Best effort cleanup of the partial download.
            }
            throw error;
        }
    }
}
