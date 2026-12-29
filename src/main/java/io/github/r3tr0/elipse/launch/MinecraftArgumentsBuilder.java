package io.github.r3tr0.elipse.launch;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.r3tr0.elipse.auth.AuthenticationResult;
import io.github.r3tr0.elipse.rules.RuleEvaluator;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MinecraftArgumentsBuilder {

    public List<String> build(AuthenticationResult authentication, JsonNode versionDetails, Path gameDirectory, Path assetsDirectory){

        if (versionDetails.has("minecraftArguments")){
            System.out.println("Legacy arguments");

            return buildLegacyArguments(authentication, versionDetails, gameDirectory, assetsDirectory);
        }

        if (versionDetails.has("arguments")) {
            System.out.println("Modern arguments");

           return  buildModernArguments(authentication, versionDetails, gameDirectory, assetsDirectory);
        }

        throw new IllegalArgumentException( "Unknown Minecraft arguments format.");
    }

    private String replaceVariables(String argument, AuthenticationResult authentication, JsonNode versionDetails, Path gameDirectory, Path assetsDirectory){

        return argument.replace("${auth_player_name}", authentication.getUsername())
                .replace("${version_name}", versionDetails.get("id").asText())
                .replace("${game_directory}", gameDirectory.toAbsolutePath().toString())
                .replace("${assets_root}", assetsDirectory.toAbsolutePath().toString())
                .replace("${game_assets}", assetsDirectory.toAbsolutePath().toString())
                .replace("${assets_index_name}", getAssetIndexName(versionDetails))
                .replace("${auth_uuid}", authentication.getUuid().toString())
                .replace("${auth_access_token}", authentication.getAccessToken())
                .replace("${auth_session}", "0")
                .replace("${user_type}", authentication.getUserType())
                .replace("${version_type}", versionDetails.has("type") ? versionDetails.get("type").asText(): "release");
    }

    private List<String> buildLegacyArguments(AuthenticationResult authentication, JsonNode versionDetails, Path gameDirectory, Path assetsDirectory) {

        String minecraftArguments = versionDetails.get("minecraftArguments").asText();

        List<String> arguments = splitArguments(minecraftArguments);

        for (int i = 0; i < arguments.size(); i++) {
            arguments.set(i, replaceVariables(arguments.get(i), authentication, versionDetails, gameDirectory, assetsDirectory));
        }

        System.out.println("Resolved legacy arguments:");

        for (String argument : arguments) {
            System.out.println(argument);
        }

        return arguments;
    }

    private List<String> buildModernArguments(AuthenticationResult authentication, JsonNode versionDetails, Path gameDirectory, Path assetsDirectory) {

        List<String> arguments = new ArrayList<>();

        JsonNode gameArguments = versionDetails.path("arguments").path("game");

        if (!gameArguments.isArray()){
            throw new IllegalArgumentException("Modern game arguments are missing or invalid.");
        }

        for (JsonNode argument : gameArguments) {

            if (argument.isTextual()) {

                arguments.add(replaceVariables(argument.asText(), authentication, versionDetails, gameDirectory, assetsDirectory));

                continue;
            }

            if (argument.isObject()) {

                JsonNode rules = argument.get("rules");

                if (!isAllowed(rules, Map.of())) {
                    continue;
                }

                JsonNode value = argument.get("value");

                if (value == null) {
                    continue;
                }


                if (value.isTextual()) {
                    arguments.add(replaceVariables(value.asText(), authentication, versionDetails, gameDirectory, assetsDirectory));

                } else if (value.isArray()) {

                    for (JsonNode item : value) {

                        if (item.isTextual()) {arguments.add(replaceVariables(item.asText(), authentication, versionDetails, gameDirectory, assetsDirectory));

                        }
                    }
                }
            }
        }

        return arguments;

    }

    public List<String> buildJvmArguments(JsonNode versionDetails, Path gameDirectory, String classpath){

        List<String> arguments = new ArrayList<>();

        JsonNode jvmArguments = versionDetails.path("arguments").path("jvm");

        if (!jvmArguments.isArray()) {
            return arguments;
        }

        Path nativesDirectory = gameDirectory.resolve("versions").resolve(versionDetails.path("id").asText()).resolve("natives");

        for (JsonNode argument : jvmArguments) {

            if (argument.isTextual()) {

                String value = replaceJvmVariables(argument.asText(), versionDetails, gameDirectory, nativesDirectory, classpath);
                arguments.add(value);
                continue;
            }

            if (argument.isObject()) {
                if (!isAllowed(argument.get("rules"), Map.of())) {
                    continue;
                }

                JsonNode value = argument.get("value");

                if (value == null){
                    continue;
                }

                if (value.isTextual()) {
                    arguments.add(replaceJvmVariables(value.asText(), versionDetails, gameDirectory, nativesDirectory, classpath));
                } else if (value.isArray()) {
                    for (JsonNode item : value) {
                        if (item.isTextual()) {
                            arguments.add(replaceJvmVariables(item.asText(), versionDetails, gameDirectory, nativesDirectory, classpath));
                        }
                    }
                }
            }
        }

        return filterManagedArguments(arguments);
    }

    private String replaceJvmVariables(String value, JsonNode versionDetails, Path gameDirectory, Path nativesDirectory, String classpath){

        value = value.replace("${classpath}", classpath);

        value = value.replace("${natives_directory}",  nativesDirectory.toAbsolutePath().toString());

        value = value.replace("${library_directory}", gameDirectory.resolve("libraries").toAbsolutePath().toString());

        value = value.replace("${classpath_separator}", System.getProperty("path.separator"));

        value = value.replace("${version_name}", versionDetails.path("id").asText());

        value = value.replace("${version_type}", versionDetails.path("type").asText("release"));

        value = value.replace("${launcher_name}", "Elipse");

        value = value.replace("${launcher_version}", "0.2.0");

        return value;
    }

    private boolean isAllowed(JsonNode rules, Map<String, Boolean> features) {

        return RuleEvaluator.isAllowed(rules, features);
    }

    private String getCurrentOs(){
        String os = System.getProperty("os.name").toLowerCase();

        if (os.contains("win")) {
            return "windows";
        }

        if (os.contains("mac")) {
            return "osx";
        }

        return "linux";
    }

    private String normalizeArch(String arch) {
        arch = arch.toLowerCase();

        if (arch.equals("amd64") || arch.equals("x86_64")) {
            return "x64";
        }

        if (arch.equals("x86") || arch.equals("i386") || arch.equals("i486") || arch.equals("i586") || arch.equals("i686")) {
            return "x86";
        }

        if (arch.equals("aarch64") || arch.equals("arm64")) {
            return "arm64";
        }

        return arch;
    }

    private List<String> splitArguments(String arguments) {
        List<String> result = new ArrayList<>();
        StringBuilder current = new StringBuilder();

        boolean insideQuotes = false;
        char quoteChar = '\0';

        for (int i = 0; i < arguments.length(); i++) {
            char c = arguments.charAt(i);

            if ((c == '"' || c == '\'') && !insideQuotes) {
                insideQuotes = true;
                quoteChar = c;
                continue;
            }

            if (insideQuotes && c == quoteChar) {
                insideQuotes = false;
                quoteChar = '\0';
                continue;
            }

            if (Character.isWhitespace(c) && !insideQuotes) {
                if (!current.isEmpty()) {
                    result.add(current.toString());
                    current.setLength(0);
                }
                continue;
            }

            current.append(c);
        }

        if (insideQuotes) {
            throw new IllegalArgumentException("Unclosed quote in Minecraft arguments.");
        }

        if (!current.isEmpty()) {
            result.add(current.toString());
        }

        return result;
    }

    private List<String> filterManagedArguments(List<String> arguments) {

        List<String> filtered = new ArrayList<>();

        for (int i = 0; i < arguments.size(); i++){

            String argument = arguments.get(i);

            if (argument.equals("-cp") || argument.equals("-classpath") || argument.equals("--class-path")) {
                i++;
                continue;
            }

            if (argument.startsWith("-Djava.library.path=")) {
                continue;
            }

            if (argument.startsWith("-Xmx")) {
                continue;
            }

            filtered.add(argument);
        }

        return filtered;
    }

    private String getAssetIndexName(JsonNode versionDetails){

        JsonNode assetIndex = versionDetails.get("assetIndex");

        if (assetIndex != null && assetIndex.has("id")) {
            return assetIndex.get("id").asText();
        }

        return versionDetails.path("assets").asText("legacy");
    }

}


