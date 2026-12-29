package io.github.r3tr0.elipse.install;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.github.r3tr0.elipse.download.MinecraftDownloader;
import io.github.r3tr0.elipse.game.GameDirectoryService;
import io.github.r3tr0.elipse.version.MinecraftVersion;
import io.github.r3tr0.elipse.version.VersionManifestService;
import io.github.r3tr0.elipse.download.LibraryDownloader;
import io.github.r3tr0.elipse.download.AssetDownloader;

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

        if (versionId.equalsIgnoreCase("latest")){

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

        Path clientJar = downloader.downloadClient(details, gameDirectory);

        libraryDownloader.downloadLibraries(details, gameDirectory);

        assetDownloader.downloadAssets(details, gameDirectory);

        System.out.println("Minecraft installation completed");

        return clientJar;
    }
}
