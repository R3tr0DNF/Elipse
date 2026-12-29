package io.github.r3tr0.elipse.launch;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public class JavaRuntimeService {

    public List<Path> detectJavaInstallations() {

        List<Path> installations = new ArrayList<>();

        String osName = System.getProperty("os.name").toLowerCase();

        if (osName.contains("win")) {
            detectWindowsInstallations(installations);
        } else {
            detectLinuxInstallations(installations);
        }

        return installations;
    }

    private void detectWindowsInstallations(List<Path> installations) {
        String[] roots = {
                "C:/Program Files/Java",
                "C:/Program Files/Eclipse Adoptium",
                "C:/Program Files/Microsoft"
        };

        for (String root : roots) {
            detectInstallationsInDirectory(Path.of(root), installations);
        }
    }

    private void detectLinuxInstallations(List<Path> installations) {
        String[] roots = {
                "/usr/lib/jvm",
                "/usr/java",
                "/opt/java"
        };

        for (String root : roots) {
            detectInstallationsInDirectory(Path.of(root), installations);
        }
    }

    private void detectInstallationsInDirectory(Path directory, List<Path> installations) {
        if (!Files.isDirectory(directory)) {
            return;
        }

        try (var paths = Files.list(directory)) {
            paths.forEach(path -> {
                Path javaExecutable = path.resolve("bin").resolve(System.getProperty("os.name").toLowerCase().contains("win")
                                ? "java.exe"
                                : "java"
                );

                if (Files.isRegularFile(javaExecutable)) {
                    installations.add(javaExecutable);
                }
            });
        } catch (Exception e) {
            System.err.println("Could not scan Java directory: " + directory);
        }
    }

}

