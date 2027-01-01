package io.github.r3tr0.elipse.launch;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JavaRuntimeServiceTest {

    private static final String OS_NAME = System.getProperty("os.name", "");
    private static final String JAVA_NAME = OS_NAME.toLowerCase().contains("win") ? "java.exe" : "java";

    @TempDir
    Path tempDir;

    @Test
    void parsesModernAndLegacyJavaVersionOutput() throws IOException {
        Path executable = tempDir.resolve("java");

        JavaInstallation modern = JavaRuntimeService.parseInstallation(executable,
                "openjdk version \"21.0.5\" 2024-10-15 LTS\n"
                        + "OpenJDK Runtime Environment Temurin-21.0.5+11 (build 21.0.5+11-LTS)\n"
                        + "OpenJDK 64-Bit Server VM Temurin-21.0.5+11 (build 21.0.5+11-LTS, mixed mode)");
        assertNotNull(modern);
        assertEquals(21, modern.majorVersion());
        assertEquals("21.0.5", modern.version());
        assertEquals("Eclipse Temurin", modern.vendor());

        JavaInstallation legacy = JavaRuntimeService.parseInstallation(executable,
                "java version \"1.8.0_381\"\n"
                        + "Java(TM) SE Runtime Environment (build 1.8.0_381-b09)\n"
                        + "Java HotSpot(TM) 64-Bit Server VM (build 25.381-b09, mixed mode)");
        assertNotNull(legacy);
        assertEquals(8, legacy.majorVersion());
        assertEquals("1.8.0_381", legacy.version());
        assertEquals("Oracle", legacy.vendor());

        JavaInstallation earlyAccess = JavaRuntimeService.parseInstallation(executable,
                "openjdk version \"25-ea\" 2026-09-15\nOpenJDK Runtime Environment (build 25-ea+20)");
        assertNotNull(earlyAccess);
        assertEquals(25, earlyAccess.majorVersion());
        assertEquals("OpenJDK", earlyAccess.vendor());
    }

    @Test
    void parsesMajorVersionsAndRejectsInvalidOutput() {
        assertEquals(21, JavaRuntimeService.parseMajorVersion("21.0.5"));
        assertEquals(8, JavaRuntimeService.parseMajorVersion("1.8.0_381"));
        assertEquals(25, JavaRuntimeService.parseMajorVersion("25-ea"));
        assertEquals(-1, JavaRuntimeService.parseMajorVersion("unknown"));
        assertNull(JavaRuntimeService.parseInstallation(tempDir.resolve("java"), "not a java runtime"));
        assertNull(JavaRuntimeService.parseInstallation(tempDir.resolve("java"), ""));
    }

    @Test
    void discoversEnvironmentPathRootsAndCurrentRuntimeAndDeduplicates() throws IOException {
        Fixture fixture = new Fixture();
        Path javaHomeJdk = fixture.addJava(tempDir.resolve("java-home"), "jdk-21", 21, "21.0.3", "Eclipse Temurin");
        fixture.addJava(tempDir.resolve("javas"), "jdk-17", 17, "17.0.11", "Microsoft OpenJDK");
        Path pathJdk = fixture.addJava(tempDir.resolve("path-jdk"), "jdk-8", 8, "1.8.0_381", "Oracle");
        fixture.addJava(tempDir.resolve("current"), "jdk-25", 25, "25.0.1", "OpenJDK");
        // Broken candidate found in a root must be ignored.
        Path root = tempDir.resolve("roots");
        Files.createDirectories(root.resolve("broken").resolve("bin"));
        Files.writeString(root.resolve("broken").resolve("bin").resolve(JAVA_NAME), "broken");

        Map<String, String> env = Map.of(
                "JAVA_HOME", javaHomeJdk.getParent().getParent().toString(),
                "PATH", pathJdk.getParent().toString()
        );
        JavaRuntimeService service = new JavaRuntimeService(
                env,
                OS_NAME,
                tempDir.resolve("current").resolve("jdk-25"),
                // java-home is also scanned so the same JDK is reachable from JAVA_HOME and a root.
                List.of(tempDir.resolve("java-home"), tempDir.resolve("javas"), root),
                false,
                fixture.probe()
        );

        List<JavaInstallation> installations = service.detectInstallations();
        assertEquals(List.of(25, 21, 17, 8),
                installations.stream().map(JavaInstallation::majorVersion).toList());
        assertEquals(4, installations.size());
        // Newest first.
        assertEquals("25.0.1", installations.get(0).version());
        assertTrue(installations.stream().anyMatch(java -> java.majorVersion() == 8));
        assertEquals(4, service.detectJavaInstallations().size());
        assertEquals(4, installations.stream().map(JavaInstallation::executable).distinct().count());
    }

    @Test
    void ignoresBundledRuntimeWithoutLauncherAndUsesDetectedSystemJava() throws IOException {
        Fixture fixture = new Fixture();
        Path systemJava = fixture.addJava(tempDir.resolve("system"), "jdk-21", 21, "21.0.4", "Eclipse Temurin");
        Path jpackageHome = tempDir.resolve("bundled-runtime");
        Files.createDirectories(jpackageHome.resolve("bin"));
        Files.writeString(jpackageHome.resolve("bin").resolve("server.pdb"), "no java launcher here");

        JavaRuntimeService service = new JavaRuntimeService(
                Map.of(),
                OS_NAME,
                jpackageHome,
                List.of(tempDir.resolve("system")),
                false,
                fixture.probe()
        );

        assertEquals(1, service.detectInstallations().size());
        JavaSelection selection = service.selectJava("", 21);
        assertFalse(selection.configured());
        assertFalse(selection.fallback());
        assertEquals(21, selection.installation().majorVersion());
        assertEquals(systemJava.toRealPath(), selection.installation().executable());
    }

    @Test
    void sortsNewestPatchFirstWithinSameMajor() throws IOException {
        Fixture fixture = new Fixture();
        fixture.addJava(tempDir.resolve("javas"), "jdk-21.0.3", 21, "21.0.3", "Eclipse Temurin");
        fixture.addJava(tempDir.resolve("javas"), "jdk-21.0.13", 21, "21.0.13.1", "Eclipse Temurin");
        fixture.addJava(tempDir.resolve("javas"), "jdk-17", 17, "17.0.11", "Microsoft OpenJDK");
        JavaRuntimeService service = fixture.service(List.of(tempDir.resolve("javas")));

        List<JavaInstallation> installations = service.detectInstallations();
        assertEquals(List.of("21.0.13.1", "21.0.3", "17.0.11"),
                installations.stream().map(JavaInstallation::version).toList());
        assertEquals("21.0.13.1", service.selectJava("", 21).installation().version());
    }

    @Test
    void automaticallyPicksExactRequirementThenClosestNewerThenNewest() throws IOException {
        Fixture fixture = new Fixture();
        fixture.addJava(tempDir.resolve("javas"), "jdk-17", 17, "17.0.11", "Microsoft OpenJDK");
        fixture.addJava(tempDir.resolve("javas"), "jdk-21", 21, "21.0.3", "Eclipse Temurin");
        fixture.addJava(tempDir.resolve("javas"), "jdk-8", 8, "1.8.0_381", "Oracle");
        JavaRuntimeService service = fixture.service(List.of(tempDir.resolve("javas")));

        JavaSelection exact = service.selectJava("", 17);
        assertEquals(17, exact.installation().majorVersion());
        assertFalse(exact.configured());
        assertFalse(exact.fallback());
        assertNull(exact.note());

        JavaSelection noRequirement = service.selectJava("  ", null);
        assertEquals(21, noRequirement.installation().majorVersion());
        assertFalse(noRequirement.configured());
        assertNull(noRequirement.note());

        Fixture newerOnly = new Fixture();
        newerOnly.addJava(tempDir.resolve("newer"), "jdk-17", 17, "17.0.11", "Microsoft OpenJDK");
        newerOnly.addJava(tempDir.resolve("newer"), "jdk-25", 25, "25.0.1", "OpenJDK");
        JavaRuntimeService newerService = newerOnly.service(List.of(tempDir.resolve("newer")));
        JavaSelection closer = newerService.selectJava("", 21);
        assertEquals(25, closer.installation().majorVersion());
    }

    @Test
    void usesValidConfiguredJavaAndFallsBackWhenConfiguredPathIsInvalidOrIncompatible() throws IOException {
        Fixture fixture = new Fixture();
        Path configured17 = fixture.addJava(tempDir.resolve("configured"), "jdk-17", 17, "17.0.11", "Microsoft OpenJDK");
        fixture.addJava(tempDir.resolve("system"), "jdk-21", 21, "21.0.3", "Eclipse Temurin");
        JavaRuntimeService service = fixture.service(List.of(tempDir.resolve("system")));

        JavaSelection configured = service.selectJava(configured17.toString(), 17);
        assertTrue(configured.configured());
        assertFalse(configured.fallback());
        assertEquals(configured17.toRealPath(), configured.installation().executable());

        // Pointing to the Java home directory also works.
        JavaSelection directory = service.selectJava(tempDir.resolve("configured").resolve("jdk-17").toString(), null);
        assertTrue(directory.configured());
        assertEquals(17, directory.installation().majorVersion());

        JavaSelection incompatible = service.selectJava(configured17.toString(), 21);
        assertFalse(incompatible.configured());
        assertTrue(incompatible.fallback());
        assertEquals(21, incompatible.installation().majorVersion());
        assertNotNull(incompatible.note());
        assertTrue(incompatible.note().contains("no es compatible"));
        assertTrue(incompatible.note().contains("Java 21"));

        JavaSelection missing = service.selectJava(tempDir.resolve("missing-java").resolve(JAVA_NAME).toString(), 21);
        assertFalse(missing.configured());
        assertTrue(missing.fallback());
        assertEquals(21, missing.installation().majorVersion());
        assertNotNull(missing.note());
        assertTrue(missing.note().contains("ruta configurada"));

        JavaSelection invalidAuto = service.selectJava("no-es-una-ruta-absoluta", null);
        assertFalse(invalidAuto.configured());
        assertTrue(invalidAuto.fallback());
        assertEquals(21, invalidAuto.installation().majorVersion());
    }

    @Test
    void failsWithClearMessagesWhenNoCompatibleJavaExists() throws IOException {
        Fixture fixture = new Fixture();
        fixture.addJava(tempDir.resolve("only17"), "jdk-17", 17, "17.0.11", "Microsoft OpenJDK");
        JavaRuntimeService service = fixture.service(List.of(tempDir.resolve("only17")));

        IOException incompatible = assertThrows(IOException.class, () -> service.selectJava("", 21));
        assertTrue(incompatible.getMessage().contains("No hay un Java compatible"));
        assertTrue(incompatible.getMessage().contains("Java 21"));
        assertTrue(incompatible.getMessage().contains("Java 17"));

        Fixture empty = new Fixture();
        JavaRuntimeService emptyService = empty.service(List.of(tempDir.resolve("empty")));
        IOException none = assertThrows(IOException.class, () -> emptyService.selectJava("", 21));
        assertTrue(none.getMessage().contains("No se encontró ningún Java instalado"));
        assertTrue(none.getMessage().contains("Java 21 o superior"));

        Path missing = tempDir.resolve("does-not-exist").resolve(JAVA_NAME);
        IOException noneConfigured = assertThrows(IOException.class,
                () -> emptyService.selectJava(missing.toString(), null));
        assertTrue(noneConfigured.getMessage().contains("ruta configurada"));
        assertTrue(noneConfigured.getMessage().contains(missing.toString()));
    }

    private final class Fixture {
        private final Map<Path, JavaInstallation> byRealPath = new LinkedHashMap<>();

        Path addJava(Path parent, String name, int major, String version, String vendor) throws IOException {
            Path executable = parent.resolve(name).resolve("bin").resolve(JAVA_NAME);
            Files.createDirectories(executable.getParent());
            Files.writeString(executable, "fake java " + major);
            Path real = executable.toRealPath();
            byRealPath.put(real, new JavaInstallation(real, major, version, vendor));
            return executable;
        }

        JavaRuntimeService.JavaProbe probe() {
            return path -> byRealPath.get(path);
        }

        JavaRuntimeService service(List<Path> roots) {
            return new JavaRuntimeService(
                    Map.of(),
                    OS_NAME,
                    null,
                    roots,
                    false,
                    probe()
            );
        }
    }
}
