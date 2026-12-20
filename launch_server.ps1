param(
    [ValidateSet("auto", "release", "pre-release", "dev")]
    [string]$Patchline = "auto",
    [switch]$DeployOnly,
    [switch]$InstallSingleplayer,
    [string[]]$ExtraArgs = @()
)

$ErrorActionPreference = "Stop"

$RootDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$JdkBin = "C:\Program Files\Java\jdk-27.0.1.0.3\bin"
$JavaExe = Join-Path $JdkBin "java.exe"
$BuiltJar = Join-Path $RootDir "target\WaterSimulationV2.jar"

# 1. Build WaterSimulationV2.jar
Write-Host "[Launch] Building WaterSimulationV2..."
& (Join-Path $RootDir "build.ps1")
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

# 2. Optionally install into Singleplayer Mods folder (%APPDATA%\Hytale\UserData\Mods)
if ($InstallSingleplayer) {
    $SpModsDir = Join-Path $env:APPDATA "Hytale\UserData\Mods"
    New-Item -ItemType Directory -Force -Path $SpModsDir | Out-Null
    Copy-Item -Path $BuiltJar -Destination (Join-Path $SpModsDir "WaterSimulationV2.jar") -Force
    Write-Host "[Launch] Installed for Singleplayer -> $(Join-Path $SpModsDir 'WaterSimulationV2.jar')"
    Write-Host "[Launch] Open Hytale -> Singleplayer -> Enable WaterSimulationV2 on your world!"
    exit 0
}

# 3. Resolve matching retail HytaleServer.jar + Assets.zip (avoids 0.0.0-dev version mismatch)
$ServerJar = $null
$AssetsPath = $null

$InstallRoot = Join-Path $env:APPDATA "Hytale\install"
$Candidates = @()
if ($Patchline -eq "auto") {
    $Candidates = @("release", "pre-release")
} elseif ($Patchline -ne "dev") {
    $Candidates = @($Patchline)
}

foreach ($pl in $Candidates) {
    $pkgDir = Join-Path $InstallRoot "$pl\package\game\latest"
    $candJar = Join-Path $pkgDir "Server\HytaleServer.jar"
    $candAssets = Join-Path $pkgDir "Assets.zip"
    $found = $false
    try {
        $found = (Test-Path $candJar) -and (Test-Path $candAssets)
    } catch {
        $found = $false
    }
    if ($found) {
        $ServerJar = $candJar
        $AssetsPath = $candAssets
        Write-Host "[Launch] Found installed Hytale ($pl) server: $ServerJar"
        break
    }
}

if (-not $ServerJar) {
    # Fallback to shared-source dev server only if no retail install found or -Patchline dev requested
    $SharedSourceDir = Resolve-Path (Join-Path $RootDir "..\..\hytale-shared-source")
    $ServerJar = Join-Path $SharedSourceDir "HytaleServer\dist\HytaleServer\HytaleServer.jar"
    $AssetsPath = Join-Path $SharedSourceDir "HytaleAssets"
    Write-Host "[Launch] Using shared-source dev server (0.0.0-dev): $ServerJar"
    Write-Host "[Launch] NOTE: Retail clients reject 0.0.0-dev. Pass -InstallSingleplayer to use Singleplayer instead."
}

# 4. Deploy JAR to run\mods\
$RunDir = Join-Path $RootDir "run"
$ModsDir = Join-Path $RunDir "mods"
New-Item -ItemType Directory -Force -Path $ModsDir | Out-Null
Copy-Item -Path $BuiltJar -Destination (Join-Path $ModsDir "WaterSimulationV2.jar") -Force
Write-Host "[Launch] Deployed -> $(Join-Path $ModsDir 'WaterSimulationV2.jar')"

if ($DeployOnly) {
    Write-Host "[Launch] -DeployOnly specified; skipping server start."
    exit 0
}

# 5. Launch HytaleServer with matching Assets and WaterSimulationV2 loaded
Write-Host ""
Write-Host "============================================================"
Write-Host "  Starting Hytale Server with WaterSimulationV2 (Mode C+D)"
Write-Host "  Connect via Hytale Client -> Direct Connect: 127.0.0.1"
Write-Host "  In-game commands:"
Write-Host "    /water status"
Write-Host "    /water preset <off|calm|moderate|choppy|storm>"
Write-Host "    /water mode <vanilla|shader>"
Write-Host "    /water fx <on|off>"
Write-Host "============================================================"
Write-Host ""

Push-Location $RunDir
try {
    & $JavaExe -jar $ServerJar --assets $AssetsPath --disable-sentry @ExtraArgs
} finally {
    Pop-Location
}
