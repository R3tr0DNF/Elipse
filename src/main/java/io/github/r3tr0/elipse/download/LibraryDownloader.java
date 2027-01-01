
package io.github.r3tr0.elipse.download;

import com.fasterxml.jackson.databind.JsonNode;

import io.github.r3tr0.elipse.rules.RuleEvaluator;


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
import java.util.Map;

public class LibraryDownloader {

    private final HttpClient httpClient = HttpClient.newHttpClient();


    public record LibraryPlan(long totalBytes, int totalFiles) {
    }

    /**
     * Estimates the real byte and file totals for the libraries that will be downloaded or
     * verified on this machine, mirroring the rules used by {@link #downloadLibraries}.
     */
    public LibraryPlan planLibraries(JsonNode versionDetails) throws IOException {
        JsonNode libraries = versionDetails.get("libraries");

        if (libraries == null || !libraries.isArray()) {
            throw new IOException("Version metadata does not contain libraries");
        }

        long totalBytes = 0;
        int totalFiles = 0;

        for (int i = 0; i < libraries.size(); i++) {
            JsonNode library = libraries.get(i);

            if (!isLibraryAllowed(library)) {
                continue;
            }

            JsonNode artifact = library.path("downloads").path("artifact");

            if (!artifact.isMissingNode()) {
                if (hasDownloadableUrl(artifact)) {
                    totalBytes += artifact.path("size").asLong(0);
                    totalFiles++;
                }
            } else if (library.has("name")) {
                String libraryName = library.path("name").asText();
                String[] rawParts = libraryName.split(":");
                String artifactName = rawParts.length > 1 ? rawParts[1] : "";
                boolean hasNativeClassifiers = library.has("natives");

                if (!libraryName.isBlank()
                        && !(hasNativeClassifiers && artifactName.endsWith("-platform"))
                        && rawParts.length >= 3 && rawParts.length <= 4) {
                    totalFiles++;
                }
            }

            JsonNode natives = library.path("natives");

            if (natives.isMissingNode()) {
                continue;
            }

            JsonNode nativeNode = natives.get(getCurrentOs());

            if (nativeNode == null || nativeNode.isMissingNode()) {
                continue;
            }

            String classifier = nativeNode.asText().replace("${arch}", getNativeArch());
            JsonNode nativeArtifact = library.path("downloads").path("classifiers").get(classifier);

            if (nativeArtifact != null && !nativeArtifact.isMissingNode()) {
                if (hasDownloadableUrl(nativeArtifact)) {
                    totalBytes += nativeArtifact.path("size").asLong(0);
                    totalFiles++;
                }
            } else if (!library.path("name").asText().isBlank()) {
                totalFiles++;
            }
        }

        return new LibraryPlan(totalBytes, totalFiles);
    }

    private boolean hasDownloadableUrl(JsonNode artifact) {
        return !artifact.path("path").asText().isBlank() && !artifact.path("url").asText().isBlank();
    }

    public void downloadLibraries(JsonNode versionDetails, Path gameDirectory) throws IOException, InterruptedException {
        downloadLibraries(versionDetails, gameDirectory, DownloadReporter.NOOP);
    }

