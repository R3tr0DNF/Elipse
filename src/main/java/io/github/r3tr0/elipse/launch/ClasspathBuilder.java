
package io.github.r3tr0.elipse.launch;

import com.fasterxml.jackson.databind.JsonNode;

import io.github.r3tr0.elipse.rules.RuleEvaluator;

import java.util.Map;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public class ClasspathBuilder {

    public String build(JsonNode versionDetails, Path gameDirectory)
            throws IOException {

        List<String> classpathEntries = new ArrayList<>();

        String versionId = versionDetails.get("id").asText();

        Path clientJar = gameDirectory.resolve("versions").resolve(versionId).resolve(versionId + ".jar");

        classpathEntries.add(clientJar.toAbsolutePath().toString());

        JsonNode libraries = versionDetails.get("libraries");

        for (int i = 0; i < libraries.size(); i++) {

            JsonNode library = libraries.get(i);

            if (!RuleEvaluator.isAllowed(library.get("rules"), Map.of())){
                continue;
            }

            JsonNode downloads = library.get("downloads");
            String libraryPath;

            if (downloads != null && downloads.get("artifact") != null) {
                libraryPath = downloads.get("artifact").get("path").asText();
            } else {
                libraryPath = getLegacyLibraryPath(library.get("name").asText());
            }

            Path librariesDirectory = gameDirectory.resolve("libraries").toAbsolutePath().normalize();

            Path libraryFile = librariesDirectory.resolve(libraryPath).normalize();

            if (!libraryFile.startsWith(librariesDirectory)) {
                throw new IOException("Unsafe library classpath path: " + libraryPath);
            }

            classpathEntries.add(libraryFile.toAbsolutePath().toString());
        }

        String separator = System.getProperty("path.separator");

        return String.join(separator, classpathEntries);
    }

    private String getLegacyLibraryPath(String libraryName) {

        String extension = "jar";

        if (libraryName.contains("@")) {
            String[] parts = libraryName.split("@", 2);
            libraryName = parts[0];
            extension = parts[1];
        }

        String[] parts = libraryName.split(":");

        if (parts.length < 3 || parts.length > 4) {
            throw new IllegalArgumentException("Invalid legacy library coordinates: " + libraryName);
        }

        String group = parts[0];
        String artifact = parts[1];
        String version = parts[2];

        if (group.isBlank() || artifact.isBlank() || version.isBlank()) {
            throw new IllegalArgumentException("Incomplete legacy library coordinates: " + libraryName);
        }

        String classifier = parts.length > 3 ? "-" + parts[3] : "";

        String groupPath = group.replace(".", "/");

        return groupPath + "/" + artifact + "/" + version + "/" + artifact + "-" + version + classifier + "." + extension;
    }
}
