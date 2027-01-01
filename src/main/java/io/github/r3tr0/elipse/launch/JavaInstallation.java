package io.github.r3tr0.elipse.launch;

import java.nio.file.Path;

/** A validated Java runtime executable with its detected major version and vendor. */
public record JavaInstallation(Path executable, int majorVersion, String version, String vendor) {

    public JavaInstallation {
        version = version == null ? "" : version;
        vendor = vendor == null ? "" : vendor;
    }

    public String displayName() {
        String base = "Java " + majorVersion;
        if (!version.isBlank() && !version.equals(Integer.toString(majorVersion))) {
            base += " · " + version;
        }
        if (!vendor.isBlank()) {
            base += " · " + vendor;
        }
        return base;
    }
}