    public void downloadLibraries(JsonNode versionDetails, Path gameDirectory, DownloadReporter reporter)
            throws IOException, InterruptedException {

        DownloadReporter progress = reporter == null ? DownloadReporter.NOOP : reporter;

        JsonNode libraries = versionDetails.get("libraries");

        if (libraries == null || !libraries.isArray()) {
            throw new IOException("Version metadata does not contain libraries");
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

            boolean wasDownloaded = false;

            if (!artifact.isMissingNode()) {

                wasDownloaded = downloadArtifact(artifact, librariesDirectory, progress);

            } else if (library.has("name")) {

                String libraryName = library.path("name").asText();
                String artifactName = libraryName.split(":")[1];

                boolean hasNativeClassifiers = library.has("natives");

                // Some legacy platform libraries only provide native classifier JARs.
                if (hasNativeClassifiers && artifactName.endsWith("-platform")) {

                    System.out.println("Skipping legacy main artifact for native-only library: " + libraryName);

                } else {

                    wasDownloaded = downloadLegacyLibrary(library, librariesDirectory, progress);
                }
            }

            if (wasDownloaded) {
                downloaded++;
            } else if (!artifact.isMissingNode() || library.has("name")) {
                reused++;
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

            Path nativeJar;

            if (nativeArtifact != null && !nativeArtifact.isMissingNode()) {

                boolean nativeWasDownloaded = downloadArtifact(nativeArtifact, librariesDirectory, progress);

                if (nativeWasDownloaded) {
                    nativesDownloaded++;
                }

                String nativeRelativePath = nativeArtifact.path("path").asText();

                if (nativeRelativePath.isBlank()) {
                    throw new IOException("Native artifact has no path: " + classifier);
                }

                nativeJar = librariesDirectory.resolve(nativeRelativePath);

            } else {

                System.out.println("Using legacy native classifier: " + classifier);

                nativeJar = downloadLegacyNative(library, classifier, librariesDirectory, progress);

                nativesDownloaded++;
            }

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


    private boolean downloadLegacyLibrary(JsonNode library, Path librariesDirectory, DownloadReporter reporter) throws IOException, InterruptedException {

        String libraryName = library.path("name").asText();

        if (libraryName.isBlank()){
            return false;
        }

        String extension = "jar";

        if (libraryName.contains("@")) {
            String[] parts = libraryName.split("@", 2);
            libraryName = parts[0];
            extension = parts[1];
        }

        String[] parts = libraryName.split(":");

        if (parts.length < 3 || parts.length > 4) {
            throw new IOException("Invalid legacy library coordinates: " + libraryName);
        }

        String group = parts[0];
        String artifact = parts[1];
        String version = parts[2];

        String classifier = parts.length == 4 ? "-" + parts[3] : "";

        String groupPath = group.replace(".", "/");

        String relativePath = groupPath + "/" + artifact + "/" + version + "/" +artifact + "-" + version + classifier + "." + extension;

        String repository = library.path("url").asText("https://libraries.minecraft.net/");

        if (!repository.endsWith("/")) {
            repository += "/";
        }

        String downloadUrl = repository + relativePath;

        return downloadLegacyArtifact(relativePath, downloadUrl, librariesDirectory, reporter);
    }

    private boolean downloadLegacyArtifact(String relativePath, String downloadUrl, Path librariesDirectory, DownloadReporter reporter) throws IOException, InterruptedException {
        Path libraryFile = resolveSafePath(librariesDirectory, relativePath);

        Files.createDirectories(libraryFile.getParent());

        if (Files.exists(libraryFile)) {
            reporter.fileCompleted();
            return false;
        }

        Path temporaryFile =  libraryFile.resolveSibling(libraryFile.getFileName() + ".download");

        HttpRequest request = HttpRequest.newBuilder().uri(URI.create(downloadUrl)).GET().build();

        HttpResponse<InputStream> response = httpClient.send(request, HttpResponse.BodyHandlers.ofInputStream());

        HttpDownloadSupport.writeResponseToFile(
                response,
                temporaryFile,
                "Failed to download legacy library: " + relativePath + " HTTP status: ",
                reporter
        );

        Files.move(temporaryFile, libraryFile, StandardCopyOption.REPLACE_EXISTING);
        reporter.fileCompleted();

        System.out.println("Download legacy library: " + relativePath);

        return true;
    }

    private Path downloadLegacyNative(JsonNode library, String classifier, Path librariesDirectory, DownloadReporter reporter) throws IOException, InterruptedException {

        String libraryName = library.path("name").asText();

        if (libraryName.isBlank()) {
            throw new IOException("Legacy native library has no name.");
        }


        String[] parts = libraryName.split("@", 2);
        String extension = parts.length == 2 ? parts[1] : "jar";

        String[] coordinates = parts[0].split(":");

        if (coordinates.length < 3 || coordinates.length > 4) {
            throw new IOException("Invalid legacy native coordinates: " + libraryName);
        }

        String group = coordinates[0];
        String artifact = coordinates[1];
        String version = coordinates[2];

        String groupPath = group.replace(".", "/");

        String relativePath = groupPath + "/" + artifact + "/" + version + "/" + artifact + "-" + version + "-" + classifier + "." + extension;

        String repository = library.path("url").asText("https://libraries.minecraft.net/");

        if (!repository.endsWith("/")) {
            repository += "/";
        }

        String downloadUrl = repository + relativePath;

        downloadLegacyArtifact(relativePath, downloadUrl, librariesDirectory, reporter);

        return librariesDirectory.resolve(relativePath);
    }

    private boolean downloadArtifact(JsonNode artifact, Path librariesDirectory, DownloadReporter reporter) throws IOException, InterruptedException {

        String relativePath = artifact.path("path").asText();
        String downloadUrl = artifact.path("url").asText();
        String expectedSha1 = artifact.path("sha1").asText();
        long expectedSize = artifact.path("size").asLong(0);

        if (relativePath.isBlank() || downloadUrl.isBlank()) {
            return false;
        }

        Path libraryFile = resolveSafePath(librariesDirectory, relativePath);

        Files.createDirectories(libraryFile.getParent());

        if (Files.exists(libraryFile)) {

            if (expectedSha1.isBlank() || calculateSha1(libraryFile).equalsIgnoreCase(expectedSha1)) {
                reporter.bytes(expectedSize);
                reporter.fileCompleted();
                return false;
            }
        }

        Path temporaryFile = libraryFile.resolveSibling(libraryFile.getFileName() + ".download");

        HttpRequest request = HttpRequest.newBuilder().uri(URI.create(downloadUrl)).GET().build();

        HttpResponse<InputStream> response = httpClient.send(request, HttpResponse.BodyHandlers.ofInputStream());

        HttpDownloadSupport.writeResponseToFile(
                response,
                temporaryFile,
                "Failed to download library: " + relativePath + " HTTP status: ",
                reporter
        );

        if (!expectedSha1.isBlank()) {

            String downloadedSha1 = calculateSha1(temporaryFile);

            if (!downloadedSha1.equalsIgnoreCase(expectedSha1)) {

                Files.deleteIfExists(temporaryFile);

                throw new IOException("Library SHA-1 verification failed: " + relativePath);
            }
        }

        Files.move(temporaryFile, libraryFile, StandardCopyOption.REPLACE_EXISTING);
        reporter.fileCompleted();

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
        return RuleEvaluator.isAllowed(
                library.get("rules"),
                Map.of()
        );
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

    private Path resolveSafePath(Path baseDirectory, String relativePath) throws IOException {
        Path normalizedBase = baseDirectory.toAbsolutePath().normalize();
        Path resolvedPath = normalizedBase.resolve(relativePath).normalize();

        if (!resolvedPath.startsWith(normalizedBase)) {
            throw new IOException("Unsafe library path: " + relativePath);
        }

        return resolvedPath;
    }
}
