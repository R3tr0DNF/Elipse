package io.github.r3tr0.elipse.launch;

/**
 * Result of resolving which Java runtime Elipse will use for a launch.
 *
 * @param installation the validated runtime executable that will be used
 * @param configured   true when the configured Java path was used as-is
 * @param fallback     true when automatic detection replaced an invalid or incompatible configured path
 * @param note         human-readable explanation when a fallback happened, otherwise null
 */
public record JavaSelection(JavaInstallation installation, boolean configured, boolean fallback, String note) {
}
