package io.github.r3tr0.elipse.launch;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

public class MinecraftLaunchService {

    public List<String> buildCommand(String javaPath, String classpath, Path gameDirectory, String versionId,int ramMimimum,  int ramAllocation, String mainClass, List<String> jvmArguments, List<String> gameArguments){

        List<String> command = new ArrayList<>();

        Path javaExecutable = resolveJavaExecutable(javaPath);

        if (!javaExecutable.isAbsolute() || !Files.isRegularFile(javaExecutable)){

            throw new IllegalArgumentException("Invalid Java executable path: " + javaExecutable);
        }

        command.add(javaExecutable.toString());

        command.add("-Xms" + ramMimimum + "M");
        command.add("-Xmx" + ramAllocation + "M");

        Path nativesDirectory = gameDirectory.resolve("versions").resolve(versionId).resolve("natives");

        command.add("-Djava.library.path=" + nativesDirectory.toAbsolutePath());

        command.addAll(jvmArguments);

        command.add("-cp");
        command.add(classpath);

        command.add(mainClass);

        command.addAll(gameArguments);

        return command;
    }

    public String getJavaVersion(String javaPath) throws IOException, InterruptedException{

        Path javaExecutable = resolveJavaExecutable(javaPath);

        if (!javaExecutable.isAbsolute() || !Files.isRegularFile(javaExecutable)) {
            throw new IllegalArgumentException( "Invalid Java executable path: " + javaExecutable);
        }

        Process process = new ProcessBuilder(javaExecutable.toString(), "-version").redirectErrorStream(true).start();
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        Thread reader = new Thread(() -> {
            try (var input = process.getInputStream()) {
                input.transferTo(output);
            } catch (IOException ignored) {
                // The stream may close abruptly when the process is killed.
            }
        }, "elipse-java-version");
        reader.setDaemon(true);
        reader.start();

        try {
            if (!process.waitFor(10, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                throw new IOException("Java version detection timed out.");
            }
            reader.join(1000);
        } catch (InterruptedException error) {
            process.destroyForcibly();
            Thread.currentThread().interrupt();
            throw error;
        }

        String versionOutput = output.toString(StandardCharsets.UTF_8);
        if (versionOutput.isBlank()) {
            throw new IOException("Could not read Java version output.");
        }
        return versionOutput;
    }

    public int getJavaMajorVersion(String javaPath) throws IOException, InterruptedException {

        String versionOutput = getJavaVersion(javaPath);
        int major = JavaRuntimeService.parseMajorVersion(extractJavaVersion(versionOutput));

        if (major <= 0){
            throw new IOException("Could not determine Java major version: " + versionOutput);
        }

        return major;
    }

    private static String extractJavaVersion(String output) {
        java.util.regex.Matcher matcher = java.util.regex.Pattern
                .compile("(?i)version\\s+\"([^\"]+)\"")
                .matcher(output == null ? "" : output);
        return matcher.find() ? matcher.group(1) : "";
    }

    private Path resolveJavaExecutable(String javaPath) {
        String configured = javaPath == null ? "" : javaPath.trim();
        if (!configured.isEmpty()) {
            Path executable;
            try {
                executable = Path.of(configured);
            } catch (RuntimeException error) {
                throw new IllegalArgumentException("Invalid Java executable path: " + configured, error);
            }
            if (Files.isDirectory(executable)) {
                String name = System.getProperty("os.name", "").toLowerCase().contains("win") ? "java.exe" : "java";
                executable = executable.resolve("bin").resolve(name);
            }
            return executable;
        }

        String javaExecutableName = System.getProperty("os.name", "").toLowerCase().contains("win") ? "java.exe" : "java";
        String javaHome = System.getProperty("java.home");
        if (javaHome != null && !javaHome.isBlank()) {
            Path bundled = Path.of(javaHome, "bin", javaExecutableName);
            // A jpackage runtime strips the java launcher; only use it when it really exists.
            if (Files.isRegularFile(bundled)) {
                return bundled;
            }
        }

        try {
            return new JavaRuntimeService().selectJava("", null).installation().executable();
        } catch (IOException error) {
            throw new IllegalStateException(error.getMessage(), error);
        }
    }

    public void printCommand(List<String> command){
        System.out.println("Minecraft launch command");

        for (int i = 0; i < command.size(); i++){
            System.out.println(command.get(i));
        }
    }

    public Process launch(List<String> command, Path gameDirectory) throws IOException {

        ProcessBuilder processBuilder = new ProcessBuilder(command);

        processBuilder.directory(gameDirectory.toFile());

        processBuilder.inheritIO();

        return processBuilder.start();
    }

    public Process launchCaptured(List<String> command, Path gameDirectory, Consumer<String> output) throws IOException {
        ProcessBuilder processBuilder = new ProcessBuilder(command);
        processBuilder.directory(gameDirectory.toFile());

        Process process = processBuilder.start();
        startOutputReader(process.getInputStream(), "[OUT] ", output);
        startOutputReader(process.getErrorStream(), "[ERR] ", output);
        return process;
    }

    private void startOutputReader(java.io.InputStream stream, String prefix, Consumer<String> output) {
        Thread reader = new Thread(() -> {
            try (BufferedReader lines = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                String line;
                while ((line = lines.readLine()) != null) {
                    output.accept(prefix + line);
                }
            } catch (IOException error) {
                output.accept(prefix + "No se pudo leer la salida del proceso: " + error.getMessage());
            }
        }, "elipse-process-output");
        reader.setDaemon(true);
        reader.start();
    }
}
