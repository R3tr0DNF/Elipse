param(
    [string]$Version = "",
    [string]$AppVersion = "",
    [string]$WixBin = "",
    [switch]$SkipBuild,
    [switch]$SkipInstaller
)

$ErrorActionPreference = "Stop"

$Root = (Resolve-Path (Join-Path $PSScriptRoot "..")).Path
Set-Location $Root

if (-not $Version) {
    $match = Select-String -Path (Join-Path $Root "build.gradle.kts") -Pattern '^version\s*=\s*"([^"]+)"' | Select-Object -First 1
    if ($match -and $match.Matches.Count -gt 0) {
        $Version = $match.Matches[0].Groups[1].Value
    } else {
        throw "Could not read the project version from build.gradle.kts. Pass -Version explicitly."
    }
}
if (-not $AppVersion) {
    $AppVersion = ($Version -split '-')[0]
}
if ($AppVersion -notmatch '^\d+(\.\d+){1,3}$') {
    throw "Invalid jpackage version '$AppVersion'. Expected numeric form like 0.2.0."
}

$Jpackage = $null
if ($env:JAVA_HOME) {
    $Candidate = Join-Path $env:JAVA_HOME "bin\jpackage.exe"
    if (Test-Path $Candidate) {
        $Jpackage = $Candidate
    }
}
if (-not $Jpackage) {
    $Command = Get-Command jpackage.exe -ErrorAction SilentlyContinue
    if ($Command) {
        $Jpackage = $Command.Source
    }
}
if (-not $Jpackage) {
    throw "jpackage was not found. Install JDK 25 (not just a JRE) and make sure JAVA_HOME or PATH points to it."
}

if (-not $SkipBuild) {
    Write-Host "==> Building application distribution..."
    & (Join-Path $Root "gradlew.bat") installDist --console=plain
    if ($LASTEXITCODE -ne 0) {
        throw "Gradle installDist failed with exit code $LASTEXITCODE."
    }
}

$LibDir = Join-Path $Root "build\install\Elipse\lib"
$MainJar = "Elipse-$Version.jar"
if (-not (Test-Path (Join-Path $LibDir $MainJar))) {
    throw "Application JAR not found: $(Join-Path $LibDir $MainJar). Run '.\gradlew.bat installDist' first."
}

$Icon = Join-Path $Root "packaging\icons\elipse.ico"
if (-not (Test-Path $Icon)) {
    throw "Windows icon not found: $Icon"
}

$WorkDir = Join-Path $Root "build\package\windows"
$ImageDest = Join-Path $WorkDir "app-image"
$InstallerDest = Join-Path $WorkDir "installer"
$DistDir = Join-Path $Root "dist"
if (Test-Path $WorkDir) {
    Remove-Item $WorkDir -Recurse -Force
}
New-Item -ItemType Directory -Path $ImageDest, $DistDir -Force | Out-Null

