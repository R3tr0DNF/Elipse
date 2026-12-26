
package io.github.r3tr0.elipse.launch;

import com.fasterxml.jackson.databind.JsonNode;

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

            JsonNode downloads = library.get("downloads");

            if (downloads == null || downloads.get("artifact") == null) {
                continue;
            }

            JsonNode artifact = downloads.get("artifact");

            String libraryPath = artifact.get("path").asText();

            Path libraryFile = gameDirectory.resolve("libraries").resolve(libraryPath);

            classpathEntries.add(libraryFile.toAbsolutePath().toString());
        }

        String separator = System.getProperty("path.separator");

        return String.join(separator, classpathEntries);
    }
}
