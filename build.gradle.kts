plugins {
    id("java")
    id("application")
    id("org.openjfx.javafxplugin") version "0.1.0"
}

group = "org.github.r3tr0"
version = "1.0.0"

repositories {
    mavenCentral()
}

dependencies {
    implementation("com.fasterxml.jackson.core:jackson-databind:2.20.1")
    testImplementation(platform("org.junit:junit-bom:6.0.0"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

javafx {
    version = "25.0.2"
    modules("javafx.controls", "javafx.media")
}

application {
    mainClass = "io.github.r3tr0.elipse.Main"
}

tasks.test {
    useJUnitPlatform()
}

tasks.named<JavaExec>("run") {
    standardInput = System.`in`
}

val packageVersion = version.toString().substringBefore("-")

tasks.register<Exec>("packageWindows") {
    group = "distribution"
    description = "Builds the Windows app image, portable ZIP and EXE installer (Windows + WiX)."
    dependsOn("installDist")
    val script = layout.projectDirectory.file("scripts/package-windows.ps1").asFile
    commandLine(
        "powershell", "-NoProfile", "-ExecutionPolicy", "Bypass", "-File", script.absolutePath,
        "-Version", version.toString(),
        "-AppVersion", packageVersion,
        "-SkipBuild"
    )
}

if (!System.getProperty("os.name").lowercase().contains("win")) {
    tasks.register<Exec>("packageAppImage") {
        group = "distribution"
        description = "Builds a Linux x86_64 AppImage (must be run on Linux)."
        dependsOn("installDist")
        val script = layout.projectDirectory.file("scripts/package-appimage.sh").asFile
        commandLine(
            "bash", script.absolutePath,
            "--version", version.toString(),
            "--app-version", packageVersion,
            "--skip-build"
        )
    }
}
