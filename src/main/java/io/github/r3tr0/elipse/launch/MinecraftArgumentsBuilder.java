package io.github.r3tr0.elipse.launch;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.r3tr0.elipse.auth.AuthenticationResult;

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
                .replace("${assets_index_name}", versionDetails.get("assetIndex").get("id").asText())
                .replace("${auth_uuid}", authentication.getUuid().toString())
                .replace("${auth_access_token}", authentication.getAccessToken())
                .replace("${user_type}", authentication.getUserType())
                .replace("${version_type}", versionDetails.has("type") ? versionDetails.get("type").asText(): "release");
    }

    private List<String> buildLegacyArguments(AuthenticationResult authentication, JsonNode versionDetails, Path gameDirectory, Path assetsDirectory) {

        String minecraftArguments = versionDetails.get("minecraftArguments").asText();

        String resolvedArguments = replaceVariables(minecraftArguments, authentication, versionDetails, gameDirectory, assetsDirectory);

        return splitArguments(resolvedArguments);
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



        private boolean isAllowed(JsonNode rules, Map<String, Boolean> features) {

        if (rules == null || !rules.isArray()){
            return true;
        }

        boolean allowed = false;

        String currentOs = getCurrentOs();
        String currentArch = normalizeArch(System.getProperty("os.arch"));
        String osVersion = System.getProperty("os.version");

        for (JsonNode rule : rules) {
            String action = rule.path("action").asText();
            JsonNode osRule = rule.get("os");

            boolean matches = true;

            if (osRule != null) {
                String ruleOs = osRule.path("name").asText();

                if (!ruleOs.isBlank() && !ruleOs.equals(currentOs)) {
                    matches = false;
                }

                String ruleArch = osRule.path("arch").asText();

                if (!ruleArch.isBlank() && !normalizeArch(ruleArch).equals(currentArch)) {
                    matches = false;
                }

                String versionRegex = osRule.path("version").asText();

                if (!versionRegex.isBlank()
                        && !osVersion.matches(versionRegex)) {
                    matches = false;
                }
            }

            JsonNode ruleFeatures = rule.get("features");

            if (ruleFeatures != null) {
                var featureNames = ruleFeatures.fieldNames();

                while (featureNames.hasNext()) {
                    String featureName = featureNames.next();

                    boolean requiredValue = ruleFeatures.get(featureName).asBoolean();

                    boolean actualValue = features.getOrDefault(featureName, false);

                    if (requiredValue != actualValue) {
                        matches = false;
                        break;
                    }
                }
            }

            if (matches) {
                allowed = action.equals("allow");
            }
        }

        return allowed;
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



}


