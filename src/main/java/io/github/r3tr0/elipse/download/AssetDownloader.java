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
import java.util.HexFormat;


public class AssetDownloader {
    private HttpClient httpClient = HttpClient.newHttpClient();
    private final ObjectMapper mapper = new ObjectMapper();

    public void downloadAssets(JsonNode versionDetails, Path gameDirectory) throws IOException, InterruptedException {
        JsonNode assetIndex = versionDetails.get("assetIndex");

        if (assetIndex == null){
            throw new IOException("Version metadata does not contain assetIndex.");
        }

        String assetIndexId = assetIndex.get("id").asText();
        String assetIndexUrl = assetIndex.get("url").asText();
        String expectedIndexSha1 = assetIndex.get("sha1").asText();

        Path assetsDirectory = gameDirectory.resolve("assets");
        Path indexesDirectory = assetsDirectory.resolve("indexes");
        Path objectsDirectory = assetsDirectory.resolve("objects");

        Files.createDirectories(indexesDirectory);
        Files.createDirectories(objectsDirectory);

        Path indexFile = indexesDirectory.resolve(assetIndexId + ".json");

        downloadFile(assetIndexUrl, indexFile, expectedIndexSha1);

        JsonNode indexJson = mapper.readTree(indexFile.toFile());
        JsonNode objects = indexJson.get("objects");

        if (objects == null) {
            throw new IOException("Asset index does not contain objects");
        }

        int downloaded = 0;
        int skipped = 0;

        var objectNames = objects.fieldNames();

        while (objectNames.hasNext()){
            String objectName = objectNames.next();

            JsonNode object = objects.get(objectName);
            String hash = object.get("hash").asText();

            String relativePath = hash.substring(0, 2) + "/" + hash;

            Path objectFile = objectsDirectory.resolve(relativePath);

            String objectUrl = "https://resources.download.minecraft.net/" + relativePath;

            if (Files.exists(objectFile)) {
                String existingSha1 = calculateSha1(objectFile);

                if (existingSha1.equalsIgnoreCase(hash)) {
                    skipped++;
                    continue;
                }
            }

            Files.createDirectories(objectFile.getParent());

            downloadFile(objectUrl, objectFile, hash);

            downloaded++;

            System.out.println("Downloaded asset: " + objectName);

        }

        System.out.println("Assets downloaded: " + downloaded);
        System.out.println("Assets reused/skipped: " + skipped);

        }

    private void downloadFile(String url, Path destination, String expectedSha1) throws IOException, InterruptedException{
        if(Files.exists(destination)) {
            String existingSha1 = calculateSha1(destination);

            if(existingSha1.equalsIgnoreCase(expectedSha1)){
                return;
            }
        }

        Path temporaryFile = destination.resolveSibling(destination.getFileName() + ".download");

        HttpRequest request = HttpRequest.newBuilder().uri(URI.create(url)).GET().build();

        HttpResponse<Path> response = httpClient.send(request, HttpResponse.BodyHandlers.ofFile(temporaryFile));

        if (response.statusCode() != 200) {
            Files.deleteIfExists(temporaryFile);

            throw new IOException("Failed to download asset: " + url + "HTTP status: " + response.statusCode());
        }

        String downloadedSha1 = calculateSha1(temporaryFile);

        if(!downloadedSha1.equalsIgnoreCase(expectedSha1)) {
            Files.deleteIfExists(temporaryFile);

            throw new IOException("Asset SHA-1 verification failed:" + destination);
        }

        Files.move(temporaryFile , destination, StandardCopyOption.REPLACE_EXISTING);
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
}
