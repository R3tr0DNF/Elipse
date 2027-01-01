package io.github.r3tr0.elipse.download;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DownloadersProgressTest {

    @TempDir
    Path tempDir;

    private final ObjectMapper mapper = new ObjectMapper();
    private HttpServer server;
    private String baseUrl;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void clientDownloadReportsRealByteProgressAndReuse() throws Exception {
        byte[] clientBytes = new byte[120_000];
        for (int index = 0; index < clientBytes.length; index++) {
            clientBytes[index] = (byte) (index % 251);
        }
        serve("/client.jar", clientBytes, 200);

        JsonNode details = mapper.readTree("""
                {
                  "id": "test-version",
                  "downloads": {
                    "client": {
                      "url": "%s/client.jar",
                      "sha1": "%s",
                      "size": %d
                    }
                  }
                }
                """.formatted(baseUrl, sha1(clientBytes), clientBytes.length));

        List<DownloadProgress> snapshots = new ArrayList<>();
        DownloadProgressTracker tracker = new DownloadProgressTracker(clientBytes.length, 1, snapshots::add);
        tracker.phase(DownloadProgress.Phase.CLIENT, "cliente");

        Path jar = new MinecraftDownloader().downloadClient(details, tempDir, tracker);
        tracker.finish();

        assertTrue(Files.isRegularFile(jar));
        assertTrue(snapshots.stream().anyMatch(snapshot -> snapshot.percent() > 0 && snapshot.percent() < 100));
        DownloadProgress last = snapshots.get(snapshots.size() - 1);
        assertEquals(100, last.percent());
        assertEquals(clientBytes.length, last.bytesDone());
        assertEquals(1, last.filesDone());

        List<DownloadProgress> reuseSnapshots = new ArrayList<>();
        DownloadProgressTracker reuseTracker = new DownloadProgressTracker(clientBytes.length, 1, reuseSnapshots::add);
        reuseTracker.phase(DownloadProgress.Phase.CLIENT, "cliente");
        new MinecraftDownloader().downloadClient(details, tempDir, reuseTracker);
        reuseTracker.finish();

        assertTrue(reuseSnapshots.stream().anyMatch(snapshot -> snapshot.bytesDone() == clientBytes.length));
        assertEquals(100, reuseSnapshots.get(reuseSnapshots.size() - 1).percent());
    }

    @Test
    void libraryPlanAndDownloadReportBytes() throws Exception {
        byte[] libraryBytes = new byte[64_000];
        for (int index = 0; index < libraryBytes.length; index++) {
            libraryBytes[index] = (byte) (index % 97);
        }
        serve("/lib.jar", libraryBytes, 200);
        serve("/native.jar", new byte[1024], 200);

        JsonNode details = mapper.readTree("""
                {
                  "id": "test-version",
                  "libraries": [
                    {
                      "downloads": {
                        "artifact": {
                          "path": "com/example/lib/1.0/lib-1.0.jar",
                          "url": "%s/lib.jar",
                          "sha1": "%s",
                          "size": %d
                        }
                      }
                    },
                    {
                      "downloads": {
                        "artifact": {
                          "path": "com/example/platform/1.0/platform-1.0.jar",
                          "url": "%s/lib.jar",
                          "sha1": "%s",
                          "size": %d
                        },
                        "classifiers": {
                          "natives": {
                            "path": "com/example/platform/1.0/platform-1.0-natives.jar",
                            "url": "%s/native.jar",
                            "sha1": "%s",
                            "size": 1024
                          }
                        }
                      },
                      "natives": {
                        "windows": "natives",
                        "linux": "natives",
                        "osx": "natives"
                      }
                    },
                    {
                      "downloads": {
                        "artifact": {
                          "path": "",
                          "url": "",
                          "size": 999
                        }
                      }
                    }
                  ]
                }
                """.formatted(
                baseUrl, sha1(libraryBytes), libraryBytes.length,
                baseUrl, sha1(libraryBytes), libraryBytes.length,
                baseUrl, sha1(new byte[1024])));

        LibraryDownloader downloader = new LibraryDownloader();
        LibraryDownloader.LibraryPlan plan = downloader.planLibraries(details);
        assertEquals(libraryBytes.length * 2L + 1024L, plan.totalBytes());
        assertEquals(3, plan.totalFiles());

        List<DownloadProgress> snapshots = new ArrayList<>();
        DownloadProgressTracker tracker = new DownloadProgressTracker(plan.totalBytes(), plan.totalFiles(), snapshots::add);
        tracker.phase(DownloadProgress.Phase.LIBRARIES, "librerías");
        downloader.downloadLibraries(details, tempDir, tracker);
        tracker.finish();

        DownloadProgress last = snapshots.get(snapshots.size() - 1);
        assertEquals(100, last.percent());
        assertEquals(plan.totalBytes(), last.bytesDone());
        assertEquals(plan.totalFiles(), last.filesDone());
        assertTrue(Files.isRegularFile(tempDir.resolve("libraries/com/example/lib/1.0/lib-1.0.jar")));
    }

    @Test
    void assetPlanDeduplicatesHashesAndIncludesRealSizes() throws Exception {
        byte[] indexJson = """
                {
                  "virtual": false,
                  "objects": {
                    "sounds/a.ogg": { "hash": "%s", "size": 4000 },
                    "sounds/a-alias.ogg": { "hash": "%s", "size": 4000 },
                    "textures/b.png": { "hash": "%s", "size": 1500 }
                  }
                }
                """.formatted("a".repeat(40), "a".repeat(40), "b".repeat(40))
                .getBytes(StandardCharsets.UTF_8);
        AtomicInteger indexRequests = new AtomicInteger();
        server.createContext("/index.json", exchange -> {
            indexRequests.incrementAndGet();
            send(exchange, indexJson, 200);
        });

        JsonNode details = mapper.readTree("""
                {
                  "assetIndex": {
                    "id": "test-index",
                    "url": "%s/index.json",
                    "sha1": "%s"
                  }
                }
                """.formatted(baseUrl, sha1(indexJson)));

        AssetDownloader downloader = new AssetDownloader();
        AssetDownloader.AssetPlan plan = downloader.prepareAssets(details, tempDir);
        assertEquals("test-index", plan.assetIndexId());
        assertEquals(2, plan.totalFiles());
        assertEquals(5500, plan.totalBytes());
        assertEquals(2, plan.objects().size());
        assertEquals(1, indexRequests.get());

        downloader.prepareAssets(details, tempDir);
        assertEquals(1, indexRequests.get(), "The verified index should be reused");
        assertTrue(Files.isRegularFile(tempDir.resolve("assets/indexes/test-index.json")));
    }

    private void serve(String path, byte[] body, int status) {
        server.createContext(path, exchange -> send(exchange, body, status));
    }

    private void send(HttpExchange exchange, byte[] body, int status) throws IOException {
        exchange.getResponseHeaders().add("Content-Type", "application/octet-stream");
        exchange.sendResponseHeaders(status, body.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(body);
        }
    }

    private static String sha1(byte[] bytes) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(bytes));
    }
}
