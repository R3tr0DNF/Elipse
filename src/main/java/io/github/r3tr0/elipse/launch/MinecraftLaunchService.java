package io.github.r3tr0.elipse.launch;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public class MinecraftLaunchService {

    public List<String> buildCommand(String classpath, Path gameDirectory, int ramAllocation, String mainClass){

        List<String> command = new ArrayList<>();

        Path javaExecutable = Path.of(System.getProperty("java.home"),"bin","java");

        command.add(javaExecutable.toString());
        command.add("-Xmx" + ramAllocation + "M");

        command.add("-cp");

        command.add(classpath);

        command.add(mainClass);

        return command;
    }

    public void printCommand(List<String> command){
        System.out.println("Minecraft launch command");

        for (int i = 0; i < command.size(); i++){
            System.out.println(command.get(i));
        }
    }
}