Write-Host "==> Creating Windows app image (Elipse.exe)..."
& $Jpackage `
    --type app-image `
    --name Elipse `
    --app-version $AppVersion `
    --vendor "Elipse" `
    --description "Elipse Launcher - Minecraft Java Edition" `
    --copyright "Copyright (c) 2026 R3tr0DNF" `
    --input $LibDir `
    --main-jar $MainJar `
    --main-class "io.github.r3tr0.elipse.Main" `
    --icon $Icon `
    --dest $ImageDest `
    --java-options "-Dfile.encoding=UTF-8" `
    --java-options "--enable-native-access=ALL-UNNAMED"
if ($LASTEXITCODE -ne 0) {
    throw "jpackage app-image failed with exit code $LASTEXITCODE."
}

$PortableDir = Join-Path $ImageDest "Elipse"
$PortableZip = Join-Path $DistDir "Elipse-$Version-windows-x64-portable.zip"
if (Test-Path $PortableZip) {
    Remove-Item $PortableZip -Force
}
Write-Host "==> Compressing portable ZIP..."
Compress-Archive -Path $PortableDir -DestinationPath $PortableZip
Write-Host "    $PortableZip"

$InstallerExe = Join-Path $DistDir "Elipse-$Version-windows-x64.exe"
if (Test-Path $InstallerExe) {
    Remove-Item $InstallerExe -Force
}

$WixDir = $null
if (-not $SkipInstaller) {
    $Candidates = @()
    if ($WixBin) { $Candidates += $WixBin }
    if ($env:WIX) { $Candidates += (Join-Path $env:WIX "bin") }
    $Candle = Get-Command candle.exe -ErrorAction SilentlyContinue
    if ($Candle) { $Candidates += (Split-Path $Candle.Source) }
    $WixCommand = Get-Command wix.exe -ErrorAction SilentlyContinue
    if ($WixCommand) { $Candidates += (Split-Path $WixCommand.Source) }
    $Candidates += @(
        (Join-Path ${env:ProgramFiles(x86)} "WiX Toolset v3.14\bin"),
        (Join-Path ${env:ProgramFiles(x86)} "WiX Toolset v3.11\bin"),
        (Join-Path $env:ProgramFiles "WiX Toolset v3.14\bin")
    )
    foreach ($Candidate in $Candidates) {
        if (-not $Candidate) { continue }
        if ((Test-Path (Join-Path $Candidate "candle.exe")) -or (Test-Path (Join-Path $Candidate "wix.exe"))) {
            $WixDir = (Resolve-Path $Candidate).Path
            break
        }
    }

    if (-not $WixDir) {
        $ToolsDir = Join-Path $Root "build\package\tools"
        $WixZip = Join-Path $ToolsDir "wix314-binaries.zip"
        $WixDownloadDir = Join-Path $ToolsDir "wix314"
        $WixUrl = "https://github.com/wixtoolset/wix3/releases/download/wix3141rtm/wix314-binaries.zip"
        New-Item -ItemType Directory -Path $ToolsDir -Force | Out-Null
        if (-not (Test-Path (Join-Path $WixDownloadDir "candle.exe"))) {
            if (-not (Test-Path $WixZip)) {
                Write-Host "==> Downloading WiX Toolset 3.14 (portable)..."
                $PreviousProgress = $ProgressPreference
                $ProgressPreference = "SilentlyContinue"
                try {
                    Invoke-WebRequest -Uri $WixUrl -OutFile $WixZip -UseBasicParsing
                } finally {
                    $ProgressPreference = $PreviousProgress
                }
            }
            if (Test-Path $WixDownloadDir) {
                Remove-Item $WixDownloadDir -Recurse -Force
            }
            New-Item -ItemType Directory -Path $WixDownloadDir -Force | Out-Null
            Write-Host "==> Extracting WiX Toolset..."
            Expand-Archive -Path $WixZip -DestinationPath $WixDownloadDir -Force
        }
        if (Test-Path (Join-Path $WixDownloadDir "candle.exe")) {
            $WixDir = (Resolve-Path $WixDownloadDir).Path
        }
    }
}

if ($SkipInstaller) {
    Write-Host "==> Skipping EXE installer (-SkipInstaller)."
} elseif (-not $WixDir) {
    Write-Warning "WiX Toolset could not be found or downloaded. Skipping the EXE installer. Install WiX Toolset 3.14 (or set WIX / pass -WixBin) and run again, or use the portable ZIP."
} else {
    $env:PATH = "$WixDir;$env:PATH"
    New-Item -ItemType Directory -Path $InstallerDest -Force | Out-Null
    Write-Host "==> Creating Windows EXE installer with WiX ($WixDir)..."
    & $Jpackage `
        --type exe `
        --name Elipse `
        --app-version $AppVersion `
        --vendor "Elipse" `
        --description "Elipse Launcher - Minecraft Java Edition" `
        --copyright "Copyright (c) 2026 R3tr0DNF" `
        --input $LibDir `
        --main-jar $MainJar `
        --main-class "io.github.r3tr0.elipse.Main" `
        --icon $Icon `
        --dest $InstallerDest `
        --win-menu `
        --win-menu-group "Elipse" `
        --win-dir-chooser `
        --win-per-user-install `
        --win-upgrade-uuid "d4e6c8a2-4b3f-4e6a-9c1d-2f7b8a9e0c31" `
        --java-options "-Dfile.encoding=UTF-8" `
        --java-options "--enable-native-access=ALL-UNNAMED"
    if ($LASTEXITCODE -ne 0) {
        throw "jpackage EXE installer failed with exit code $LASTEXITCODE. Check that WiX Toolset 3.14 (candle.exe/light.exe) is installed."
    }
    $BuiltInstaller = Get-ChildItem $InstallerDest -Filter "Elipse-*.exe" -File | Select-Object -First 1
    if (-not $BuiltInstaller) {
        throw "jpackage finished but no installer EXE was produced in $InstallerDest."
    }
    Copy-Item $BuiltInstaller.FullName $InstallerExe -Force
    Write-Host "    $InstallerExe"
}

Write-Host "==> Done. Artifacts are in $DistDir"
