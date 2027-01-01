package io.github.r3tr0.elipse.download;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;


public class AssetDownloader {
    private final HttpClient httpClient = HttpClient.newHttpClient();
    private final ObjectMapper mapper = new ObjectMapper();

    public record AssetObject(String name, String hash, long size) {
    }

    public record AssetPlan(
            String assetIndexId,
            List<AssetObject> objects,
            boolean virtual,
            boolean mapToResources,
            long totalBytes,
            int totalFiles
    ) {
    }

    public void downloadAssets(JsonNode versionDetails, Path gameDirectory) throws IOException, InterruptedException {
        downloadAssets(versionDetails, gameDirectory, DownloadReporter.NOOP);
    }

    public void downloadAssets(JsonNode versionDetails, Path gameDirectory, DownloadReporter reporter)
            throws IOException, InterruptedException {
        AssetPlan plan = prepareAssets(versionDetails, gameDirectory);
        downloadAssets(plan, gameDirectory, reporter);
    }

    /**
     * Downloads/verifies the asset index and builds the real plan of unique asset objects.
     * The returned totals are the reference used for progress calculation.
     */
    public AssetPlan prepareAssets(JsonNode versionDetails, Path gameDirectory)
            throws IOException, InterruptedException {
        JsonNode assetIndex = versionDetails.get("assetIndex");

        if (assetIndex == null || assetIndex.get("id") == null || !assetIndex.hasNonNull("url")) {
            throw new IOException(
                    "This Minecraft version uses a legacy asset format " + "that Elipse does not currently support. " + "Asset installation requires a valid assetIndex " + "with an ID and download URL."
            );
        }

        String assetIndexId = assetIndex.get("id").asText();
        validateAssetIndexId(assetIndexId);

        if (assetIndex.get("url") == null) {
            throw new IOException(
                    "Asset index metadata does not contain a download URL."
            );
        }

        String assetIndexUrl = assetIndex.get("url").asText();
        String expectedIndexSha1 = assetIndex.has("sha1") ? assetIndex.get("sha1").asText() : null;

        Path assetsDirectory = gameDirectory.resolve("assets");
        Path indexesDirectory = assetsDirectory.resolve("indexes");
        Path objectsDirectory = assetsDirectory.resolve("objects");

        Files.createDirectories(indexesDirectory);
        Files.createDirectories(objectsDirectory);

        Path indexFile = resolveSafePath(indexesDirectory, assetIndexId + ".json");

        downloadFile(assetIndexUrl, indexFile, expectedIndexSha1, DownloadReporter.NOOP);
        System.out.println("Asset index ready: " + assetIndexId);

        JsonNode indexJson = mapper.readTree(indexFile.toFile());
        JsonNode objects = indexJson.get("objects");

        if (objects == null) {
            throw new IOException("Asset index does not contain objects");
        }

        Map<String, AssetObject> uniqueObjects = new LinkedHashMap<>();
        long totalBytes = 0;

        var objectNames = objects.fieldNames();
        while (objectNames.hasNext()) {
            String objectName = objectNames.next();
            JsonNode object = objects.get(objectName);
            String hash = object.path("hash").asText();
            validateAssetHash(hash);

            if (uniqueObjects.containsKey(hash)) {
                continue;
            }

            long size = object.path("size").asLong(0);
            totalBytes += size;
            uniqueObjects.put(hash, new AssetObject(objectName, hash, size));
        }

        return new AssetPlan(
                assetIndexId,
                List.copyOf(new ArrayList<>(uniqueObjects.values())),
                indexJson.path("virtual").asBoolean(false),
                indexJson.path("map_to_resources").asBoolean(false),
                totalBytes,
                uniqueObjects.size()
        );
    }

    public void downloadAssets(AssetPlan plan, Path gameDirectory, DownloadReporter reporter)
            throws IOException, InterruptedException {
        DownloadReporter progress = reporter == null ? DownloadReporter.NOOP : reporter;

        Path assetsDirectory = gameDirectory.resolve("assets");
        Path indexesDirectory = assetsDirectory.resolve("indexes");
        Path objectsDirectory = assetsDirectory.resolve("objects");

        Files.createDirectories(indexesDirectory);
        Files.createDirectories(objectsDirectory);

        int downloaded = 0;
        int skipped = 0;

        for (AssetObject object : plan.objects()) {
            String hash = object.hash();
            String relativePath = hash.substring(0, 2) + "/" + hash;
            Path objectFile = resolveSafePath(objectsDirectory, relativePath);
            String objectUrl = "https://resources.download.minecraft.net/" + relativePath;

            if (Files.exists(objectFile)) {
                String existingSha1 = calculateSha1(objectFile);

                if (existingSha1.equalsIgnoreCase(hash)) {
                    skipped++;
                    progress.bytes(object.size());
                    progress.fileCompleted();
                    continue;
                }
            }

            Files.createDirectories(objectFile.getParent());
            downloadFile(objectUrl, objectFile, hash, progress);
            downloaded++;
            progress.fileCompleted();

            System.out.println("Downloaded asset: " + object.name());
        }

        Path indexFile = resolveSafePath(indexesDirectory, plan.assetIndexId() + ".json");
        JsonNode indexJson = mapper.readTree(indexFile.toFile());
        JsonNode objects = indexJson.get("objects");

        if (objects == null) {
            throw new IOException("Asset index does not contain objects");
        }

        if (plan.virtual()) {
            createVirtualAssets(objects, objectsDirectory, assetsDirectory, plan.assetIndexId());
        }

        if (plan.mapToResources()) {
            createResourcesDirectory(objects, objectsDirectory, gameDirectory);
        }

        System.out.println("Assets downloaded: " + downloaded);
        System.out.println("Assets reused/skipped: " + skipped);
    }

