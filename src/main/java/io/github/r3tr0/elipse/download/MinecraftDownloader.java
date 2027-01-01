package io.github.r3tr0.elipse.download;

import com.fasterxml.jackson.databind.JsonNode;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;


public class MinecraftDownloader {
    private final HttpClient httpClient = HttpClient.newHttpClient();

    public Path downloadClient(JsonNode versionDetails, Path gameDirectory) throws IOException, InterruptedException {
        return downloadClient(versionDetails, gameDirectory, DownloadReporter.NOOP);
    }

    public Path downloadClient(JsonNode versionDetails, Path gameDirectory, DownloadReporter reporter)
            throws IOException, InterruptedException {

        DownloadReporter progress = reporter == null ? DownloadReporter.NOOP : reporter;

        String versionId = versionDetails.path("id").asText();

        JsonNode clientInfo = versionDetails.path("downloads").path("client");

        if (clientInfo.isMissingNode()){
            clientInfo = versionDetails.path("mainJar").path("downloads").path("artifact");
        }

        if (clientInfo.isMissingNode() || !clientInfo.has("url")) {
            throw new IOException(
                    "Version metadata does not contain a valid client download URL."
            );
        }

        String downloadUrl = clientInfo.path("url").asText();

        String expectedSha1 = clientInfo.has("sha1") ? clientInfo.path("sha1").asText() : null;
        long expectedSize = clientInfo.path("size").asLong(0);

        Path versionsDirectory = gameDirectory.resolve("versions").toAbsolutePath().normalize();

        Path versionDirectory = versionsDirectory.resolve(versionId).normalize();

        if (!versionDirectory.startsWith(versionsDirectory)) {
            throw new IOException("Invalid Minecraft version ID: " + versionId);
        }

        Files.createDirectories(versionDirectory);

        Path clientJar = versionDirectory.resolve(versionId + ".jar");
        Path temporaryFile = versionDirectory.resolve(versionId + ".jar.download");

        if (Files.exists(clientJar)){
            String existingSha1 = calculateSha1(clientJar);

            if (expectedSha1 == null || existingSha1.equalsIgnoreCase(expectedSha1)){
                System.out.println("Minecraft client already downloaded.");
                progress.bytes(expectedSize);
                progress.fileCompleted();
                return clientJar;
            }

            System.out.println("Existing client is invalid. Downloading again...");
        }

        System.out.println("Downloading Minecraft client: " + versionId);

        HttpRequest request = HttpRequest.newBuilder().uri(URI.create(downloadUrl)).GET().build();

        HttpResponse<InputStream> response = httpClient.send(request, HttpResponse.BodyHandlers.ofInputStream());

        HttpDownloadSupport.writeResponseToFile(
                response,
                temporaryFile,
                "Failed to download Minecraft client. Http status: ",
                progress
        );

        if(expectedSha1 != null){

               String downloadedSha1 = calculateSha1(temporaryFile);

               if(!downloadedSha1.equalsIgnoreCase(expectedSha1)){
                   Files.deleteIfExists(temporaryFile);

                   throw new IOException("Minecraft client SHA-1 verification failed");
               }
         }

        Files.move(temporaryFile, clientJar, StandardCopyOption.REPLACE_EXISTING);
        progress.fileCompleted();

        System.out.println("Minecraft client downloaded successfully");
        System.out.println("Client path: " + clientJar);

        return clientJar;
    }

    private String calculateSha1(Path file) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-1");

            try (InputStream inputStream = Files.newInputStream(file)) {
                byte [] buffer = new byte[8192];
                int bytesRead;

                while ((bytesRead = inputStream.read(buffer)) != -1){
                    digest.update(buffer, 0, bytesRead);
                }
            }

            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e){
            throw new IllegalStateException("SHA-1 is not available", e);
        }
    }
}
