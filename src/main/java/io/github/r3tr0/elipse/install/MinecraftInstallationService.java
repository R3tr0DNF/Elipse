package io.github.r3tr0.elipse.install;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.github.r3tr0.elipse.download.AssetDownloader;
import io.github.r3tr0.elipse.download.DownloadProgress;
import io.github.r3tr0.elipse.download.DownloadProgressListener;
import io.github.r3tr0.elipse.download.DownloadProgressTracker;
import io.github.r3tr0.elipse.download.LibraryDownloader;
import io.github.r3tr0.elipse.download.MinecraftDownloader;
import io.github.r3tr0.elipse.game.GameDirectoryService;
import io.github.r3tr0.elipse.version.MinecraftVersion;
import io.github.r3tr0.elipse.version.VersionManifestService;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public class MinecraftInstallationService {

    private final VersionManifestService versionService = new VersionManifestService();

    private final GameDirectoryService gameDirectoryService = new GameDirectoryService();

    private final MinecraftDownloader downloader = new MinecraftDownloader();

    private final ObjectMapper mapper = new ObjectMapper();

    private final LibraryDownloader libraryDownloader = new LibraryDownloader();

    private final AssetDownloader assetDownloader = new AssetDownloader();

    public Path installLatestRelease() throws IOException, InterruptedException {
        return installVersion("latest");
    }

    public Path installVersion(String versionId) throws IOException, InterruptedException {
        return installVersion(versionId, DownloadProgressListener.NOOP);
    }

    public Path installVersion(String versionId, DownloadProgressListener listener)
            throws IOException, InterruptedException {
        DownloadProgressListener progressListener = listener == null ? DownloadProgressListener.NOOP : listener;

        progressListener.onProgress(DownloadProgress.metadata("Consultando el catálogo de versiones…"));

        List<MinecraftVersion> versions;

        if (versionId.equalsIgnoreCase("latest")) {
            versions = versionService.getReleaseVersions();
        } else {
            versions = versionService.getVersions();
        }

        if (versions.isEmpty()) {
            throw new IOException("No Minecraft versions found.");
        }

        MinecraftVersion selectedVersion = null;

        if (versionId.equalsIgnoreCase("latest")) {
            selectedVersion = versions.get(0);
        } else {
            for (int i = 0; i < versions.size(); i++) {
                MinecraftVersion version = versions.get(i);

                if (version.getId().equals(versionId)) {
                    selectedVersion = version;
                    break;
                }
            }
        }

        if (selectedVersion == null) {
            throw new IOException("Minecraft version not found: " + versionId);
        }

        System.out.println("Installing Minecraft: " + selectedVersion.getId());

        progressListener.onProgress(DownloadProgress.metadata("Obteniendo metadatos de Minecraft " + selectedVersion.getId() + "…"));

        JsonNode details = versionService.getVersionDetails(selectedVersion);

        JsonNode assetIndex = details.get("assetIndex");

        if (assetIndex == null || !assetIndex.isObject() || !assetIndex.hasNonNull("id") || !assetIndex.hasNonNull("url")) {
            throw new IOException("Minecraft version " + selectedVersion.getId() + " uses an unsupported legacy asset format. " + "Elipse requires a valid assetIndex with an ID and URL.");
        }

        Path gameDirectory = gameDirectoryService.initialize();

        Path versionDirectory = gameDirectory.resolve("versions").resolve(selectedVersion.getId());

        Files.createDirectories(versionDirectory);

        Path versionJson = versionDirectory.resolve(selectedVersion.getId() + ".json");

        mapper.writerWithDefaultPrettyPrinter().writeValue(versionJson.toFile(), details);

        System.out.println("Version metadata saved:");
        System.out.println(versionJson);

        progressListener.onProgress(DownloadProgress.metadata("Preparando índice de recursos de Minecraft " + selectedVersion.getId() + "…"));

        AssetDownloader.AssetPlan assetPlan = assetDownloader.prepareAssets(details, gameDirectory);
        LibraryDownloader.LibraryPlan libraryPlan = libraryDownloader.planLibraries(details);

        long clientSize = clientSize(details);
        long totalBytes = clientSize + libraryPlan.totalBytes() + assetPlan.totalBytes();
        int totalFiles = 1 + libraryPlan.totalFiles() + assetPlan.totalFiles();

        DownloadProgressTracker tracker = new DownloadProgressTracker(totalBytes, totalFiles, progressListener);
        tracker.phase(DownloadProgress.Phase.CLIENT, "Cliente de Minecraft " + selectedVersion.getId());

        Path clientJar = downloader.downloadClient(details, gameDirectory, tracker);

        tracker.phase(DownloadProgress.Phase.LIBRARIES, "Librerías de Minecraft " + selectedVersion.getId());
        libraryDownloader.downloadLibraries(details, gameDirectory, tracker);

        tracker.phase(DownloadProgress.Phase.ASSETS, "Recursos de Minecraft " + selectedVersion.getId());
        assetDownloader.downloadAssets(assetPlan, gameDirectory, tracker);

        tracker.finish();

        System.out.println("Minecraft installation completed");

        return clientJar;
    }

    private long clientSize(JsonNode versionDetails) {
        JsonNode clientInfo = versionDetails.path("downloads").path("client");
        if (clientInfo.isMissingNode()) {
            clientInfo = versionDetails.path("mainJar").path("downloads").path("artifact");
        }
        if (clientInfo.isMissingNode()) {
            return 0;
        }
        return clientInfo.path("size").asLong(0);
    }
}
