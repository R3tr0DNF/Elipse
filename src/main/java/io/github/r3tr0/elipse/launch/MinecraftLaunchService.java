package io.github.r3tr0.elipse.launch;

import java.io.IOException;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public class MinecraftLaunchService {

    public List<String> buildCommand(String javaPath, String classpath, Path gameDirectory, String versionId,int ramMimimum,  int ramAllocation, String mainClass, List<String> jvmArguments, List<String> gameArguments){

        List<String> command = new ArrayList<>();

        Path javaExecutable;

        if (javaPath == null || javaPath.isBlank()){
            String osName = System.getProperty("os.name").toLowerCase();
            String javaExecutableName = osName.contains("win") ? "java.exe" : "java";

            javaExecutable = Path.of(System.getProperty("java.home"), "bin", javaExecutableName);

        }else {
            javaExecutable = Path.of(javaPath);
        }

        if (!javaExecutable.isAbsolute() || !javaExecutable.toFile().exists() || !javaExecutable.toFile().isFile()){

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

        Path javaExecutable;

        if (javaPath == null || javaPath.isBlank()) {
            String osName = System.getProperty("os.name").toLowerCase();
            String javaExecutableName = osName.contains("win") ? "java.exe" : "java";

            javaExecutable = Path.of(System.getProperty("java.home"), "bin", javaExecutableName);
        } else {
            javaExecutable = Path.of(javaPath);
        }

        if (!javaExecutable.isAbsolute() || !javaExecutable.toFile().exists() || !javaExecutable.toFile().isFile()) {
            throw new IllegalArgumentException( "Invalid Java executable path: " + javaExecutable);
        }

        Process process = new ProcessBuilder(javaExecutable.toString(), "-version").redirectErrorStream(true).start();

        try (var reader = new java.io.BufferedReader(new java.io.InputStreamReader(process.getInputStream()))){
            String versionOutput = reader.readLine();

            if (versionOutput == null){
                throw new IOException("Could not read Java version output.");
            }

            if (!process.waitFor(10, java.util.concurrent.TimeUnit.SECONDS)) {
                process.destroyForcibly();
                throw new IOException("Java version detection timed out.");
            }

            return versionOutput;
        }
    }

    public int getJavaMajorVersion(String javaPath) throws IOException, InterruptedException {

        String versionOutput = getJavaVersion(javaPath);

        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("version \"(?:1\\.)?(\\d+)").matcher(versionOutput);

        if (!matcher.find()){
            throw new IOException("Could not determine Java major version: " + versionOutput);
        }

        return Integer.parseInt(matcher.group(1));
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
