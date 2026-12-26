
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
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public class LibraryDownloader {

    private final HttpClient httpClient = HttpClient.newHttpClient();

    public void downloadLibraries(JsonNode versionDetails, Path gameDirectory) throws IOException, InterruptedException {

        JsonNode libraries = versionDetails.get("libraries");

        if (libraries == null || !libraries.isArray()) {
            throw new IOException(
                    "Version metadata does not contain libraries"
            );
        }

        Path librariesDirectory = gameDirectory.resolve("libraries");

        String versionId = versionDetails.path("id").asText("unknown");

        Path nativesDirectory = gameDirectory.resolve("versions").resolve(versionId).resolve("natives");

        Files.createDirectories(librariesDirectory);
        Files.createDirectories(nativesDirectory);

        int downloaded = 0;
        int reused = 0;
        int nativesDownloaded = 0;
        int nativesExtracted = 0;

        for (int i = 0; i < libraries.size(); i++) {

            JsonNode library = libraries.get(i);

            if (!isLibraryAllowed(library)) {
                continue;
            }

            // Download the normal Java artifact, if present.
            JsonNode artifact = library.path("downloads").path("artifact");

            if (!artifact.isMissingNode()) {

                boolean wasDownloaded = downloadArtifact(artifact, librariesDirectory);

                if (wasDownloaded) {
                    downloaded++;
                } else {
                    reused++;
                }
            }

            // Select the native classifier for the current OS.
            JsonNode natives = library.path("natives");

            if (natives.isMissingNode()) {
                continue;
            }

            String currentOs = getCurrentOs();

            JsonNode nativeNode = natives.get(currentOs);

            if (nativeNode == null || nativeNode.isMissingNode()) {
                continue;
            }

            String classifier = nativeNode.asText();

            classifier = classifier.replace("${arch}", getNativeArch());

            JsonNode classifiers = library.path("downloads").path("classifiers");

            JsonNode nativeArtifact = classifiers.get(classifier);

            if (nativeArtifact == null || nativeArtifact.isMissingNode()) {

                System.out.println(
                        "Native classifier not found: " + classifier
                );

                continue;
            }

            boolean nativeWasDownloaded = downloadArtifact(nativeArtifact, librariesDirectory);

            if (nativeWasDownloaded) {
                nativesDownloaded++;
            }

            String nativeRelativePath = nativeArtifact.path("path").asText();

            if (nativeRelativePath.isBlank()) {
                throw new IOException("Native artifact has no path: " + classifier);
            }

            Path nativeJar = librariesDirectory.resolve(nativeRelativePath);

            if (!Files.exists(nativeJar)) {
                throw new IOException("Native JAR was not downloaded: " + nativeJar);
            }

            extractNativeLibrary(nativeJar, nativesDirectory, library);

            nativesExtracted++;
        }

        System.out.println("Libraries downloaded: " + downloaded);
        System.out.println("Libraries reused: " + reused);
        System.out.println("Native libraries downloaded: " + nativesDownloaded);
        System.out.println("Native libraries extracted: " + nativesExtracted);
        System.out.println("Natives directory: " + nativesDirectory);
    }

    private boolean downloadArtifact(JsonNode artifact, Path librariesDirectory) throws IOException, InterruptedException {

        String relativePath = artifact.path("path").asText();
        String downloadUrl = artifact.path("url").asText();
        String expectedSha1 = artifact.path("sha1").asText();

        if (relativePath.isBlank() || downloadUrl.isBlank()) {
            return false;
        }

        Path libraryFile = librariesDirectory.resolve(relativePath);

        Files.createDirectories(libraryFile.getParent());

        if (Files.exists(libraryFile)) {

            if (expectedSha1.isBlank() || calculateSha1(libraryFile).equalsIgnoreCase(expectedSha1)) {
                return false;
            }
        }

        Path temporaryFile = libraryFile.resolveSibling(libraryFile.getFileName() + ".download");

        HttpRequest request = HttpRequest.newBuilder().uri(URI.create(downloadUrl)).GET().build();

        HttpResponse<Path> response = httpClient.send(request, HttpResponse.BodyHandlers.ofFile(temporaryFile));

        if (response.statusCode() != 200) {

            Files.deleteIfExists(temporaryFile);

            throw new IOException("Failed to download library: " + relativePath + " HTTP status: " + response.statusCode());
        }

        if (!expectedSha1.isBlank()) {

            String downloadedSha1 = calculateSha1(temporaryFile);

            if (!downloadedSha1.equalsIgnoreCase(expectedSha1)) {

                Files.deleteIfExists(temporaryFile);

                throw new IOException("Library SHA-1 verification failed: " + relativePath);
            }
        }

        Files.move(temporaryFile, libraryFile, StandardCopyOption.REPLACE_EXISTING);

        System.out.println("Downloaded library: " + relativePath);
        return true;
    }

    private void extractNativeLibrary(Path nativeJar, Path nativesDirectory, JsonNode library) throws IOException {

        JsonNode excludes = library.path("extract").path("exclude");

        Path normalizedNativesDirectory = nativesDirectory.toAbsolutePath().normalize();

        try (InputStream input = Files.newInputStream(nativeJar);
             ZipInputStream zipInput = new ZipInputStream(input)) {

            ZipEntry entry;

            while ((entry = zipInput.getNextEntry()) != null) {

                if (entry.isDirectory()) {
                    zipInput.closeEntry();
                    continue;
                }

                String entryName = entry.getName().replace('\\', '/');

                if (entryName.startsWith("META-INF/")) {
                    zipInput.closeEntry();
                    continue;
                }

                boolean excluded = false;

                if (excludes.isArray()) {

                    for (int i = 0; i < excludes.size(); i++) {

                        String excludedPrefix = excludes.get(i).asText();

                        if (entryName.startsWith(excludedPrefix)) {
                            excluded = true;
                            break;
                        }
                    }
                }

                if (excluded) {
                    zipInput.closeEntry();
                    continue;
                }

                Path outputFile = normalizedNativesDirectory.resolve(entryName).normalize();

                // Prevent ZIP path traversal.
                if (!outputFile.startsWith(normalizedNativesDirectory)) {

                    throw new IOException("Unsafe native archive entry: " + entryName);

                }

                Files.createDirectories(outputFile.getParent());

                Files.copy(zipInput, outputFile, StandardCopyOption.REPLACE_EXISTING);

                zipInput.closeEntry();
            }
        }
    }

    private boolean isLibraryAllowed(JsonNode library) {

        JsonNode rules = library.get("rules");

        if (rules == null || !rules.isArray()) {
            return true;
        }

        // Mojang's rules are evaluated in order.
        // Each matching rule overwrites the previous decision.
        boolean allowed = false;

        String currentOs = getCurrentOs();
        String currentArch = System.getProperty("os.arch").toLowerCase(Locale.ROOT);

        String osVersion = System.getProperty("os.version");

        for (int i = 0; i < rules.size(); i++) {

            JsonNode rule = rules.get(i);

            String action = rule.path("action").asText();

            JsonNode osRule = rule.get("os");

            boolean matches = true;

            if (osRule != null) {

                String ruleOs = osRule.path("name").asText();

                if (!ruleOs.isBlank() && !ruleOs.equals(currentOs)) {
                    matches = false;
                }

                String ruleArch = osRule.path("arch").asText();

                if (!ruleArch.isBlank() && !ruleArch.equals(currentArch)) {
                    matches = false;
                }

                String versionRegex = osRule.path("version").asText();

                if (!versionRegex.isBlank()) {

                    if (!osVersion.matches(versionRegex)) {
                        matches = false;
                    }
                }
            }

            // Features may be required by some metadata.
            // Elipse currently does not enable optional launcher features.
            JsonNode features = rule.get("features");

            if (features != null && features.size() > 0) {
                matches = false;
            }

            if (matches) {
                allowed = action.equals("allow");
            }
        }

        return allowed;
    }

    private String getCurrentOs() {

        String os = System.getProperty("os.name").toLowerCase(Locale.ROOT);

        if (os.contains("win")) {
            return "windows";
        }

        if (os.contains("mac")) {
            return "osx";
        }

        return "linux";
    }

    private String getNativeArch() {

        String arch = System.getProperty("os.arch").toLowerCase(Locale.ROOT);

        if (arch.contains("64") || arch.equals("aarch64") || arch.equals("arm64")) {
            return "64";
        }

        return "32";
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

            throw new IllegalStateException("SHA-1 is not available", e);
        }
    }
}
