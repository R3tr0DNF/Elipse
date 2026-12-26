package io.github.r3tr0.elipse.launch;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.r3tr0.elipse.auth.AuthenticationResult;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public class MinecraftArgumentsBuilder {

    public List<String> build(AuthenticationResult authentication, JsonNode versionDetails, Path gameDirectory, Path assetsDirectory){

        List<String> arguments = new ArrayList<>();

        String versionId = versionDetails.get("id").asText();
        String assetIndex = versionDetails.get("assetIndex").get("id").asText();

        System.out.println("Version arguments format:");

        if(versionDetails.has("minecraftArguments")){
            System.out.println("Legacy arguments");
        }else if (versionDetails.has("arguments")){
            System.out.println("Modern arguments");
        } else {
            System.out.println("Unknown arguments format");
        }

        arguments.add("--username");
        arguments.add(authentication.getUsername());

        arguments.add("--version");
        arguments.add(versionId);

        arguments.add("--gameDir");
        arguments.add(gameDirectory.toAbsolutePath().toString());

        arguments.add("--assetsDir");
        arguments.add(assetsDirectory.toAbsolutePath().toString());

        arguments.add("--assetIndex");
        arguments.add(assetIndex);

        arguments.add("--uuid");
        arguments.add(authentication.getUuid().toString());

        arguments.add("--accessToken");
        arguments.add(authentication.getAccessToken());

        arguments.add("--userType");
        arguments.add(authentication.getUserType());

        arguments.add("--versionType");
        arguments.add(versionDetails.has("type") ? versionDetails.get("type").asText() : "release");

        arguments.add("--userProperties");
        arguments.add("{}");

        return arguments;

    }
}