    private void downloadFile(String url, Path destination, String expectedSha1, DownloadReporter reporter)
            throws IOException, InterruptedException {

        if (Files.exists(destination)) {

            if (expectedSha1 == null) {
                return;
            }

            String existingSha1 = calculateSha1(destination);

            if (existingSha1.equalsIgnoreCase(expectedSha1)) {
                return;
            }
        }

        Path temporaryFile = destination.resolveSibling(destination.getFileName() + ".download");

        HttpRequest request = HttpRequest.newBuilder().uri(URI.create(url)).GET().build();

        HttpResponse<InputStream> response = httpClient.send(request, HttpResponse.BodyHandlers.ofInputStream());

        HttpDownloadSupport.writeResponseToFile(
                response,
                temporaryFile,
                "Failed to download asset: " + url + " HTTP status: ",
                reporter
        );

        if (expectedSha1 != null) {
            String downloadedSha1 = calculateSha1(temporaryFile);

            if (!downloadedSha1.equalsIgnoreCase(expectedSha1)) {
                Files.deleteIfExists(temporaryFile);

                throw new IOException("Asset SHA-1 verification failed: " + destination);
            }
        }

        Files.move(temporaryFile, destination, StandardCopyOption.REPLACE_EXISTING);
    }

    private String calculateSha1(Path file) throws IOException {

        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-1");
            try (InputStream inputStream = Files.newInputStream(file)) {

                byte[] buffer = new byte[8192];
                int bytesRead;

                while ((bytesRead = inputStream.read(buffer)) != -1) {
                    digest.update(buffer, 0, bytesRead);
                }
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-1 is not avaliable.", e);
        }
    }

    private void createVirtualAssets(JsonNode objects, Path objectsDirectory, Path assetsDirectory, String assetIndexId) throws IOException {
        Path virtualBaseDirectory = resolveSafePath(assetsDirectory, "virtual");

        Path virtualDirectory = resolveSafePath(virtualBaseDirectory, assetIndexId);

        Files.createDirectories(virtualDirectory);

        var objectNames = objects.fieldNames();

        while (objectNames.hasNext()){
            String objectName = objectNames.next();

            JsonNode object = objects.get(objectName);
            String hash = object.path("hash").asText();

            validateAssetHash(hash);

            if (hash.length() < 2) {
                throw new IOException("Invalid asset hash: " + hash);
            }

            Path source = resolveSafePath(objectsDirectory, hash.substring(0, 2) + "/" + hash);

            Path destination = resolveSafePath(virtualDirectory, objectName);

            if (!destination.startsWith(virtualDirectory)) {
                throw new IOException("Invalid asset path: " + objectName);
            }

            if (!Files.exists(source)) {
                throw new IOException("Asset object does not exist: " + source);
            }

            Files.createDirectories(destination.getParent());

            if (!Files.exists(destination) || !calculateSha1(destination).equalsIgnoreCase(hash)) {
                Files.copy(source, destination, StandardCopyOption.REPLACE_EXISTING);
            }
        }
    }

    private void createResourcesDirectory(JsonNode objects, Path objectsDirectory, Path gameDirectory) throws IOException {

        Path resourcesDirectory = gameDirectory.resolve("resources").normalize();
        Files.createDirectories(resourcesDirectory);

        var objectNames = objects.fieldNames();

        while (objectNames.hasNext()){
            String objectName = objectNames.next();

            JsonNode object = objects.get(objectName);
            String hash = object.path("hash").asText();

            validateAssetHash(hash);

            if (hash.length() < 2) {
                throw new IOException("Invalid asset hash: " + hash);
            }

            Path source = resolveSafePath(objectsDirectory, hash.substring(0, 2) + "/" + hash);

            Path destination = resolveSafePath(resourcesDirectory, objectName);

            if (!Files.exists(source)) {
                throw new IOException("Asset object does not exist: " + source);
            }

            Files.createDirectories(destination.getParent());

            if (!Files.exists(destination)) {
                Files.copy(source, destination);
            }
        }
    }

    private Path resolveSafePath(Path baseDirectory, String relativePath) throws IOException {

        Path normalizedBase = baseDirectory.toAbsolutePath().normalize();
        Path resolvedPath = normalizedBase.resolve(relativePath).normalize();

        if (!resolvedPath.startsWith(normalizedBase)) {
            throw new IOException("Unsafe asset path: " + relativePath);
        }

        return resolvedPath;
    }

    private void validateAssetIndexId(String assetIndexId) throws IOException {

        if (assetIndexId == null || !assetIndexId.matches("[a-zA-Z0-9._-]+") || assetIndexId.equals(".") || assetIndexId.equals("..")) {

            throw new IOException("Invalid asset index ID: " + assetIndexId);
        }
    }

    private void validateAssetHash(String hash) throws IOException {

        if (hash == null || !hash.matches("[a-fA-F0-9]{40}")) {
            throw new IOException("Invalid asset SHA-1 hash: " + hash);
        }
    }
}
