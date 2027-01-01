package io.github.r3tr0.elipse.launch;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MinecraftLaunchServiceTest {

    private static final String OS_NAME = System.getProperty("os.name", "");
    private static final boolean WINDOWS = OS_NAME.toLowerCase(Locale.ROOT).contains("win");
    private static final String JAVA_NAME = WINDOWS ? "java.exe" : "java";

    @TempDir
    Path tempDir;

    @Test
    void rejectsMissingJavaExecutableWithClearError() {
        MinecraftLaunchService service = new MinecraftLaunchService();
        Path missing = tempDir.resolve("missing").resolve(JAVA_NAME);

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class, () ->
                service.buildCommand(missing.toString(), "classpath", tempDir, "1.21.5",
                        1024, 2048, "net.minecraft.client.main.Main", List.of(), List.of()));
        assertTrue(error.getMessage().contains("Invalid Java executable path"));
        assertTrue(error.getMessage().contains(missing.toString()));
    }

    @Test
    void resolvesJavaHomeDirectoryToExecutable() throws Exception {
        Path executable = tempDir.resolve("jdk").resolve("bin").resolve(JAVA_NAME);
        Files.createDirectories(executable.getParent());
        Files.writeString(executable, "fake");

        MinecraftLaunchService service = new MinecraftLaunchService();
        List<String> command = service.buildCommand(
                tempDir.resolve("jdk").toString(),
                "classpath",
                tempDir,
                "1.21.5",
                1024,
                2048,
                "net.minecraft.client.main.Main",
                List.of("-Ddemo=true"),
                List.of("--demo")
        );

        assertEquals(executable.toAbsolutePath().normalize().toString(), command.get(0));
        assertEquals("-Xms1024M", command.get(1));
        assertEquals("-Xmx2048M", command.get(2));
    }

    @Test
    void readsFullVersionOutputAndMajorVersionFromRealJava() throws Exception {
        Path javaExecutable = Path.of(System.getProperty("java.home"), "bin", JAVA_NAME);
        Assumptions.assumeTrue(Files.isRegularFile(javaExecutable),
                "Current test runtime does not include a java launcher");

        MinecraftLaunchService service = new MinecraftLaunchService();
        String output = service.getJavaVersion(javaExecutable.toString());
        assertTrue(output.toLowerCase(Locale.ROOT).contains("version"));
        assertTrue(output.lines().count() >= 1);
        assertEquals(Runtime.version().feature(), service.getJavaMajorVersion(javaExecutable.toString()));
    }
}
