package io.github.r3tr0.elipse.rules;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.Locale;
import java.util.Map;

public final class RuleEvaluator {

    private RuleEvaluator() {
    }

    public static boolean isAllowed(JsonNode rules, Map<String, Boolean> features) {

        if (rules == null || !rules.isArray()) {
            return true;
        }

        boolean allowed = false;

        String currentOs = getCurrentOs();
        String currentArch = normalizeArch(System.getProperty("os.arch"));

        String osVersion = System.getProperty("os.version");

        for (JsonNode rule : rules) {

            String action = rule.path("action").asText();
            boolean matches = true;

            JsonNode osRule = rule.get("os");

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

                if (!versionRegex.isBlank() && !osVersion.matches(versionRegex)) {
                    matches = false;
                }
            }

            JsonNode ruleFeatures = rule.get("features");

            if (ruleFeatures != null && ruleFeatures.isObject()) {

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

    private static String getCurrentOs() {

        String os = System.getProperty("os.name").toLowerCase(Locale.ROOT);

        if (os.contains("win")) {
            return "windows";
        }

        if (os.contains("mac")) {
            return "osx";
        }

        return "linux";
    }

    private static String normalizeArch(String arch) {

        arch = arch.toLowerCase(Locale.ROOT);

        if (arch.equals("amd64") || arch.equals("x86_64")) {
            return "x64";
        }

        if (arch.equals("x86") || arch.equals("i386")
                || arch.equals("i686")) {
            return "x86";
        }

        if (arch.equals("aarch64") || arch.equals("arm64")) {
            return "arm64";
        }

        return arch;
    }
}