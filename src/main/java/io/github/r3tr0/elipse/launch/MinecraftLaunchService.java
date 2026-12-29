package io.github.r3tr0.elipse.launch;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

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
}
