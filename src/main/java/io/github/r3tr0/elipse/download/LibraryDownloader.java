package io.github.r3tr0.elipse.download;
import com.fasterxml.jackson.databind.JsonNode;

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
import java.util.Locale;


public class LibraryDownloader {

    private final HttpClient httpClient = HttpClient.newHttpClient();

    public void downloadLibraries(JsonNode versionDetails, Path gameDirectory) throws IOException,InterruptedException {
        JsonNode libraries = versionDetails.get("libraries");

        if (libraries == null || !libraries.isArray()){
            throw new IOException("Version metadata does not contain libraries");
        }

        Path librariesDirectory = gameDirectory.resolve("libraries");

        Files.createDirectories(librariesDirectory);

        int downloaded = 0;
        int skipped = 0;

        for (int i = 0; i < libraries.size(); i++){
            JsonNode library = libraries.get(i);

            if(!isLibraryAllowed(library)){
                skipped++;
                continue;
            }

            JsonNode artifact = library.path("downloads").path("artifact");

            if (artifact.isMissingNode()){
                continue;
            }

            String relativePath = artifact.get("path").asText();
            String downloadUrl = artifact.get("url").asText();
            String expectedSha1 = artifact.get("sha1").asText();

            Path libraryFile = librariesDirectory.resolve(relativePath);

            Files.createDirectories(libraryFile.getParent());

            if (Files.exists(libraryFile)) {
                String existingSha1 = calculateSha1(libraryFile);

                if (existingSha1.equalsIgnoreCase(expectedSha1)) {
                    skipped++;
                    continue;
                }
            }

            Path temporaryFile = libraryFile.resolveSibling(libraryFile.getFileName() + ".download");

            HttpRequest request = HttpRequest.newBuilder().uri(URI.create(downloadUrl)).GET().build();

            HttpResponse<Path> response = httpClient.send(request, HttpResponse.BodyHandlers.ofFile(temporaryFile));

            if (response.statusCode() != 200){
                Files.deleteIfExists(temporaryFile);

                throw new IOException("Failed to downliad library: " + relativePath + " HTTP status: " + response.statusCode());
            }

            String downloadedSha1 = calculateSha1(temporaryFile);

            if (!downloadedSha1.equalsIgnoreCase(expectedSha1)) {
                Files.deleteIfExists(temporaryFile);

                throw new IOException("Library Sha1 verification failed: " + relativePath);
            }

            Files.move(temporaryFile, libraryFile, StandardCopyOption.REPLACE_EXISTING);

            downloaded++;

            System.out.println("Downloaded library: " + relativePath);
        }

        System.out.println("Libraries downloaded: " + downloaded);
        System.out.println("Libraries reused/skipped: " + skipped);
    }

    private boolean isLibraryAllowed(JsonNode library){
        JsonNode rules = library.get("rules");

        if(rules == null || !rules.isArray()){
            return true;
        }

        boolean allowed = false;

        String currentOs = getCurrentOs();

        for (JsonNode rule : rules){
            String action = rule.path("action").asText();

            JsonNode osRule = rule.get("os");

            if(osRule == null){
                allowed = action.equals("allow");
                continue;
            }

            String ruleOs = osRule.path("name").asText();

            if (ruleOs.equals(currentOs)){
                allowed = action.equals("allow");
            }
        }
        return allowed;
    }

    private String getCurrentOs() {
        String os = System.getProperty("os.name").toLowerCase(Locale.ROOT);

        if(os.contains("win")){
            return "windows";
        }

        if(os.contains("mac")){
            return "osx";
        }

        return "linux";
    }

    private String calculateSha1(Path file) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-1");

            try(InputStream inputStream = Files.newInputStream(file)) {

                byte[] buffer = new byte[8192];
                int bytesRead;

                while ((bytesRead = inputStream.read(buffer)) != -1) {
                    digest.update(buffer, 0, bytesRead);
                }
            }
            return HexFormat.of().formatHex(digest.digest());
        }catch (NoSuchAlgorithmException e){
            throw new IllegalStateException("SHA-1 is not available", e);
        }
    }
}
